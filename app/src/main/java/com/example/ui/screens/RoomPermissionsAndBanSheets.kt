package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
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
import com.example.data.LiveRoom
import com.example.data.LiveRoomMessage
import com.example.data.PublicProfile
import com.example.ui.components.FramedUserAvatar
import com.example.data.live.RoomAdminPermissions
import com.example.data.live.RoomBanDuration
import com.example.data.live.RoomBanRecord
import com.example.data.live.RoomPermissionAction
import com.example.data.live.RoomPermissionEngine
import com.example.data.live.RoomRole
import com.example.data.live.RoomRoleAssignment
import kotlinx.coroutines.delay

@Immutable
data class RoomModerationProps(
    val roomRoles: List<RoomRoleAssignment> = emptyList(),
    val roomBans: List<RoomBanRecord> = emptyList(),
    val myActiveRoomBan: RoomBanRecord? = null,
    val onAssignOrUpdateRoomRole: (targetUid: String, targetName: String, targetAvatar: String?, role: RoomRole, permissions: RoomAdminPermissions) -> Unit = { _, _, _, _, _ -> },
    val onRemoveRoomRole: (targetUid: String, targetName: String) -> Unit = { _, _ -> },
    val onBanUserInRoom: (targetUid: String, targetName: String, duration: RoomBanDuration, reason: String) -> Unit = { _, _, _, _ -> },
    val onUnbanUserInRoom: (RoomBanRecord) -> Unit = {}
)

private val SheetObsidianBg = Color(0xFF130E24)
private val SheetCardBg = Color(0xFF1D1536)
private val SheetCardBorder = Color(0xFF342759)
private val OwnerGold = Color(0xFFF5B731)
private val AdminViolet = Color(0xFFA855F7)
private val ModCyan = Color(0xFF22D3EE)
private val DangerRose = Color(0xFFF43F5E)

/** Compact visual badge for Owner / Admin / Moderator roles inside live rooms. */
@Composable
fun RoomRoleBadge(
    role: RoomRole,
    modifier: Modifier = Modifier
) {
    if (role == RoomRole.REGULAR_USER) return
    val (bg, fg, label) = when (role) {
        RoomRole.OWNER -> Triple(OwnerGold.copy(alpha = 0.22f), OwnerGold, "OWNER")
        RoomRole.ADMIN -> Triple(AdminViolet.copy(alpha = 0.24f), Color(0xFFD8B4FE), "ADMIN")
        RoomRole.MODERATOR -> Triple(ModCyan.copy(alpha = 0.22f), ModCyan, "MOD")
        RoomRole.REGULAR_USER -> return
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

/**
 * Timed & Lifetime Room Ban Dialog (1 Minute, 1 Hour, 1 Day, 7 Days, Lifetime).
 * Lifetime duration is strictly enabled ONLY for Room Owner (or platform CEO).
 */
@Composable
fun RoomBanDurationDialog(
    targetName: String,
    canIssueLifetimeBan: Boolean,
    onConfirmBan: (duration: RoomBanDuration, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDuration by remember { mutableStateOf(RoomBanDuration.ONE_HOUR) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetObsidianBg,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFE2DAF7),
        icon = {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = "Ban user",
                tint = DangerRose
            )
        },
        title = {
            Text(
                text = "Ban $targetName",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select ban duration. Banned users are removed immediately and blocked from re-entering until expiry.",
                    fontSize = 12.5.sp,
                    color = Color(0xFFC4B5FD)
                )

                RoomBanDuration.entries.forEach { duration ->
                    val allowed = !duration.lifetime || canIssueLifetimeBan
                    val isSelected = selectedDuration == duration
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isSelected && duration.lifetime -> DangerRose.copy(alpha = 0.22f)
                            isSelected -> AdminViolet.copy(alpha = 0.28f)
                            else -> SheetCardBg
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                                isSelected && duration.lifetime -> DangerRose
                                isSelected -> AdminViolet
                                else -> SheetCardBorder
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(enabled = allowed) { selectedDuration = duration }
                            .testTag("room_ban_duration_${duration.key}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (duration.lifetime) Icons.Default.Lock else Icons.Default.Timer,
                                    contentDescription = duration.label,
                                    tint = when {
                                        !allowed -> Color(0xFF6B5F8D)
                                        duration.lifetime -> DangerRose
                                        isSelected -> Color.White
                                        else -> ModCyan
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = duration.label,
                                        color = if (allowed) Color.White else Color(0xFF6B5F8D),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = if (duration.lifetime) {
                                            if (allowed) "Permanent until removed by Room Owner"
                                            else "Owner only"
                                        } else {
                                            "Expires automatically after ${duration.label.lowercase()}"
                                        },
                                        color = if (allowed) Color(0xFFA799CC) else Color(0xFF6B5F8D),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            RadioButton(
                                selected = isSelected,
                                enabled = allowed,
                                onClick = { if (allowed) selectedDuration = duration },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = if (duration.lifetime) DangerRose else AdminViolet,
                                    unselectedColor = Color(0xFF7C6FA6)
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 160) reason = it },
                    label = { Text("Reason (optional)", color = Color(0xFFA799CC)) },
                    placeholder = { Text("e.g. Spam or disrespectful chat", color = Color(0xFF6B5F8D)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AdminViolet,
                        unfocusedBorderColor = SheetCardBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = SheetCardBg,
                        unfocusedContainerColor = SheetCardBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("room_ban_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmBan(selectedDuration, reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = DangerRose, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("room_ban_confirm_btn")
            ) {
                Text("Ban (${selectedDuration.label})", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = Color(0xFFC4B5FD))
            }
        }
    )
}

/**
 * Complete Room Owner & Admin Management Sheet (Phase 6):
 * - Tab 0: Staff & Configurable Admin Permissions (Assign/Remove Admin & Moderator, live permission switches)
 * - Tab 1: Banned Users (Active countdowns, Lifetime lock badge, Owner-only Lifetime unban)
 * - Tab 2: Quick Room Controls (Clear Room Chat, Room Announcement, Lock Public Chat)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomRolesAndBansManagerSheet(
    room: LiveRoom,
    currentUid: String,
    actorRole: RoomRole,
    actorPermissions: RoomAdminPermissions,
    roleAssignments: List<RoomRoleAssignment>,
    roomBans: List<RoomBanRecord>,
    candidateUsers: List<PublicProfile>,
    onAssignOrUpdateRole: (targetUid: String, targetName: String, targetAvatar: String?, role: RoomRole, permissions: RoomAdminPermissions) -> Unit,
    onRemoveRole: (targetUid: String, targetName: String) -> Unit,
    onRequestBanUser: (targetUid: String, targetName: String) -> Unit,
    onUnbanUser: (RoomBanRecord) -> Unit,
    onClearRoomChat: () -> Unit,
    onUpdateAnnouncement: (String) -> Unit,
    onToggleChatLock: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val isOwner = actorRole == RoomRole.OWNER
    var selectedTab by remember { mutableIntStateOf(0) }
    var expandedAdminUid by remember { mutableStateOf<String?>(null) }
    var showClearChatConfirm by remember { mutableStateOf(false) }
    var announcementDraft by remember(room.announcementText) { mutableStateOf(room.announcementText.orEmpty()) }
    var clockNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Keep temporary ban countdowns live every second while sheet is open
    LaunchedEffect(selectedTab, roomBans.size) {
        if (selectedTab == 1 && roomBans.any { !it.isPermanent() }) {
            while (true) {
                clockNowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SheetObsidianBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("room_roles_bans_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AdminViolet.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Room Permissions",
                            tint = Color(0xFFD8B4FE),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Room Roles & Moderation",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = Color.White
                            )
                            RoomRoleBadge(role = actorRole)
                        }
                        Text(
                            text = "${roleAssignments.size} staff • ${roomBans.count { it.isActiveAt(clockNowMs) }} active bans",
                            fontSize = 12.sp,
                            color = Color(0xFFA799CC)
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Done", color = OwnerGold, fontWeight = FontWeight.Bold)
                }
            }

            // Section Tabs
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = SheetCardBg,
                contentColor = OwnerGold,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                listOf(
                    "Staff (${roleAssignments.size})",
                    "Bans (${roomBans.count { it.isActiveAt(clockNowMs) }})",
                    "Controls"
                ).forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                                color = if (selectedTab == idx) OwnerGold else Color(0xFFC4B5FD)
                            )
                        },
                        modifier = Modifier.testTag("room_mod_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Staff & Configurable Admin Permissions
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Room Owner summary card
                        item(key = "owner_card") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SheetCardBg,
                                border = BorderStroke(1.dp, OwnerGold.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.VerifiedUser, contentDescription = "Owner", tint = OwnerGold)
                                        Column {
                                            Text(room.hostName, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                            Text("Full Room Control & Role Management", fontSize = 11.5.sp, color = Color(0xFFA799CC))
                                        }
                                    }
                                    RoomRoleBadge(role = RoomRole.OWNER)
                                }
                            }
                        }

                        // Current Assigned Admins & Moderators
                        if (roleAssignments.isNotEmpty()) {
                            item(key = "assigned_header") {
                                Text(
                                    text = "Assigned Room Staff",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFC4B5FD),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(roleAssignments, key = { "staff_${it.targetUid}" }) { staff ->
                                val isExpanded = expandedAdminUid == staff.targetUid
                                val staffRole = staff.resolvedRole()
                                val perms = staff.toPermissions()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SheetCardBg,
                                    border = BorderStroke(1.dp, SheetCardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("room_staff_card_${staff.targetUid}")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = staff.displayName.ifBlank { "Member" },
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        fontSize = 14.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    RoomRoleBadge(role = staffRole)
                                                }
                                                val enabledSummary = buildList {
                                                    if (perms.canMuteUsers) add("Mute")
                                                    if (perms.canModerateChat) add("Chat")
                                                    if (perms.canRemoveUsers) add("Kick/Ban")
                                                    if (perms.canManageSeatRequests) add("Seats")
                                                    if (perms.canManageAnnouncements) add("Notice")
                                                }.joinToString(" • ").ifBlank { "No active permissions" }
                                                Text(
                                                    text = enabledSummary,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFFA799CC)
                                                )
                                            }
                                            if (isOwner) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    TextButton(
                                                        onClick = {
                                                            expandedAdminUid = if (isExpanded) null else staff.targetUid
                                                        },
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .testTag("room_staff_configure_${staff.targetUid}")
                                                    ) {
                                                        Text(
                                                            if (isExpanded) "Hide" else "Permissions",
                                                            color = ModCyan,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { onRemoveRole(staff.targetUid, staff.displayName) },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("room_staff_remove_${staff.targetUid}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.PersonRemove,
                                                            contentDescription = "Remove staff role",
                                                            tint = DangerRose,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Configurable Permissions Panel (Owner only)
                                        if (isOwner && isExpanded) {
                                            HorizontalDivider(color = SheetCardBorder)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FilterChip(
                                                    selected = staffRole == RoomRole.ADMIN,
                                                    onClick = {
                                                        onAssignOrUpdateRole(
                                                            staff.targetUid,
                                                            staff.displayName,
                                                            staff.avatarUri,
                                                            RoomRole.ADMIN,
                                                            RoomAdminPermissions.defaultForRole(RoomRole.ADMIN)
                                                        )
                                                    },
                                                    label = { Text("Admin", fontSize = 12.sp) }
                                                )
                                                FilterChip(
                                                    selected = staffRole == RoomRole.MODERATOR,
                                                    onClick = {
                                                        onAssignOrUpdateRole(
                                                            staff.targetUid,
                                                            staff.displayName,
                                                            staff.avatarUri,
                                                            RoomRole.MODERATOR,
                                                            RoomAdminPermissions.defaultForRole(RoomRole.MODERATOR)
                                                        )
                                                    },
                                                    label = { Text("Moderator", fontSize = 12.sp) }
                                                )
                                            }

                                            PermissionSwitchRow(
                                                title = "Mute / Unmute Users",
                                                subtitle = "Mute or unmute users in chat and on seats",
                                                checked = perms.canMuteUsers,
                                                testTag = "perm_mute_${staff.targetUid}",
                                                onCheckedChange = {
                                                    onAssignOrUpdateRole(
                                                        staff.targetUid,
                                                        staff.displayName,
                                                        staff.avatarUri,
                                                        staffRole,
                                                        perms.copy(canMuteUsers = it)
                                                    )
                                                }
                                            )
                                            PermissionSwitchRow(
                                                title = "Moderate & Clear Chat",
                                                subtitle = "Delete chat messages and clear room chat",
                                                checked = perms.canModerateChat,
                                                testTag = "perm_chat_${staff.targetUid}",
                                                onCheckedChange = {
                                                    onAssignOrUpdateRole(
                                                        staff.targetUid,
                                                        staff.displayName,
                                                        staff.avatarUri,
                                                        staffRole,
                                                        perms.copy(canModerateChat = it)
                                                    )
                                                }
                                            )
                                            if (staffRole == RoomRole.ADMIN) {
                                                PermissionSwitchRow(
                                                    title = "Kick & Temporary Ban Users",
                                                    subtitle = "Kick or issue timed bans (1m – 7d); Lifetime remains Owner-only",
                                                    checked = perms.canRemoveUsers,
                                                    testTag = "perm_remove_${staff.targetUid}",
                                                    onCheckedChange = {
                                                        onAssignOrUpdateRole(
                                                            staff.targetUid,
                                                            staff.displayName,
                                                            staff.avatarUri,
                                                            staffRole,
                                                            perms.copy(canRemoveUsers = it)
                                                        )
                                                    }
                                                )
                                                PermissionSwitchRow(
                                                    title = "Manage Seat Requests",
                                                    subtitle = "Approve/decline mic requests and move users off seats",
                                                    checked = perms.canManageSeatRequests,
                                                    testTag = "perm_seats_${staff.targetUid}",
                                                    onCheckedChange = {
                                                        onAssignOrUpdateRole(
                                                            staff.targetUid,
                                                            staff.displayName,
                                                            staff.avatarUri,
                                                            staffRole,
                                                            perms.copy(canManageSeatRequests = it)
                                                        )
                                                    }
                                                )
                                                PermissionSwitchRow(
                                                    title = "Manage Room Announcements",
                                                    subtitle = "Edit or clear pinned room announcements",
                                                    checked = perms.canManageAnnouncements,
                                                    testTag = "perm_announce_${staff.targetUid}",
                                                    onCheckedChange = {
                                                        onAssignOrUpdateRole(
                                                            staff.targetUid,
                                                            staff.displayName,
                                                            staff.avatarUri,
                                                            staffRole,
                                                            perms.copy(canManageAnnouncements = it)
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Assign New Admins / Moderators (Owner Only)
                        if (isOwner) {
                            val assignedSet = roleAssignments.map { it.targetUid }.toSet()
                            val eligible = candidateUsers.filter {
                                it.userId != room.hostUid && it.userId != currentUid && it.userId !in assignedSet
                            }
                            item(key = "assign_header") {
                                Text(
                                    text = "Assign New Admin or Moderator",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFC4B5FD),
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            if (eligible.isEmpty()) {
                                item(key = "no_candidates") {
                                    Text(
                                        text = "No additional users available right now.",
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF8B7EB0),
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                items(eligible.take(20), key = { "cand_${it.userId}" }) { user ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SheetCardBg,
                                        border = BorderStroke(1.dp, SheetCardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = user.displayName,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (user.lalaId.isNotBlank()) {
                                                    Text("ID: ${user.lalaId}", fontSize = 11.sp, color = Color(0xFF9F91C6))
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                FilledTonalButton(
                                                    onClick = {
                                                        onAssignOrUpdateRole(
                                                            user.userId,
                                                            user.displayName,
                                                            user.avatarUri,
                                                            RoomRole.ADMIN,
                                                            RoomAdminPermissions.defaultForRole(RoomRole.ADMIN)
                                                        )
                                                        expandedAdminUid = user.userId
                                                    },
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = AdminViolet.copy(alpha = 0.25f),
                                                        contentColor = Color(0xFFE9D5FF)
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("assign_admin_${user.userId}")
                                                ) {
                                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Admin", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onAssignOrUpdateRole(
                                                            user.userId,
                                                            user.displayName,
                                                            user.avatarUri,
                                                            RoomRole.MODERATOR,
                                                            RoomAdminPermissions.defaultForRole(RoomRole.MODERATOR)
                                                        )
                                                    },
                                                    border = BorderStroke(1.dp, ModCyan.copy(alpha = 0.6f)),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("assign_mod_${user.userId}")
                                                ) {
                                                    Text("Mod", fontSize = 11.5.sp, color = ModCyan, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Banned Users List
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (roomBans.isEmpty()) {
                            item(key = "no_bans") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = SheetCardBg,
                                    border = BorderStroke(1.dp, SheetCardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Shield, contentDescription = null, tint = ModCyan, modifier = Modifier.size(32.dp))
                                        Text("No Banned Users", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                        Text(
                                            "Temporary bans expire automatically; Lifetime bans stay active until removed by the Owner.",
                                            fontSize = 12.sp,
                                            color = Color(0xFFA799CC)
                                        )
                                    }
                                }
                            }
                        } else {
                            items(roomBans, key = { "ban_${it.targetUid}" }) { ban ->
                                val active = ban.isActiveAt(clockNowMs)
                                val canUnban = RoomPermissionEngine.canPerform(
                                    action = if (ban.isPermanent()) RoomPermissionAction.UNBAN_LIFETIME_USER else RoomPermissionAction.UNBAN_TEMP_USER,
                                    actorRole = actorRole,
                                    actorPermissions = actorPermissions
                                )
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SheetCardBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (ban.isPermanent()) DangerRose.copy(alpha = 0.55f) else SheetCardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("room_ban_card_${ban.targetUid}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = ban.targetName.ifBlank { "User" },
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    fontSize = 14.sp
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = when {
                                                        ban.isPermanent() -> DangerRose.copy(alpha = 0.25f)
                                                        active -> OwnerGold.copy(alpha = 0.22f)
                                                        else -> Color(0xFF334155)
                                                    }
                                                ) {
                                                    Text(
                                                        text = when {
                                                            ban.isPermanent() -> "LIFETIME"
                                                            active -> RoomPermissionEngine.formatDurationRemaining(ban.remainingMillisAt(clockNowMs))
                                                            else -> "EXPIRED"
                                                        },
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when {
                                                            ban.isPermanent() -> DangerRose
                                                            active -> OwnerGold
                                                            else -> Color(0xFFCBD5E1)
                                                        },
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "By ${ban.bannedByName.ifBlank { ban.bannedByRole }} • ${ban.resolvedDuration().label}",
                                                fontSize = 11.5.sp,
                                                color = Color(0xFFA799CC)
                                            )
                                            if (ban.reason.isNotBlank()) {
                                                Text(
                                                    text = "Reason: ${ban.reason}",
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFFD8B4FE)
                                                )
                                            }
                                        }
                                        if (canUnban) {
                                            OutlinedButton(
                                                onClick = { onUnbanUser(ban) },
                                                border = BorderStroke(1.dp, ModCyan),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("room_unban_btn_${ban.targetUid}")
                                            ) {
                                                Text("Unban", color = ModCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        } else if (ban.isPermanent()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Default.Lock, contentDescription = "Owner only", tint = Color(0xFF8B7EB0), modifier = Modifier.size(14.dp))
                                                Text("Owner Only", fontSize = 11.sp, color = Color(0xFF8B7EB0))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Quick Ban Action for Audience/Friends (if actor has ban permission)
                        val canBanAny = RoomPermissionEngine.canPerform(
                            RoomPermissionAction.TEMP_BAN_USER,
                            actorRole,
                            actorPermissions
                        )
                        if (canBanAny) {
                            val activeBannedSet = roomBans.filter { it.isActiveAt(clockNowMs) }.map { it.targetUid }.toSet()
                            val bannable = candidateUsers.filter { u ->
                                u.userId != room.hostUid && u.userId != currentUid && u.userId !in activeBannedSet &&
                                    RoomPermissionEngine.canPerform(
                                        RoomPermissionAction.TEMP_BAN_USER,
                                        actorRole,
                                        actorPermissions,
                                        RoomPermissionEngine.resolveRole(room, u.userId, roleAssignments)
                                    )
                            }
                            if (bannable.isNotEmpty()) {
                                item(key = "quick_ban_hdr") {
                                    Text(
                                        text = "Ban User from Room",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFC4B5FD),
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                                items(bannable.take(10), key = { "bannable_${it.userId}" }) { user ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SheetCardBg,
                                        border = BorderStroke(1.dp, SheetCardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = user.displayName,
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            TextButton(
                                                onClick = { onRequestBanUser(user.userId, user.displayName) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_ban_user_${user.userId}")
                                            ) {
                                                Icon(Icons.Default.Block, contentDescription = null, tint = DangerRose, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Ban", color = DangerRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Quick Room Controls (Clear Chat, Announcement, Lock Chat)
                    val canClearChat = RoomPermissionEngine.canPerform(RoomPermissionAction.CLEAR_ROOM_CHAT, actorRole, actorPermissions)
                    val canAnnounce = RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_ANNOUNCEMENTS, actorRole, actorPermissions)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (canClearChat) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SheetCardBg,
                                border = BorderStroke(1.dp, SheetCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Clear Room Chat", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                        Text(
                                            "Immediately clears chat messages for all viewers in this room",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFFA799CC)
                                        )
                                    }
                                    Button(
                                        onClick = { showClearChatConfirm = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = DangerRose, contentColor = Color.White),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("room_clear_chat_btn")
                                    ) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (canAnnounce) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SheetCardBg,
                                border = BorderStroke(1.dp, SheetCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Campaign, contentDescription = null, tint = OwnerGold, modifier = Modifier.size(18.dp))
                                        Text("Room Announcement", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                    }
                                    OutlinedTextField(
                                        value = announcementDraft,
                                        onValueChange = { if (it.length <= 180) announcementDraft = it },
                                        placeholder = { Text("Pinned room announcement...", color = Color(0xFF6B5F8D)) },
                                        minLines = 2,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = OwnerGold,
                                            unfocusedBorderColor = SheetCardBorder,
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("room_announcement_input")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = {
                                                announcementDraft = ""
                                                onUpdateAnnouncement("")
                                            }
                                        ) { Text("Clear", color = Color(0xFFA799CC)) }
                                        Spacer(Modifier.width(6.dp))
                                        Button(
                                            onClick = { onUpdateAnnouncement(announcementDraft.trim()) },
                                            colors = ButtonDefaults.buttonColors(containerColor = OwnerGold, contentColor = SheetObsidianBg),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("room_announcement_save_btn")
                                        ) {
                                            Text("Publish", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        if (isOwner) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SheetCardBg,
                                border = BorderStroke(1.dp, SheetCardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Lock Public Chat", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                        Text("Temporarily restrict audience messages", fontSize = 11.5.sp, color = Color(0xFFA799CC))
                                    }
                                    Switch(
                                        checked = room.moderationLocked,
                                        onCheckedChange = onToggleChatLock,
                                        modifier = Modifier.testTag("room_lock_chat_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearChatConfirm) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            containerColor = SheetObsidianBg,
            title = { Text("Clear Room Chat?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "All current messages in this live room will be cleared for every viewer.",
                    color = Color(0xFFC4B5FD),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearChatConfirm = false
                        onClearRoomChat()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRose, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_clear_room_chat_btn")
                ) { Text("Clear Chat", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatConfirm = false }) { Text("Cancel", color = Color(0xFFC4B5FD)) }
            }
        )
    }
}

@Composable
private fun PermissionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF9F91C6), fontSize = 10.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveRoomModerationAndRoleSheets(
    room: LiveRoom,
    currentUid: String,
    isHost: Boolean,
    isRoomStaffOrOwner: Boolean,
    myRoomRole: RoomRole,
    myRoomPermissions: RoomAdminPermissions,
    roomRoles: List<RoomRoleAssignment>,
    roomBans: List<RoomBanRecord>,
    friendsList: List<PublicProfile>,
    selectedMessageForMod: LiveRoomMessage?,
    showRolesAndBansSheet: Boolean,
    banDialogTarget: Pair<String, String>?,
    onDismissSelectedMessage: () -> Unit,
    onDismissRolesAndBansSheet: () -> Unit,
    onOpenRolesAndBansSheet: () -> Unit,
    onRequestBanTarget: (String, String) -> Unit,
    onDismissBanDialog: () -> Unit,
    onAssignUserToSeat: (PublicProfile) -> Unit,
    onMuteUserInRoom: (String, String, Boolean) -> Unit,
    onKickUserFromRoom: (String, String) -> Unit,
    onDeleteRoomMessage: (String) -> Unit,
    onBlockUserInRoom: (String, String) -> Unit,
    onReportRoom: () -> Unit,
    onAssignOrUpdateRoomRole: (String, String, String?, RoomRole, RoomAdminPermissions) -> Unit,
    onRemoveRoomRole: (String, String) -> Unit,
    onBanUserInRoom: (String, String, RoomBanDuration, String) -> Unit,
    onUnbanUserInRoom: (RoomBanRecord) -> Unit,
    onClearRoomChat: () -> Unit,
    onUpdateRoomAnnouncement: (String) -> Unit,
    onUpdateRoomSetting: (Map<String, Any>, String) -> Unit
) {
    selectedMessageForMod?.let { targetMsg ->
        val targetRole = RoomPermissionEngine.resolveRole(room, targetMsg.senderUid, roomRoles)
        val canInviteSeat = RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_INVITATIONS, myRoomRole, myRoomPermissions)
        val canMuteTarget = RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, myRoomRole, myRoomPermissions, targetRole)
        val canKickTarget = RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, myRoomRole, myRoomPermissions, targetRole)
        val canBanTarget = RoomPermissionEngine.canPerform(RoomPermissionAction.TEMP_BAN_USER, myRoomRole, myRoomPermissions, targetRole)
        val canDeleteMsg = RoomPermissionEngine.canPerform(RoomPermissionAction.DELETE_CHAT_MESSAGE, myRoomRole, myRoomPermissions)
        val targetMuted = targetMsg.senderUid in room.mutedUserUids
        ModalBottomSheet(
            onDismissRequest = onDismissSelectedMessage,
            containerColor = Color(0xFF161829),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FramedUserAvatar(
                        avatarUri = targetMsg.senderAvatarUri,
                        displayName = targetMsg.senderName,
                        frameId = targetMsg.senderFrameId,
                        size = 44.dp,
                        userLevel = (targetMsg.senderLevel ?: 1).coerceIn(1, 100),
                        vipTier = targetMsg.senderVipTier
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(targetMsg.senderName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                            RoomRoleBadge(role = targetRole)
                        }
                        Text(targetMsg.text, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 2)
                    }
                }
                if (targetMsg.senderUid != room.hostUid) {
                    if (canInviteSeat && targetMsg.senderUid != currentUid) {
                        Button(
                            onClick = {
                                val targetProfile = friendsList.firstOrNull { it.userId == targetMsg.senderUid }
                                    ?: PublicProfile(
                                        userId = targetMsg.senderUid,
                                        displayName = targetMsg.senderName,
                                        avatarUri = targetMsg.senderAvatarUri
                                    )
                                onAssignUserToSeat(targetProfile)
                                onDismissSelectedMessage()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_invite_call_btn")
                        ) {
                            Text("Take on Call / Seat")
                        }
                    }
                    if (canMuteTarget && targetMsg.senderUid != currentUid) {
                        Button(
                            onClick = {
                                onMuteUserInRoom(targetMsg.senderUid, targetMsg.senderName, !targetMuted)
                                onDismissSelectedMessage()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_mute_btn")
                        ) {
                            Text(if (targetMuted) "Unmute User in Room" else "Mute User in Room")
                        }
                    }
                    if (canKickTarget && targetMsg.senderUid != currentUid) {
                        Button(
                            onClick = {
                                onKickUserFromRoom(targetMsg.senderUid, targetMsg.senderName)
                                onDismissSelectedMessage()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_kick_room_btn")
                        ) {
                            Text("Kick Out from Room")
                        }
                    }
                    if (canBanTarget && targetMsg.senderUid != currentUid) {
                        Button(
                            onClick = {
                                onRequestBanTarget(targetMsg.senderUid, targetMsg.senderName)
                                onDismissSelectedMessage()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_ban_room_btn")
                        ) {
                            Text("Ban User (1m / 1h / 1d / 7d / Lifetime)")
                        }
                    }
                    if (canDeleteMsg) {
                        OutlinedButton(
                            onClick = {
                                onDeleteRoomMessage(targetMsg.id)
                                onDismissSelectedMessage()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_delete_msg_btn")
                        ) {
                            Text("Delete Message", color = Color(0xFFFCA5A5))
                        }
                    }
                    if (isHost && targetMsg.senderUid != currentUid) {
                        OutlinedButton(
                            onClick = {
                                onDismissSelectedMessage()
                                onOpenRolesAndBansSheet()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_manage_roles_btn")
                        ) {
                            Text("Manage Roles & Admin Permissions", color = Color(0xFFD8B4FE))
                        }
                    }
                }
                if (targetMsg.senderUid != currentUid) {
                    OutlinedButton(
                        onClick = {
                            onBlockUserInRoom(targetMsg.senderUid, targetMsg.senderName)
                            onDismissSelectedMessage()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Block ${targetMsg.senderName}", color = Color.White)
                    }
                    TextButton(
                        onClick = {
                            onReportRoom()
                            onDismissSelectedMessage()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Report User / Message", color = Color(0xFFFCA5A5))
                    }
                }
            }
        }
    }

    if (showRolesAndBansSheet && isRoomStaffOrOwner) {
        RoomRolesAndBansManagerSheet(
            room = room,
            currentUid = currentUid,
            actorRole = myRoomRole,
            actorPermissions = myRoomPermissions,
            roleAssignments = roomRoles,
            roomBans = roomBans,
            candidateUsers = friendsList,
            onAssignOrUpdateRole = onAssignOrUpdateRoomRole,
            onRemoveRole = onRemoveRoomRole,
            onRequestBanUser = onRequestBanTarget,
            onUnbanUser = onUnbanUserInRoom,
            onClearRoomChat = onClearRoomChat,
            onUpdateAnnouncement = onUpdateRoomAnnouncement,
            onToggleChatLock = { locked ->
                onUpdateRoomSetting(
                    mapOf("moderationLocked" to locked),
                    if (locked) "Public chat locked" else "Public chat unlocked"
                )
            },
            onDismiss = onDismissRolesAndBansSheet
        )
    }

    banDialogTarget?.let { (targetUid, targetName) ->
        val canLifetime = RoomPermissionEngine.canPerform(
            RoomPermissionAction.LIFETIME_BAN_USER,
            myRoomRole,
            myRoomPermissions,
            RoomPermissionEngine.resolveRole(room, targetUid, roomRoles)
        )
        RoomBanDurationDialog(
            targetName = targetName,
            canIssueLifetimeBan = canLifetime,
            onConfirmBan = { duration, reason ->
                onBanUserInRoom(targetUid, targetName, duration, reason)
                onDismissBanDialog()
            },
            onDismiss = onDismissBanDialog
        )
    }
}


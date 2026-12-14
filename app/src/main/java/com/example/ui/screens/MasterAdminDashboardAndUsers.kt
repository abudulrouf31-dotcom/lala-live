package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CoinSeller
import com.example.data.UserProfile
import com.example.data.config.ConfigSyncMetadata
import java.text.NumberFormat
import java.util.Locale

internal data class MasterModuleShortcut(
    val tab: AdminConfigTab,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val badgeCount: Int = 0
)

@Composable
internal fun MasterAdminDashboardSection(
    isCeo: Boolean,
    syncMetadata: ConfigSyncMetadata,
    totalUsers: Int,
    activeLiveRooms: Int,
    pendingWithdrawals: Int,
    pendingFaces: Int,
    activeCoinSellers: Int,
    totalAgencies: Int,
    openTickets: Int,
    openReports: Int,
    totalStaff: Int,
    payrollIssues: Int = 0,
    visibleTabs: List<AdminConfigTab>,
    onSelectTab: (AdminConfigTab) -> Unit,
    onNotify: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val shortcuts = remember(
        visibleTabs, totalUsers, activeLiveRooms, pendingWithdrawals, pendingFaces,
        activeCoinSellers, totalAgencies, openTickets, openReports, totalStaff, payrollIssues
    ) {
        buildList {
            fun addIfVisible(shortcut: MasterModuleShortcut) {
                if (shortcut.tab in visibleTabs) add(shortcut)
            }
            addIfVisible(MasterModuleShortcut(AdminConfigTab.USERS_COINS, "Users, IDs & Coins", "Search users, credit coins, change ID, VIP & ban", Icons.Rounded.People, Color(0xFF38BDF8), totalUsers))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.COIN_SELLERS, "Official Coin Sellers", "Hire sellers, country flag, WhatsApp & banks", Icons.Rounded.MonetizationOn, AdminGold, activeCoinSellers))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.LIVE_ROOMS, "Audio & Video Live", "Monitor rooms, boost, lock & force-end live", Icons.Rounded.LiveTv, Color(0xFFF43F5E), activeLiveRooms))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.WITHDRAWALS, "Withdrawals & Payouts", "Approve, pay or reject & refund diamonds", Icons.Rounded.Payments, AdminEmerald, pendingWithdrawals))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.PAYROLL, "Payroll Payout System", "Authorize agents, country flags, 3% fee & order disputes", Icons.Rounded.Payments, Color(0xFF10B981), payrollIssues))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.STAFF_ROLES, "Staff & 14-Perm RBAC", "Appoint Admins, BD, CS & toggle permissions", Icons.Rounded.AdminPanelSettings, Color(0xFFA855F7), totalStaff))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.SUPPORT_REPORTS, "Support & Safety", "Reply CEO tickets & resolve abuse reports", Icons.Rounded.ReportProblem, Color(0xFFFB923C), openTickets + openReports))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.FRUIT_ROLLER, "Fruit Roller Game", "Win%/Loss%, Bet Tiers & live game controls", Icons.Rounded.Casino, Color(0xFFEC4899)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.AGENCY_CENTER, "Agency & Host Center", "Agencies, hosts, commission tiers & badges", Icons.Rounded.Groups, Color(0xFF6366F1), totalAgencies))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.FACES, "Faces & Liveness", "Approve, reject & anti-spoof verification", Icons.Rounded.FaceRetouchingNatural, Color(0xFF14B8A6), pendingFaces))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.ECONOMY, "Economy & Switches", "Revenue split, maintenance, party & call toggles", Icons.Rounded.Settings, Color(0xFF60A5FA)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.GIFTS, "Gifts & Animations", "Manage animated, voice & luxury gifts", Icons.Rounded.CardGiftcard, Color(0xFFF472B6)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.STORE, "Virtual Store & Frames", "Avatar frames, rides & entry effects", Icons.Rounded.Storefront, Color(0xFF818CF8)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.BANNERS, "Banners & Promos", "Live explore, party & profile banners", Icons.Rounded.Campaign, Color(0xFFF59E0B)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.PACKAGES, "Coin Recharge Packs", "Configure official recharge tiers & bonuses", Icons.Rounded.AccountBalanceWallet, Color(0xFF34D399)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.LEVELS_VIP, "Levels & VIP Tiers", "Wealth & Charm XP thresholds & VIP perks", Icons.Rounded.WorkspacePremium, Color(0xFFFACC15)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.OWNER_SECURITY, "Owner Security Vault", "Freeze accounts, fraud alerts & financial lock", Icons.Rounded.Security, Color(0xFFEF4444)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.SERVER_SYNC, "Server Sync & Reset", "Recalc levels, sweep stale rooms, coin reset", Icons.Rounded.Sync, Color(0xFF22D3EE)))
            addIfVisible(MasterModuleShortcut(AdminConfigTab.NOTICES_LOG, "Notices, Versions & Audit", "Broadcast notices, rollback & immutable audit", Icons.Rounded.History, Color(0xFFC084FC)))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Unified Mobile + Web Admin Sync Command Hero
        item(key = "master_sync_hero") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, AdminGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF28174D), Color(0xFF1A1233), Color(0xFF2C1B10))
                        ),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AdminGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = AdminGold, modifier = Modifier.size(24.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCeo) "LALA LIVE • Master CEO Command" else "LALA LIVE • Admin Control Panel",
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "App + Web Panel 100% Live Bi-Directional Sync • Config v${syncMetadata.configVersion}",
                                color = AdminGold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = "Every action you take here (Users, Coins, Coin Sellers, Live Rooms, Withdrawals, Staff, Games, Gifts, Store, Banners & Economy) writes directly to live Firestore and syncs instantaneously with the Web Admin Panel (admin-web).",
                        color = Color(0xFFD6CFF0),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AdminEmerald.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, AdminEmerald.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(AdminEmerald)
                                )
                                Text(
                                    text = "Firestore & Web Synced",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(
                                    AnnotatedString(
                                        "LALA LIVE Web Admin Panel (admin-web) • Project: gen-lang-client-0187003112 • DB: ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1"
                                    )
                                )
                                onNotify("Web Admin Panel project & database sync details copied!")
                            },
                            border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp).testTag("admin_copy_web_sync_info")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AdminGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Web Info", color = AdminGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Live 4x2 KPI Grid
        item(key = "master_kpi_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Live Platform Telemetry",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminKpiTile("Users", "$totalUsers", Color(0xFF38BDF8), Modifier.weight(1f)) {
                        if (AdminConfigTab.USERS_COINS in visibleTabs) onSelectTab(AdminConfigTab.USERS_COINS)
                    }
                    AdminKpiTile("Live Now", "$activeLiveRooms", Color(0xFFF43F5E), Modifier.weight(1f)) {
                        if (AdminConfigTab.LIVE_ROOMS in visibleTabs) onSelectTab(AdminConfigTab.LIVE_ROOMS)
                    }
                    AdminKpiTile("Withdrawals", "$pendingWithdrawals", AdminEmerald, Modifier.weight(1f)) {
                        if (AdminConfigTab.WITHDRAWALS in visibleTabs) onSelectTab(AdminConfigTab.WITHDRAWALS)
                    }
                    AdminKpiTile("Faces", "$pendingFaces", Color(0xFF14B8A6), Modifier.weight(1f)) {
                        if (AdminConfigTab.FACES in visibleTabs) onSelectTab(AdminConfigTab.FACES)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminKpiTile("Coin Sellers", "$activeCoinSellers", AdminGold, Modifier.weight(1f)) {
                        if (AdminConfigTab.COIN_SELLERS in visibleTabs) onSelectTab(AdminConfigTab.COIN_SELLERS)
                    }
                    AdminKpiTile("Agencies", "$totalAgencies", Color(0xFF818CF8), Modifier.weight(1f)) {
                        if (AdminConfigTab.AGENCY_CENTER in visibleTabs) onSelectTab(AdminConfigTab.AGENCY_CENTER)
                    }
                    AdminKpiTile("Tickets", "$openTickets", Color(0xFFFB923C), Modifier.weight(1f)) {
                        if (AdminConfigTab.SUPPORT_REPORTS in visibleTabs) onSelectTab(AdminConfigTab.SUPPORT_REPORTS)
                    }
                    AdminKpiTile("Reports", "$openReports", Color(0xFFEF4444), Modifier.weight(1f)) {
                        if (AdminConfigTab.SUPPORT_REPORTS in visibleTabs) onSelectTab(AdminConfigTab.SUPPORT_REPORTS)
                    }
                }
            }
        }

        // 3. Complete All-in-One Control Modules Directory
        item(key = "master_modules_header") {
            Text(
                text = "All App Control Modules (${shortcuts.size})",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        items(shortcuts.chunked(2), key = { row -> row.joinToString("_") { it.tab.name } }) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { mod ->
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, mod.accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectTab(mod.tab) }
                            .testTag("admin_module_card_${mod.tab.name.lowercase()}")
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
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(mod.accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(mod.icon, contentDescription = null, tint = mod.accent, modifier = Modifier.size(19.dp))
                                }
                                if (mod.badgeCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = mod.accent.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = "${mod.badgeCount}",
                                            color = mod.accent,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = AdminMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = mod.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = mod.subtitle,
                                color = AdminMuted,
                                fontSize = 10.8.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AdminKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(value, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(label, color = AdminMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MasterAdminUsersAndCoinsSection(
    isCeo: Boolean,
    allUsers: List<UserProfile>,
    selectedUser: UserProfile?,
    searchingUser: Boolean,
    busyTag: String?,
    onSearchUser: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit,
    onSyncAllIds: () -> Unit,
    onAdjustCoins: (UserProfile, Long, String, String) -> Unit,
    onUpdateAccount: (UserProfile, String, String, Int, String, String) -> Unit
) {
    val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var searchQuery by remember { mutableStateOf("") }
    var coinAmountInput by remember { mutableStateOf("100000") }
    var coinNoteInput by remember { mutableStateOf("") }

    val filteredUsers = remember(allUsers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) allUsers.take(25)
        else allUsers.filter { u ->
            u.displayName.lowercase().contains(q) ||
                u.lalaId.lowercase().contains(q) ||
                (u.email?.lowercase()?.contains(q) == true) ||
                u.userId.lowercase().contains(q)
        }.take(25)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "user_search_bar") {
            AdminSectionCard(title = "Global User Search, IDs & Unlimited Coins (${allUsers.size} Users)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Lala ID, Name, Email or UID", color = AdminMuted, fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchUser(searchQuery) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AdminGold,
                            unfocusedBorderColor = AdminBorder
                        ),
                        modifier = Modifier.weight(1f).testTag("master_admin_user_search")
                    )
                    Button(
                        onClick = { onSearchUser(searchQuery) },
                        enabled = !searchingUser && searchQuery.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                        modifier = Modifier.height(52.dp)
                    ) {
                        if (searchingUser) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = "Search User")
                        }
                    }
                }
                if (isCeo) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onSyncAllIds,
                        enabled = busyTag == null,
                        border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = AdminGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync All Registered User IDs into Global Search", color = AdminGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (selectedUser != null) {
            item(key = "selected_user_control_${selectedUser.userId}") {
                var editName by remember(selectedUser.userId, selectedUser.displayName) { mutableStateOf(selectedUser.displayName) }
                var editLalaId by remember(selectedUser.userId, selectedUser.lalaId) { mutableStateOf(selectedUser.lalaId) }
                var editVip by remember(selectedUser.userId, selectedUser.vipTier) { mutableIntStateOf(selectedUser.vipTier) }
                var editBadge by remember(selectedUser.userId, selectedUser.specialBadge) { mutableStateOf(selectedUser.specialBadge ?: "") }
                var editStatus by remember(selectedUser.userId, selectedUser.accountStatus) { mutableStateOf(selectedUser.accountStatus.ifBlank { "active" }) }

                AdminSectionCard(title = "Selected User: ${selectedUser.displayName} (ID ${selectedUser.lalaId})") {
                    Text(
                        text = "Coins: ${nf.format(selectedUser.coinsBalance)} • Gems: ${nf.format(selectedUser.pointsBalance + selectedUser.rewardPointsBalance)} • Role: ${selectedUser.role} • Status: ${selectedUser.accountStatus}",
                        color = AdminGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))

                    // Unlimited Coins Credit / Deduct
                    Text("Instant Coin Credit / Deduction", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("10K" to 10_000L, "100K" to 100_000L, "1M" to 1_000_000L, "10M" to 10_000_000L, "100M" to 100_000_000L).forEach { (lbl, amt) ->
                            FilterChip(
                                selected = coinAmountInput == amt.toString(),
                                onClick = { coinAmountInput = amt.toString() },
                                label = { Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AdminGold,
                                    selectedLabelColor = AdminBg,
                                    containerColor = AdminBg,
                                    labelColor = Color.White
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    AdminNumberField("Coins Amount", coinAmountInput, { coinAmountInput = it }, "master_admin_coin_amount")
                    Spacer(Modifier.height(6.dp))
                    AdminTextField("Audit Reason / Note (Optional)", coinNoteInput, { coinNoteInput = it }, "master_admin_coin_note")
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val amt = coinAmountInput.toLongOrNull() ?: 0L
                                onAdjustCoins(selectedUser, amt, "add", coinNoteInput)
                            },
                            enabled = busyTag == null,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                            modifier = Modifier.weight(1f).testTag("master_admin_add_coins_btn")
                        ) {
                            Text("+ Add Coins", color = Color.White, fontWeight = FontWeight.ExtraBold)
                        }
                        Button(
                            onClick = {
                                val amt = coinAmountInput.toLongOrNull() ?: 0L
                                onAdjustCoins(selectedUser, amt, "deduct", coinNoteInput)
                            },
                            enabled = busyTag == null,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                            modifier = Modifier.weight(1f).testTag("master_admin_deduct_coins_btn")
                        ) {
                            Text("- Deduct", color = Color.White, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Account ID, VIP, Badge & Ban Control", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    AdminTextField("Display Name", editName, { editName = it }, "master_admin_edit_name")
                    Spacer(Modifier.height(6.dp))
                    AdminTextField("Custom Lala ID (4–24 chars)", editLalaId, { editLalaId = it }, "master_admin_edit_lalaid")
                    Spacer(Modifier.height(6.dp))
                    AdminNumberField("VIP Tier (0–10)", editVip.toString(), { editVip = (it.toIntOrNull() ?: 0).coerceIn(0, 10) }, "master_admin_edit_vip")
                    Spacer(Modifier.height(6.dp))
                    AdminTextField("Special Badge (e.g. Official, King, VIP)", editBadge, { editBadge = it }, "master_admin_edit_badge")
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("active" to "Active", "suspended" to "Suspended", "banned" to "Banned").forEach { (key, label) ->
                            val activeChoice = editStatus.equals(key, ignoreCase = true)
                            FilterChip(
                                selected = activeChoice,
                                onClick = { editStatus = key },
                                label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = when (key) {
                                        "active" -> AdminEmerald
                                        "suspended" -> Color(0xFFF59E0B)
                                        else -> AdminCrimson
                                    },
                                    selectedLabelColor = Color.White,
                                    containerColor = AdminBg,
                                    labelColor = AdminMuted
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onUpdateAccount(selectedUser, editName, editLalaId, editVip, editBadge, editStatus)
                        },
                        enabled = busyTag == null,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("master_admin_save_user_btn")
                    ) {
                        Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save User Profile, ID & Status", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        item(key = "users_directory_header") {
            Text(
                text = "Registered Users (${filteredUsers.size} shown)",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        items(filteredUsers, key = { it.userId }) { user ->
            val isSel = selectedUser?.userId == user.userId
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = if (isSel) AdminPurple.copy(alpha = 0.25f) else AdminCardBg,
                border = BorderStroke(1.dp, if (isSel) AdminGold else AdminBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectUser(user) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${user.displayName} • ID ${user.lalaId}",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${nf.format(user.coinsBalance)} coins • VIP ${user.vipTier} • ${user.role} • ${user.accountStatus}",
                            color = AdminMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (isSel) "Selected" else "Manage",
                        color = if (isSel) AdminGold else Color(0xFFC084FC),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun MasterAdminCoinSellersSection(
    isCeo: Boolean,
    allUsers: List<UserProfile>,
    selectedUser: UserProfile?,
    coinSellers: List<CoinSeller>,
    busyTag: String?,
    onSearchUser: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit,
    onHireOrUpdate: (
        target: UserProfile,
        coinBalance: Long,
        countryCode: String,
        countryName: String,
        countryFlag: String,
        whatsappNumber: String,
        paymentMethods: List<String>,
        bankAccountDetails: String,
        active: Boolean
    ) -> Unit,
    onRemoveSeller: (CoinSeller) -> Unit,
    onNotify: (String) -> Unit
) {
    val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var query by remember { mutableStateOf("") }
    var countryPickerRequest by remember { mutableStateOf<Pair<String, (CountryRegionItem) -> Unit>?>(null) }

    countryPickerRequest?.let { (currentIso, onPicked) ->
        CountryRegionPickerScreen(
            selectedIsoCode = currentIso,
            onSelectCountry = { picked ->
                onPicked(picked)
                countryPickerRequest = null
            },
            onBack = { countryPickerRequest = null }
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isCeo) {
            item(key = "cs_search_card") {
                AdminSectionCard(title = "Hire or Edit Official Coin Seller (Country + Flag + WhatsApp)") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search User by Lala ID / Name / Email", color = AdminMuted, fontSize = 12.sp) },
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
                            Icon(Icons.Rounded.Search, contentDescription = "Find User")
                        }
                    }
                    if (selectedUser == null && allUsers.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Tap a recent user to appoint as Coin Seller:", color = AdminMuted, fontSize = 11.5.sp)
                        Spacer(Modifier.height(6.dp))
                        allUsers.take(5).forEach { u ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectUser(u) }
                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${u.displayName} (ID ${u.lalaId})", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Text("Select", color = AdminGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (selectedUser != null) {
                val existing = coinSellers.firstOrNull { it.sellerUid == selectedUser.userId }
                item(key = "cs_hire_form_${selectedUser.userId}") {
                    OwnerCoinSellerHireFormCard(
                        targetUser = selectedUser,
                        existingSeller = existing,
                        sellerManageBusy = busyTag == "coin_seller",
                        lastSellerActionSummary = null,
                        onOpenCountryPicker = { currentIso, onPicked ->
                            countryPickerRequest = currentIso to onPicked
                        },
                        onSaveSeller = { target, bal, iso, cname, flag, wa, banks, bankDetails, active ->
                            onHireOrUpdate(target, bal, iso, cname, flag, wa, banks, bankDetails, active)
                        },
                        onNotify = onNotify
                    )
                }
            }
        }

        item(key = "cs_list_header") {
            Text(
                text = "Hired Official Coin Sellers (${coinSellers.size})",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        items(coinSellers, key = { it.sellerUid.ifBlank { it.id } }) { seller ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, if (seller.active) AdminGold.copy(alpha = 0.45f) else AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val resolvedSellerName = seller.displayName.trim()
                            .ifBlank { allUsers.firstOrNull { it.userId == seller.sellerUid }?.displayName?.trim().orEmpty() }
                            .ifBlank { "Official Coin Seller" }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${seller.countryFlag.ifBlank { "🌍" }} $resolvedSellerName (ID ${seller.lalaId})",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${seller.countryName.ifBlank { seller.countryCode }} • Stock: ${nf.format(seller.coinBalance)} coins • ${if (seller.active) "ACTIVE" else "PAUSED"}",
                                color = AdminGold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (seller.whatsappNumber.isNotBlank()) {
                                Text("WhatsApp: ${seller.whatsappNumber}", color = AdminMuted, fontSize = 11.sp)
                            }
                            if (seller.paymentMethods.isNotEmpty()) {
                                Text("Banks: ${seller.paymentMethods.joinToString(", ")}", color = AdminMuted, fontSize = 11.sp)
                            }
                        }
                        if (isCeo) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val match = allUsers.firstOrNull { it.userId == seller.sellerUid }
                                            ?: UserProfile(
                                                userId = seller.sellerUid,
                                                displayName = seller.displayName,
                                                lalaId = seller.lalaId,
                                                countryCode = seller.countryCode,
                                                countryName = seller.countryName
                                            )
                                        onSelectUser(match)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Seller", tint = AdminGold, modifier = Modifier.size(15.dp))
                                }
                                OutlinedButton(
                                    onClick = { onRemoveSeller(seller) },
                                    enabled = busyTag == null,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, AdminCrimson.copy(alpha = 0.7f))
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Seller", tint = AdminCrimson, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

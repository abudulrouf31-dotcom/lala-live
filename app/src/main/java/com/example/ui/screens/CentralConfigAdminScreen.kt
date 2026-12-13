package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.AdminAuditLog
import com.example.data.AppSettings
import com.example.data.GiftCenterItem
import com.example.data.OfficialAnnouncement
import com.example.data.faceverification.FaceVerificationLog
import com.example.data.faceverification.FaceVerificationRequest
import com.example.data.PromoBanner
import com.example.data.StaffRole
import com.example.data.config.CoinPackageConfig
import com.example.data.config.ConfigMutationResult
import com.example.data.config.ConfigSyncMetadata
import com.example.data.config.ConfigVersionEntry
import com.example.data.level.LevelConfig
import com.example.data.level.VipConfig
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.HostInviteRecord
import com.example.data.policy.HostViolationRecord
import com.example.data.policy.PlatformPolicyConfig
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemType

import com.example.data.AdminPermission
import com.example.data.CoinSeller
import com.example.data.LiveRoom
import com.example.data.SafetyReport
import com.example.data.StaffRoleType
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.data.WithdrawalRequest

internal val AdminBg = Color(0xFF0E0B1A)
internal val AdminCardBg = Color(0xFF1A1430)
internal val AdminBorder = Color(0xFF332859)
internal val AdminGold = Color(0xFFFACC15)
internal val AdminPurple = Color(0xFF9333EA)
internal val AdminEmerald = Color(0xFF22C55E)
internal val AdminCrimson = Color(0xFFEF4444)
internal val AdminMuted = Color(0xFFA7A2C2)

internal enum class AdminConfigTab(val title: String) {
    OVERVIEW("Overview"),
    USERS_COINS("Users & Coins"),
    COIN_SELLERS("Coin Sellers"),
    LIVE_ROOMS("Live Rooms"),
    WITHDRAWALS("Withdrawals"),
    PAYROLL("Payroll"),
    STAFF_ROLES("Staff & Roles"),
    SUPPORT_REPORTS("Support & Safety"),
    FRUIT_ROLLER("Fruit Roller"),
    AGENCY_CENTER("Agency Center"),
    FACES("Faces & Liveness"),
    ECONOMY("Economy & Limits"),
    GIFTS("Gifts"),
    STORE("Store & Frames"),
    BANNERS("Banners"),
    PACKAGES("Coin Packs"),
    LEVELS_VIP("Levels & VIP"),
    OWNER_SECURITY("Owner Security"),
    SERVER_SYNC("Server Sync & Reset"),
    NOTICES_LOG("Notices & Audit")
}

/**
 * In-APK Centralized Admin Configuration Center.
 * Reads & writes the EXACT SAME authoritative Firestore configuration collections
 * used by the mobile app and Web Admin Panel, displaying real backend-confirmed
 * success/failure status and incrementing `configVersion` on every change.
 */
@Composable
fun CentralConfigAdminScreen(
    actorUid: String,
    actorName: String,
    isCeo: Boolean,
    staffRole: StaffRole?,
    appSettings: AppSettings,
    syncMetadata: ConfigSyncMetadata,
    adminGifts: List<GiftCenterItem>,
    adminBanners: List<PromoBanner>,
    adminCoinPackages: List<CoinPackageConfig>,
    adminVirtualItems: List<VirtualItem>,
    adminAnnouncements: List<OfficialAnnouncement>,
    levelConfig: LevelConfig,
    vipConfig: VipConfig,
    configVersions: List<ConfigVersionEntry>,
    configAuditLogs: List<AdminAuditLog>,
    savingDomain: String?,
    lastMutationResult: ConfigMutationResult?,
    onDismissResult: () -> Unit,
    onForceRefresh: () -> Unit,
    onSaveEconomy: (AppSettings) -> Unit,
    onSaveGift: (GiftCenterItem, GiftCenterItem?) -> Unit,
    onRemoveGift: (GiftCenterItem) -> Unit,
    onSaveBanner: (
        bannerId: String?,
        title: String,
        subtitle: String,
        placement: String,
        actionTarget: String,
        priority: Int,
        active: Boolean,
        mediaUrl: String?
    ) -> Unit,
    onDeleteBanner: (PromoBanner) -> Unit,
    onSaveCoinPackage: (CoinPackageConfig) -> Unit,
    onDeleteCoinPackage: (CoinPackageConfig) -> Unit,
    onSaveVirtualItem: (
        existingId: String?,
        name: String,
        description: String,
        itemType: VirtualItemType,
        assetUrl: String,
        fileFormat: String,
        durationOptions: List<VirtualItemDurationOption>,
        published: Boolean,
        archived: Boolean,
        displayOrder: Int,
        minVipTier: Int,
        pickedUri: Uri?
    ) -> Unit,
    onSetVirtualItemStatus: (VirtualItem, String) -> Unit,
    onSaveLevelConfig: (LevelConfig, String) -> Unit,
    onSaveVipConfig: (VipConfig) -> Unit,
    onSaveAnnouncement: (
        id: String?,
        title: String,
        body: String,
        actionLabel: String,
        actionTarget: String,
        active: Boolean
    ) -> Unit,
    onDeleteAnnouncement: (OfficialAnnouncement) -> Unit,
    onRollbackVersion: (ConfigVersionEntry) -> Unit,
    platformPolicy: PlatformPolicyConfig = PlatformPolicyConfig(),
    ceoAgencies: List<AgentProfile> = emptyList(),
    ceoHosts: List<HostRecord> = emptyList(),
    ceoAgencyBadges: List<AgencyBadgeRecord> = emptyList(),
    ceoHostInvites: List<HostInviteRecord> = emptyList(),
    ceoHostViolations: List<HostViolationRecord> = emptyList(),
    agencyCenterBusy: Boolean = false,
    onOpenAgencyForUserByCeo: (UserProfile, String, String, Int) -> Unit = { _, _, _, _ -> },
    onSaveAgencyCommissionTiers: (List<Int>) -> Unit = {},
    onUpdateAgencyByCeo: (AgentProfile, String, Int) -> Unit = { _, _, _ -> },
    onReviewAgencyBadgeByCeo: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onIssueHostViolationByCeo: (HostRecord, String, String, String, Int, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onRefreshAllUsersLevels: () -> Unit = {},
    onSweepStaleLiveRooms: () -> Unit = {},
    onResetAllUsersCoins: (Boolean) -> Unit = {},
    faceRequests: List<FaceVerificationRequest> = emptyList(),
    faceLogs: List<FaceVerificationLog> = emptyList(),
    faceActionBusy: Boolean = false,
    onApproveFace: (FaceVerificationRequest, String) -> Unit = { _, _ -> },
    onRejectFace: (FaceVerificationRequest, String) -> Unit = { _, _ -> },
    onSuspendFaceAccount: (FaceVerificationRequest, String) -> Unit = { _, _ -> },
    allUsers: List<UserProfile> = emptyList(),
    selectedAdminUser: UserProfile? = null,
    searchingAdminUser: Boolean = false,
    allLiveRooms: List<LiveRoom> = emptyList(),
    allWithdrawals: List<WithdrawalRequest> = emptyList(),
    allStaffRoles: List<StaffRole> = emptyList(),
    allCoinSellers: List<CoinSeller> = emptyList(),
    allSupportTickets: List<SupportTicket> = emptyList(),
    allSafetyReports: List<SafetyReport> = emptyList(),
    masterBusyTag: String? = null,
    masterOpStatus: Pair<Boolean, String>? = null,
    onDismissMasterStatus: () -> Unit = {},
    onSearchAdminUser: (String) -> Unit = {},
    onSelectAdminUser: (UserProfile) -> Unit = {},
    onSyncAllRegisteredIds: () -> Unit = {},
    onAdminAdjustUserCoins: (UserProfile, Long, String, String) -> Unit = { _, _, _, _ -> },
    onAdminUpdateUserAccount: (UserProfile, String, String, Int, String, String) -> Unit = { _, _, _, _, _, _ -> },
    onAdminHireOrUpdateCoinSeller: (UserProfile, Long, String, String, String, String, List<String>, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onAdminRemoveCoinSeller: (CoinSeller) -> Unit = {},
    onAdminModerateLiveRoom: (LiveRoom, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onAdminBoostLiveRoom: (LiveRoom, Boolean, Boolean, Int) -> Unit = { _, _, _, _ -> },
    onAdminUpdateWithdrawal: (WithdrawalRequest, String) -> Unit = { _, _ -> },
    onAdminSaveStaffRole: (UserProfile, StaffRoleType, Boolean, Long, Set<AdminPermission>) -> Unit = { _, _, _, _, _ -> },
    onAdminReplyTicket: (SupportTicket, String) -> Unit = { _, _ -> },
    onAdminResolveTicket: (String) -> Unit = {},
    onAdminResolveReport: (String, String) -> Unit = { _, _ -> },
    payrollConfig: com.example.data.payroll.PayrollConfig = com.example.data.payroll.PayrollConfig(),
    payrollAgents: List<com.example.data.payroll.PayrollAgentRecord> = emptyList(),
    payrollOrders: List<com.example.data.payroll.PayrollOrder> = emptyList(),
    payrollBusy: Boolean = false,
    onAdminAssignPayrollAgent: (UserProfile, Boolean, List<String>, List<String>) -> Unit = { _, _, _, _ -> },
    onAdminSavePayrollConfig: (com.example.data.payroll.PayrollConfig) -> Unit = {},
    onAdminResolvePayrollCredit: (com.example.data.payroll.PayrollOrder, String) -> Unit = { _, _ -> },
    onAdminResolvePayrollRefund: (com.example.data.payroll.PayrollOrder, String) -> Unit = { _, _ -> },
    onAdminReturnPayrollToPool: (com.example.data.payroll.PayrollOrder, String) -> Unit = { _, _ -> },
    onNotify: (String) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val authorized = isCeo || staffRole?.active == true
    var selectedTab by remember { mutableStateOf(AdminConfigTab.OVERVIEW) }

    Scaffold(
        containerColor = AdminBg,
        topBar = {
            Surface(color = AdminCardBg, shadowElevation = 4.dp) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("admin_config_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = AdminGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCeo) "Master App Control Panel" else "Admin Control Panel",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "v${syncMetadata.configVersion} • App + Web Live Sync • ${syncMetadata.lastChangedDomain}",
                                color = AdminGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(
                            onClick = onForceRefresh,
                            enabled = savingDomain == null,
                            modifier = Modifier.testTag("admin_config_force_refresh")
                        ) {
                            if (savingDomain == "refresh") {
                                CircularProgressIndicator(
                                    color = AdminGold,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Invalidate Cache & Sync", tint = AdminGold)
                            }
                        }
                    }

                    // Backend-confirmed status banner (config mutations + master operations)
                    val activeBanner: Triple<Boolean, String, () -> Unit>? = when {
                        masterOpStatus != null -> Triple(masterOpStatus.first, masterOpStatus.second, onDismissMasterStatus)
                        lastMutationResult != null -> Triple(lastMutationResult.success, lastMutationResult.message, onDismissResult)
                        else -> null
                    }
                    activeBanner?.let { (ok, msg, dismiss) ->
                        Surface(
                            color = if (ok) AdminEmerald.copy(alpha = 0.16f) else AdminCrimson.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, if (ok) AdminEmerald else AdminCrimson),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("admin_config_status_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (ok) AdminEmerald else AdminCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = msg,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = dismiss, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = AdminMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    val visibleAdminTabs = remember(isCeo, staffRole) {
                        if (isCeo) AdminConfigTab.entries
                        else AdminConfigTab.entries.filter { tab ->
                            when (tab) {
                                AdminConfigTab.OVERVIEW -> true
                                AdminConfigTab.USERS_COINS -> staffRole?.hasPermission(AdminPermission.USER_MANAGEMENT) == true ||
                                    staffRole?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true
                                AdminConfigTab.COIN_SELLERS -> staffRole?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true
                                AdminConfigTab.LIVE_ROOMS -> staffRole?.hasPermission(AdminPermission.LIVE_ROOM_MANAGEMENT) == true ||
                                    staffRole?.hasPermission(AdminPermission.LIVE_BOOST) == true
                                AdminConfigTab.WITHDRAWALS -> staffRole?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true
                                AdminConfigTab.PAYROLL -> staffRole?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true
                                AdminConfigTab.STAFF_ROLES -> staffRole?.hasPermission(AdminPermission.ADMIN_CREATION) == true ||
                                    staffRole?.hasPermission(AdminPermission.PERMISSION_MANAGEMENT) == true
                                AdminConfigTab.SUPPORT_REPORTS -> staffRole?.hasPermission(AdminPermission.MODERATION) == true
                                AdminConfigTab.OWNER_SECURITY, AdminConfigTab.SERVER_SYNC -> false
                                else -> true
                            }
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleAdminTabs) { tab ->
                            val isCeoTab = tab == AdminConfigTab.OVERVIEW ||
                                tab == AdminConfigTab.OWNER_SECURITY ||
                                tab == AdminConfigTab.SERVER_SYNC
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                label = { Text(tab.title, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (isCeoTab) AdminGold else AdminPurple,
                                    selectedLabelColor = if (isCeoTab) AdminBg else Color.White,
                                    containerColor = AdminBg,
                                    labelColor = if (isCeoTab) AdminGold else AdminMuted
                                ),
                                modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (!authorized) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Access Denied: CEO or active Admin permission required.",
                    color = AdminCrimson,
                    fontWeight = FontWeight.Bold
                )
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            val activeVisibleTabs = remember(isCeo, staffRole) {
                if (isCeo) AdminConfigTab.entries
                else AdminConfigTab.entries.filter { tab ->
                    when (tab) {
                        AdminConfigTab.OVERVIEW -> true
                        AdminConfigTab.USERS_COINS -> staffRole?.hasPermission(AdminPermission.USER_MANAGEMENT) == true ||
                            staffRole?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true
                        AdminConfigTab.COIN_SELLERS -> staffRole?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true
                        AdminConfigTab.LIVE_ROOMS -> staffRole?.hasPermission(AdminPermission.LIVE_ROOM_MANAGEMENT) == true ||
                            staffRole?.hasPermission(AdminPermission.LIVE_BOOST) == true
                        AdminConfigTab.WITHDRAWALS -> staffRole?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true
                        AdminConfigTab.PAYROLL -> staffRole?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true
                        AdminConfigTab.STAFF_ROLES -> staffRole?.hasPermission(AdminPermission.ADMIN_CREATION) == true ||
                            staffRole?.hasPermission(AdminPermission.PERMISSION_MANAGEMENT) == true
                        AdminConfigTab.SUPPORT_REPORTS -> staffRole?.hasPermission(AdminPermission.MODERATION) == true
                        AdminConfigTab.OWNER_SECURITY, AdminConfigTab.SERVER_SYNC -> false
                        else -> true
                    }
                }
            }
            when (selectedTab) {
                AdminConfigTab.OVERVIEW -> MasterAdminDashboardSection(
                    isCeo = isCeo,
                    syncMetadata = syncMetadata,
                    totalUsers = allUsers.size,
                    activeLiveRooms = allLiveRooms.count { it.status == "live" },
                    pendingWithdrawals = allWithdrawals.count { it.status == "pending" },
                    pendingFaces = faceRequests.count { it.status.equals("pending", ignoreCase = true) },
                    activeCoinSellers = allCoinSellers.count { it.active },
                    totalAgencies = ceoAgencies.size,
                    openTickets = allSupportTickets.count { it.status != "solved" },
                    openReports = allSafetyReports.count { it.status == "open" },
                    totalStaff = allStaffRoles.count { it.active },
                    payrollIssues = payrollOrders.count { it.status == "issue" },
                    visibleTabs = activeVisibleTabs,
                    onSelectTab = { selectedTab = it },
                    onNotify = onNotify
                )
                AdminConfigTab.USERS_COINS -> MasterAdminUsersAndCoinsSection(
                    isCeo = isCeo,
                    allUsers = allUsers,
                    selectedUser = selectedAdminUser,
                    searchingUser = searchingAdminUser,
                    busyTag = masterBusyTag,
                    onSearchUser = onSearchAdminUser,
                    onSelectUser = onSelectAdminUser,
                    onSyncAllIds = onSyncAllRegisteredIds,
                    onAdjustCoins = onAdminAdjustUserCoins,
                    onUpdateAccount = onAdminUpdateUserAccount
                )
                AdminConfigTab.COIN_SELLERS -> MasterAdminCoinSellersSection(
                    isCeo = isCeo,
                    allUsers = allUsers,
                    selectedUser = selectedAdminUser,
                    coinSellers = allCoinSellers,
                    busyTag = masterBusyTag,
                    onSearchUser = onSearchAdminUser,
                    onSelectUser = onSelectAdminUser,
                    onHireOrUpdate = onAdminHireOrUpdateCoinSeller,
                    onRemoveSeller = onAdminRemoveCoinSeller,
                    onNotify = onNotify
                )
                AdminConfigTab.LIVE_ROOMS -> MasterAdminLiveRoomsSection(
                    liveRooms = allLiveRooms,
                    busyTag = masterBusyTag,
                    onModerateRoom = onAdminModerateLiveRoom,
                    onBoostRoom = onAdminBoostLiveRoom
                )
                AdminConfigTab.WITHDRAWALS -> MasterAdminWithdrawalsSection(
                    withdrawals = allWithdrawals,
                    busyTag = masterBusyTag,
                    onUpdateStatus = onAdminUpdateWithdrawal
                )
                AdminConfigTab.PAYROLL -> com.example.ui.payroll.PayrollAdminSection(
                    actorUid = actorUid,
                    isCeo = isCeo,
                    allUsers = allUsers,
                    selectedUser = selectedAdminUser,
                    payrollConfig = payrollConfig,
                    allAgents = payrollAgents,
                    allOrders = payrollOrders,
                    busy = payrollBusy,
                    onSearchUser = onSearchAdminUser,
                    onSelectUser = onSelectAdminUser,
                    onAssignAgent = onAdminAssignPayrollAgent,
                    onSaveConfig = onAdminSavePayrollConfig,
                    onResolveCreditPayroll = onAdminResolvePayrollCredit,
                    onResolveRefundHost = onAdminResolvePayrollRefund,
                    onReturnToPool = onAdminReturnPayrollToPool,
                    onCopyMessage = onNotify
                )
                AdminConfigTab.STAFF_ROLES -> MasterAdminStaffRolesSection(
                    allUsers = allUsers,
                    selectedUser = selectedAdminUser,
                    staffRoles = allStaffRoles,
                    busyTag = masterBusyTag,
                    onSearchUser = onSearchAdminUser,
                    onSelectUser = onSelectAdminUser,
                    onSaveStaffRole = onAdminSaveStaffRole
                )
                AdminConfigTab.SUPPORT_REPORTS -> MasterAdminSupportAndReportsSection(
                    tickets = allSupportTickets,
                    reports = allSafetyReports,
                    busyTag = masterBusyTag,
                    onReplyTicket = onAdminReplyTicket,
                    onResolveTicket = onAdminResolveTicket,
                    onResolveReport = onAdminResolveReport
                )
                AdminConfigTab.ECONOMY -> EconomySettingsSection(
                    appSettings = appSettings,
                    saving = savingDomain == "economy",
                    onSave = onSaveEconomy
                )
                AdminConfigTab.FACES -> AdminFacesManagementSection(
                    isCeo = isCeo,
                    staffRole = staffRole,
                    appSettings = appSettings,
                    requests = faceRequests,
                    logs = faceLogs,
                    actionBusy = faceActionBusy,
                    savingSettings = savingDomain == "economy",
                    onApprove = onApproveFace,
                    onRejectAndBlock = onRejectFace,
                    onSuspendAccount = onSuspendFaceAccount,
                    onSaveFaceSettings = onSaveEconomy
                )
                AdminConfigTab.OWNER_SECURITY -> OwnerFinancialSecuritySection(
                    actorUid = actorUid,
                    isCeo = isCeo
                )
                AdminConfigTab.SERVER_SYNC -> ServerSyncAdminSection(
                    isCeo = isCeo,
                    saving = savingDomain == "server_sync" || savingDomain == "global_coin_reset",
                    onRefreshAllLevels = onRefreshAllUsersLevels,
                    onSweepStaleRooms = onSweepStaleLiveRooms,
                    onResetAllCoins = onResetAllUsersCoins
                )
                AdminConfigTab.FRUIT_ROLLER -> com.example.ui.game.FruitRollerAdminSection(
                    fruitRollerVm = androidx.lifecycle.viewmodel.compose.viewModel(),
                    actorUid = actorUid,
                    actorName = actorName
                )
                AdminConfigTab.AGENCY_CENTER -> AgencyCenterAdminSection(
                    policy = platformPolicy,
                    agencies = ceoAgencies,
                    hosts = ceoHosts,
                    badges = ceoAgencyBadges,
                    invites = ceoHostInvites,
                    violations = ceoHostViolations,
                    busy = agencyCenterBusy,
                    allUsers = allUsers,
                    selectedUser = selectedAdminUser,
                    searchingUser = searchingAdminUser,
                    onSearchUser = onSearchAdminUser,
                    onSelectUser = onSelectAdminUser,
                    onOpenAgencyForUser = onOpenAgencyForUserByCeo,
                    onSaveCommissionTiers = onSaveAgencyCommissionTiers,
                    onUpdateAgency = onUpdateAgencyByCeo,
                    onReviewBadge = onReviewAgencyBadgeByCeo,
                    onIssueHostViolation = onIssueHostViolationByCeo
                )
                AdminConfigTab.GIFTS -> GiftsAdminSection(
                    gifts = adminGifts,
                    saving = savingDomain == "gifts",
                    onSaveGift = onSaveGift,
                    onRemoveGift = onRemoveGift
                )
                AdminConfigTab.BANNERS -> BannersAdminSection(
                    banners = adminBanners,
                    saving = savingDomain == "banners",
                    onSaveBanner = onSaveBanner,
                    onDeleteBanner = onDeleteBanner
                )
                AdminConfigTab.PACKAGES -> CoinPackagesAdminSection(
                    packages = adminCoinPackages,
                    saving = savingDomain == "coin_packages",
                    onSavePackage = onSaveCoinPackage,
                    onDeletePackage = onDeleteCoinPackage
                )
                AdminConfigTab.STORE -> VirtualStoreAdminSection(
                    items = adminVirtualItems,
                    saving = savingDomain == "store",
                    onSaveItem = onSaveVirtualItem,
                    onSetItemStatus = onSetVirtualItemStatus
                )
                AdminConfigTab.LEVELS_VIP -> LevelsAndVipAdminSection(
                    levelConfig = levelConfig,
                    vipConfig = vipConfig,
                    savingLevels = savingDomain == "levels",
                    savingVip = savingDomain == "vip",
                    onSaveLevelConfig = onSaveLevelConfig,
                    onSaveVipConfig = onSaveVipConfig
                )
                AdminConfigTab.NOTICES_LOG -> AnnouncementsAndAuditSection(
                    announcements = adminAnnouncements,
                    versions = configVersions,
                    auditLogs = configAuditLogs,
                    saving = savingDomain == "announcements" || savingDomain == "rollback",
                    onSaveAnnouncement = onSaveAnnouncement,
                    onDeleteAnnouncement = onDeleteAnnouncement,
                    onRollbackVersion = onRollbackVersion
                )
            }
        }
    }
}

@Composable
private fun EconomySettingsSection(
    appSettings: AppSettings,
    saving: Boolean,
    onSave: (AppSettings) -> Unit
) {
    var receiverPct by remember(appSettings.configVersion) { mutableStateOf(appSettings.receiverRewardPercent.toString()) }
    var agencyPct by remember(appSettings.configVersion) { mutableStateOf(appSettings.defaultAgencyCommission.toString()) }
    var hostCommPct by remember(appSettings.configVersion) { mutableStateOf(appSettings.defaultHostCommission.toString()) }
    var diamondRate by remember(appSettings.configVersion) { mutableStateOf(appSettings.pointToCoinRate.toString()) }
    var minWithdraw by remember(appSettings.configVersion) { mutableStateOf(appSettings.minWithdrawalPoints.toString()) }
    var announcement by remember(appSettings.configVersion) { mutableStateOf(appSettings.announcementText) }
    var maintenance by remember(appSettings.configVersion) { mutableStateOf(appSettings.maintenanceMode) }
    var partyEnabled by remember(appSettings.configVersion) { mutableStateOf(appSettings.partyRoomsEnabled) }
    var callsEnabled by remember(appSettings.configVersion) { mutableStateOf(appSettings.callsEnabled) }
    var audioCallsEnabled by remember(appSettings.configVersion) { mutableStateOf(appSettings.audioCallsEnabled) }
    var videoCallsEnabled by remember(appSettings.configVersion) { mutableStateOf(appSettings.videoCallsEnabled) }
    var audioCallRate by remember(appSettings.configVersion) { mutableStateOf(appSettings.audioCallCoinsPerMin.toString()) }
    var videoCallRate by remember(appSettings.configVersion) { mutableStateOf(appSettings.videoCallCoinsPerMin.toString()) }
    var callBillingMode by remember(appSettings.configVersion) { mutableStateOf(appSettings.callBillingMode) }
    var callReceiverPct by remember(appSettings.configVersion) { mutableStateOf(appSettings.callReceiverRewardPercent.toString()) }
    var callMinLevel by remember(appSettings.configVersion) { mutableStateOf(appSettings.callMinWealthLevel.toString()) }
    var callFriendsOnly by remember(appSettings.configVersion) { mutableStateOf(appSettings.callMutualFriendsOnly) }
    var callMaxMinutes by remember(appSettings.configVersion) { mutableStateOf(appSettings.callMaxDurationMinutes.toString()) }
    var pkDefaultDurationSecs by remember(appSettings.configVersion) { mutableStateOf(appSettings.pkDefaultDurationSeconds.toString()) }
    var pkScoreMultiplier by remember(appSettings.configVersion) { mutableStateOf(appSettings.pkGiftScoreMultiplier.toString()) }
    var requireFace by remember(appSettings.configVersion) { mutableStateOf(appSettings.requireFaceVerificationForLive) }

    val parsedRecv = receiverPct.toIntOrNull()?.coerceIn(1, 99) ?: 70
    val computedPlatform = (100 - parsedRecv).coerceIn(1, 99)
    val parsedAudioRate = (audioCallRate.toIntOrNull() ?: appSettings.audioCallCoinsPerMin).coerceIn(0, 100_000)
    val parsedVideoRate = (videoCallRate.toIntOrNull() ?: appSettings.videoCallCoinsPerMin).coerceIn(0, 100_000)
    val parsedCallRecvPct = (callReceiverPct.toIntOrNull() ?: appSettings.callReceiverRewardPercent).coerceIn(0, 90)
    val parsedCallMinLv = (callMinLevel.toIntOrNull() ?: appSettings.callMinWealthLevel).coerceIn(0, 100)
    val parsedCallMaxMin = (callMaxMinutes.toIntOrNull() ?: appSettings.callMaxDurationMinutes).coerceIn(1, 240)
    val parsedPkDurationSecs = (pkDefaultDurationSecs.toIntOrNull() ?: appSettings.pkDefaultDurationSeconds).coerceIn(60, 1800)
    val parsedPkMultiplier = (pkScoreMultiplier.toDoubleOrNull() ?: appSettings.pkGiftScoreMultiplier).coerceIn(0.1, 10.0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(title = "Calling Security & Coin Billing (Live Control)") {
                Text(
                    text = "Set how many Coins are deducted per ${if (callBillingMode == "per_call") "call (flat)" else "minute"} for Audio & Video calls. Receiver earns $parsedCallRecvPct% as Diamonds; Platform keeps ${100 - parsedCallRecvPct}%.",
                    color = AdminGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                AdminToggleRow("Master Calling Enabled", callsEnabled) { callsEnabled = it }
                AdminToggleRow("Audio Calls Enabled", audioCallsEnabled) { audioCallsEnabled = it }
                AdminToggleRow("Video Calls Enabled", videoCallsEnabled) { videoCallsEnabled = it }
                AdminToggleRow("Security: Mutual Friends Only", callFriendsOnly) { callFriendsOnly = it }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = callBillingMode == "per_minute",
                        onClick = { callBillingMode = "per_minute" },
                        label = { Text("Per Minute", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("admin_call_mode_per_min")
                    )
                    FilterChip(
                        selected = callBillingMode == "per_call",
                        onClick = { callBillingMode = "per_call" },
                        label = { Text("Per Call (Flat)", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("admin_call_mode_per_call")
                    )
                }
                Spacer(Modifier.height(8.dp))
                AdminNumberField(
                    "Audio Call Cost (Coins ${if (callBillingMode == "per_call") "per call" else "per min"}, 0 = Free)",
                    audioCallRate,
                    { audioCallRate = it },
                    "admin_input_audio_call_rate"
                )
                Spacer(Modifier.height(8.dp))
                AdminNumberField(
                    "Video Call Cost (Coins ${if (callBillingMode == "per_call") "per call" else "per min"}, 0 = Free)",
                    videoCallRate,
                    { videoCallRate = it },
                    "admin_input_video_call_rate"
                )
                Spacer(Modifier.height(8.dp))
                AdminNumberField(
                    "Call Receiver Diamond Share % (0–90)",
                    callReceiverPct,
                    { callReceiverPct = it },
                    "admin_input_call_recv_pct"
                )
                Spacer(Modifier.height(8.dp))
                AdminNumberField(
                    "Security: Min Wealth Level to Call (0 = All Users)",
                    callMinLevel,
                    { callMinLevel = it },
                    "admin_input_call_min_level"
                )
                Spacer(Modifier.height(8.dp))
                AdminNumberField(
                    "Security: Max Call Duration Cap (Minutes, 1–240)",
                    callMaxMinutes,
                    { callMaxMinutes = it },
                    "admin_input_call_max_min"
                )
            }
        }
        item {
            AdminSectionCard(title = "Revenue Split & Commissions (Live Backend)") {
                Text(
                    text = "Sender pays 100%. Host receives $parsedRecv% • Platform retains $computedPlatform%. Agency earns L1–L5 (4%–20%) of Host's $parsedRecv% base.",
                    color = AdminGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                AdminNumberField("Host Receiving % (1–99)", receiverPct, { receiverPct = it }, "admin_input_host_pct")
                Spacer(Modifier.height(8.dp))
                AdminNumberField("Default Agency L1 Rate % (4–20, edit all 5 in Agency Center tab)", agencyPct, { agencyPct = it }, "admin_input_agency_pct")
                Spacer(Modifier.height(8.dp))
                AdminNumberField("Default Host Commission % (0–80)", hostCommPct, { hostCommPct = it }, "admin_input_host_comm")
            }
        }
        item {
            AdminSectionCard(title = "Diamond Conversion & Withdrawal Limits") {
                AdminNumberField("Diamond-to-Coin Rate (per 100 diamonds)", diamondRate, { diamondRate = it }, "admin_input_diamond_rate")
                Spacer(Modifier.height(8.dp))
                AdminNumberField("Minimum Withdrawal Limit (Diamonds, >= 1000)", minWithdraw, { minWithdraw = it }, "admin_input_min_withdraw")
            }
        }
        item {
            AdminSectionCard(title = "PK Battle Backend Engine (Server-Authoritative)") {
                Text(
                    text = "Default timer: ${parsedPkDurationSecs}s (${parsedPkDurationSecs / 60} min) • Verified Gift-to-PK Score Multiplier: ${parsedPkMultiplier}x. Enforced server-side by Cloud Functions.",
                    color = AdminGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                AdminNumberField(
                    "Default PK Duration (Seconds, 60–1800)",
                    pkDefaultDurationSecs,
                    { pkDefaultDurationSecs = it },
                    "admin_input_pk_duration_secs"
                )
                Spacer(Modifier.height(8.dp))
                AdminTextField(
                    "PK Gift Score Multiplier (0.1 – 10.0x)",
                    pkScoreMultiplier,
                    { pkScoreMultiplier = it },
                    "admin_input_pk_score_multiplier"
                )
            }
        }
        item {
            AdminSectionCard(title = "Global Announcement Ticker & Platform Switches") {
                AdminTextField("Global Ticker Announcement", announcement, { announcement = it }, "admin_input_global_announcement")
                Spacer(Modifier.height(8.dp))
                AdminToggleRow("Maintenance Mode", maintenance) { maintenance = it }
                AdminToggleRow("Party Rooms Enabled", partyEnabled) { partyEnabled = it }
                AdminToggleRow("Require Face Verification for Live", requireFace) { requireFace = it }
            }
        }
        item {
            Button(
                onClick = {
                    onSave(
                        appSettings.copy(
                            receiverRewardPercent = parsedRecv,
                            platformSharePercent = computedPlatform,
                            defaultAgencyCommission = (agencyPct.toIntOrNull() ?: appSettings.defaultAgencyCommission).coerceIn(0, 20),
                            defaultHostCommission = hostCommPct.toIntOrNull() ?: appSettings.defaultHostCommission,
                            pointToCoinRate = diamondRate.toIntOrNull() ?: appSettings.pointToCoinRate,
                            minWithdrawalPoints = minWithdraw.toIntOrNull() ?: appSettings.minWithdrawalPoints,
                            announcementText = announcement.trim(),
                            maintenanceMode = maintenance,
                            partyRoomsEnabled = partyEnabled,
                            callsEnabled = callsEnabled,
                            audioCallsEnabled = audioCallsEnabled,
                            videoCallsEnabled = videoCallsEnabled,
                            audioCallCoinsPerMin = parsedAudioRate,
                            videoCallCoinsPerMin = parsedVideoRate,
                            callBillingMode = callBillingMode,
                            callReceiverRewardPercent = parsedCallRecvPct,
                            callMinWealthLevel = parsedCallMinLv,
                            callMutualFriendsOnly = callFriendsOnly,
                            callMaxDurationMinutes = parsedCallMaxMin,
                            pkDefaultDurationSeconds = parsedPkDurationSecs,
                            pkGiftScoreMultiplier = parsedPkMultiplier,
                            requireFaceVerificationForLive = requireFace
                        )
                    )
                },
                enabled = !saving,
                colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_economy_btn")
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save & Sync Economy & Calling Settings", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
internal fun AdminSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, AdminBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
internal fun AdminTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = AdminMuted, fontSize = 12.sp) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = AdminGold,
            unfocusedBorderColor = AdminBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}

@Composable
internal fun AdminNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        label = { Text(label, color = AdminMuted, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = AdminGold,
            unfocusedBorderColor = AdminBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}

@Composable
internal fun AdminToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

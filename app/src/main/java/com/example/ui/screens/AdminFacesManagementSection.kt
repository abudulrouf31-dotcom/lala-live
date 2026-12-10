package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.StaffRole
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationLog
import com.example.data.faceverification.FaceVerificationRequest
import com.example.data.faceverification.FaceVerificationStatus
import com.example.ui.components.FaceVerificationStatusChip
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

private enum class FacesAdminSubTab(val label: String) {
    FACES_AND_DUPLICATES("Faces & Duplicates"),
    ATTEMPTS_LOG("Attempts Log"),
    SETTINGS("Policy & Roles")
}

private enum class FaceStatusFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    DUPLICATES("Duplicates"),
    VERIFIED("Verified"),
    REJECTED("Rejected")
}

private enum class CeoFaceActionType {
    APPROVE,
    REJECT_BLOCK,
    SUSPEND
}

@Composable
internal fun AdminFacesManagementSection(
    isCeo: Boolean,
    staffRole: StaffRole?,
    appSettings: AppSettings,
    requests: List<FaceVerificationRequest>,
    logs: List<FaceVerificationLog>,
    actionBusy: Boolean,
    savingSettings: Boolean,
    onApprove: (FaceVerificationRequest, String) -> Unit,
    onRejectAndBlock: (FaceVerificationRequest, String) -> Unit,
    onSuspendAccount: (FaceVerificationRequest, String) -> Unit,
    onSaveFaceSettings: (AppSettings) -> Unit
) {
    var subTab by remember { mutableStateOf(FacesAdminSubTab.FACES_AND_DUPLICATES) }
    val facePolicy = remember(appSettings) { appSettings.toFaceVerificationPolicy() }
    val canViewImages = remember(facePolicy, isCeo, staffRole) {
        facePolicy.canRoleViewFaceImages(isCeo = isCeo, staffRoleCode = staffRole?.role)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(horizontal = 12.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(FacesAdminSubTab.entries) { tab ->
                val countBadge = when (tab) {
                    FacesAdminSubTab.FACES_AND_DUPLICATES -> " (${requests.size})"
                    FacesAdminSubTab.ATTEMPTS_LOG -> " (${logs.size})"
                    FacesAdminSubTab.SETTINGS -> ""
                }
                FilterChip(
                    selected = subTab == tab,
                    onClick = { subTab = tab },
                    leadingIcon = {
                        Icon(
                            imageVector = when (tab) {
                                FacesAdminSubTab.FACES_AND_DUPLICATES -> Icons.Default.FaceRetouchingNatural
                                FacesAdminSubTab.ATTEMPTS_LOG -> Icons.Default.History
                                FacesAdminSubTab.SETTINGS -> Icons.Default.Tune
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "${tab.label}$countBadge",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AdminGold,
                        selectedLabelColor = AdminBg,
                        selectedLeadingIconColor = AdminBg,
                        containerColor = AdminCardBg,
                        labelColor = AdminMuted,
                        iconColor = AdminMuted
                    ),
                    modifier = Modifier.testTag("admin_faces_subtab_${tab.name.lowercase()}")
                )
            }
        }

        when (subTab) {
            FacesAdminSubTab.FACES_AND_DUPLICATES -> FacesAndDuplicatesSubTab(
                isCeo = isCeo,
                canViewImages = canViewImages,
                requests = requests,
                actionBusy = actionBusy,
                onApprove = onApprove,
                onRejectAndBlock = onRejectAndBlock,
                onSuspendAccount = onSuspendAccount
            )
            FacesAdminSubTab.ATTEMPTS_LOG -> FaceAttemptsLogSubTab(logs = logs)
            FacesAdminSubTab.SETTINGS -> FacePolicySettingsSubTab(
                appSettings = appSettings,
                saving = savingSettings,
                onSave = onSaveFaceSettings
            )
        }
    }
}

@Composable
private fun FacesAndDuplicatesSubTab(
    isCeo: Boolean,
    canViewImages: Boolean,
    requests: List<FaceVerificationRequest>,
    actionBusy: Boolean,
    onApprove: (FaceVerificationRequest, String) -> Unit,
    onRejectAndBlock: (FaceVerificationRequest, String) -> Unit,
    onSuspendAccount: (FaceVerificationRequest, String) -> Unit
) {
    var statusFilter by remember { mutableStateOf(FaceStatusFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingDialog by remember { mutableStateOf<Pair<FaceVerificationRequest, CeoFaceActionType>?>(null) }
    var dialogNote by remember { mutableStateOf("") }

    val deviceCounts = remember(requests) {
        requests.filter { it.deviceKey.isNotBlank() }
            .groupingBy { it.deviceKey }
            .eachCount()
    }

    val pendingCount = remember(requests) {
        requests.count {
            val st = FaceVerificationStatus.fromCode(it.status)
            st == FaceVerificationStatus.CEO_APPROVAL_REQUIRED || st == FaceVerificationStatus.PENDING_VERIFICATION
        }
    }
    val duplicateCount = remember(requests) {
        requests.count {
            FaceVerificationStatus.fromCode(it.status) == FaceVerificationStatus.DUPLICATE_DETECTED ||
                it.linkedDuplicateIds.isNotEmpty()
        }
    }
    val verifiedCount = remember(requests) {
        requests.count { FaceVerificationStatus.fromCode(it.status) == FaceVerificationStatus.VERIFIED }
    }

    val filtered = remember(requests, statusFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        requests.filter { req ->
            val st = FaceVerificationStatus.fromCode(req.status)
            val statusMatches = when (statusFilter) {
                FaceStatusFilter.ALL -> true
                FaceStatusFilter.PENDING -> st == FaceVerificationStatus.CEO_APPROVAL_REQUIRED || st == FaceVerificationStatus.PENDING_VERIFICATION
                FaceStatusFilter.DUPLICATES -> st == FaceVerificationStatus.DUPLICATE_DETECTED || req.linkedDuplicateIds.isNotEmpty()
                FaceStatusFilter.VERIFIED -> st == FaceVerificationStatus.VERIFIED
                FaceStatusFilter.REJECTED -> st == FaceVerificationStatus.REJECTED
            }
            val queryMatches = q.isBlank() ||
                req.userName.lowercase().contains(q) ||
                req.userLalaId.lowercase().contains(q) ||
                req.userId.lowercase().contains(q) ||
                req.deviceKey.lowercase().contains(q) ||
                req.outcomeCode.lowercase().contains(q)
            statusMatches && queryMatches
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FaceStatMiniCard("Pending", pendingCount.toString(), AdminGold, Modifier.weight(1f))
                FaceStatMiniCard("Duplicates", duplicateCount.toString(), AdminCrimson, Modifier.weight(1f))
                FaceStatMiniCard("Verified", verifiedCount.toString(), AdminEmerald, Modifier.weight(1f))
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, ID, device key, outcome...", color = AdminMuted, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AdminMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = AdminGold,
                    unfocusedBorderColor = AdminBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_faces_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(FaceStatusFilter.entries) { f ->
                    FilterChip(
                        selected = statusFilter == f,
                        onClick = { statusFilter = f },
                        label = { Text(f.label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AdminPurple,
                            selectedLabelColor = Color.White,
                            containerColor = AdminCardBg,
                            labelColor = AdminMuted
                        ),
                        modifier = Modifier.testTag("admin_faces_filter_${f.name.lowercase()}")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    color = AdminCardBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No face verification records match this filter.",
                        color = AdminMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(filtered, key = { it.id.ifBlank { it.requestId } }) { req ->
                AdminFaceRequestCard(
                    request = req,
                    isCeo = isCeo,
                    canViewImages = canViewImages,
                    deviceSharingCount = deviceCounts[req.deviceKey] ?: 1,
                    busy = actionBusy,
                    onOpenAction = { actionType ->
                        dialogNote = ""
                        pendingDialog = req to actionType
                    }
                )
            }
        }
    }

    pendingDialog?.let { (req, actionType) ->
        val title = when (actionType) {
            CeoFaceActionType.APPROVE -> "Approve & Activate Blue Tick"
            CeoFaceActionType.REJECT_BLOCK -> "Reject & Block Face"
            CeoFaceActionType.SUSPEND -> "Suspend Suspicious Account"
        }
        val btnColor = when (actionType) {
            CeoFaceActionType.APPROVE -> AdminEmerald
            CeoFaceActionType.REJECT_BLOCK -> AdminGold
            CeoFaceActionType.SUSPEND -> AdminCrimson
        }
        AlertDialog(
            onDismissRequest = { pendingDialog = null },
            containerColor = AdminCardBg,
            title = { Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${req.userName} (ID: ${req.userLalaId})",
                        color = AdminGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = dialogNote,
                        onValueChange = { dialogNote = it },
                        label = { Text("CEO Decision Note (Optional)", color = AdminMuted, fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AdminGold,
                            unfocusedBorderColor = AdminBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_face_decision_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val note = dialogNote.trim().ifBlank { title }
                        when (actionType) {
                            CeoFaceActionType.APPROVE -> onApprove(req, note)
                            CeoFaceActionType.REJECT_BLOCK -> onRejectAndBlock(req, note)
                            CeoFaceActionType.SUSPEND -> onSuspendAccount(req, note)
                        }
                        pendingDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = btnColor, contentColor = AdminBg),
                    modifier = Modifier.testTag("admin_face_confirm_action_btn")
                ) {
                    Text("Confirm", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDialog = null }) {
                    Text("Cancel", color = AdminMuted)
                }
            }
        )
    }
}

@Composable
private fun AdminFaceRequestCard(
    request: FaceVerificationRequest,
    isCeo: Boolean,
    canViewImages: Boolean,
    deviceSharingCount: Int,
    busy: Boolean,
    onOpenAction: (CeoFaceActionType) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }
    val dateLabel = request.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now"
    val previewUrl = request.liveScanUrl.ifBlank { request.profilePhotoUrl }
    val duplicateList = remember(request) {
        buildList {
            addAll(request.linkedDuplicateIds)
            val single = request.duplicateMatchedLalaId
            if (!single.isNullOrBlank() && none { it.contains(single) }) {
                add("ID $single (${(request.duplicateSimilarityScore * 100).roundToInt()}%)")
            }
        }
    }

    Surface(
        color = AdminCardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (duplicateList.isNotEmpty()) AdminCrimson.copy(alpha = 0.65f) else AdminBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AdminBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (canViewImages && previewUrl.isNotBlank()) {
                        AsyncImage(
                            model = previewUrl,
                            contentDescription = "Live face thumbnail for ${request.userName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Lock, contentDescription = "Protected image", tint = AdminMuted, modifier = Modifier.size(20.dp))
                            Text(
                                text = if (!canViewImages) "Hidden" else "No Photo",
                                color = AdminMuted,
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = request.userName.ifBlank { "Lala User" },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FaceVerificationStatusChip(
                            statusCode = request.status,
                            blueTickVerified = request.status == FaceVerificationStatus.VERIFIED.code,
                            darkSurface = true
                        )
                    }
                    Text(
                        text = "ID: ${request.userLalaId} • ${request.roleContext.uppercase()} • ${FaceRequestType.fromCode(request.requestType).displayLabel}",
                        color = AdminMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$dateLabel • Liveness ${(request.livenessScore * 100).roundToInt()}% • Quality ${(request.qualityScore * 100).roundToInt()}% • ${request.outcomeCode}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp
                    )
                }
            }

            if (request.deviceKey.isNotBlank()) {
                val deviceWarn = deviceSharingCount > 1
                Surface(
                    color = if (deviceWarn) AdminGold.copy(alpha = 0.14f) else AdminBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (deviceWarn) AdminGold.copy(alpha = 0.5f) else AdminBorder)
                ) {
                    Text(
                        text = "Device: ${request.deviceKey.take(12)} • Seen on $deviceSharingCount request(s)",
                        color = if (deviceWarn) AdminGold else AdminMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (duplicateList.isNotEmpty()) {
                Surface(
                    color = AdminCrimson.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AdminCrimson.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = AdminCrimson, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Duplicate Group: ${duplicateList.joinToString(", ")}",
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val detailText = request.reason.ifBlank { request.aiSummary }
            if (detailText.isNotBlank()) {
                Text(text = detailText, color = Color(0xFFE2E8F0), fontSize = 11.5.sp)
            }

            if (!request.ceoDecisionNote.isNullOrBlank()) {
                Text(
                    text = "CEO Note: ${request.ceoDecisionNote}",
                    color = AdminGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (isCeo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onOpenAction(CeoFaceActionType.APPROVE) },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBg),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("admin_face_approve_${request.requestId}")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Approve", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedButton(
                        onClick = { onOpenAction(CeoFaceActionType.REJECT_BLOCK) },
                        enabled = !busy,
                        border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("admin_face_reject_${request.requestId}")
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = AdminGold, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reject", color = AdminGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onOpenAction(CeoFaceActionType.SUSPEND) },
                        enabled = !busy,
                        border = BorderStroke(1.dp, AdminCrimson.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("admin_face_suspend_${request.requestId}")
                    ) {
                        Icon(Icons.Default.GppBad, contentDescription = null, tint = AdminCrimson, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Suspend", color = AdminCrimson, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FaceAttemptsLogSubTab(logs: List<FaceVerificationLog>) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (logs.isEmpty()) {
            item {
                Surface(
                    color = AdminCardBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No face verification attempts logged yet.",
                        color = AdminMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(logs, key = { it.id.ifBlank { "${it.targetUid}_${it.action}_${it.details.hashCode()}" } }) { log ->
                val badgeColor = when (log.outcomeCode) {
                    "ok" -> AdminEmerald
                    "duplicate", "spoof", "device_limit" -> AdminCrimson
                    "possible_match", "degraded_pending", "too_dark", "low_quality", "glare" -> AdminGold
                    else -> AdminPurple
                }
                Surface(
                    color = AdminCardBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${log.targetName.ifBlank { "User" }} (ID: ${log.targetLalaId})",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = badgeColor.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = log.outcomeCode.ifBlank { log.action }.uppercase(),
                                    color = badgeColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${log.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now"} • ${log.action} • Match ${(log.matchScore * 100).roundToInt()}% • Live ${(log.livenessScore * 100).roundToInt()}% • Q ${(log.qualityScore * 100).roundToInt()}%",
                            color = AdminMuted,
                            fontSize = 11.sp
                        )
                        if (log.deviceKey.isNotBlank()) {
                            Text(
                                text = "Device: ${log.deviceKey.take(12)}",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.5.sp
                            )
                        }
                        if (log.details.isNotBlank()) {
                            Text(text = log.details, color = Color(0xFFE2E8F0), fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacePolicySettingsSubTab(
    appSettings: AppSettings,
    saving: Boolean,
    onSave: (AppSettings) -> Unit
) {
    var faceEnabled by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceEnabled) }
    var requireAllAccounts by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceRequireForAllAccounts) }
    var requireForLive by remember(appSettings.configVersion) { mutableStateOf(appSettings.requireFaceVerificationForLive) }
    var requireForHost by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceRequireForHostApply) }
    var requireForAgent by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceRequireForAgentApply) }
    var autoApprove by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceAutoApprove) }
    var reuseVerified by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceReuseVerified) }
    var duplicateCanApply by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceDuplicateCanApply) }
    var uplineCanToggle by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceUplineCanToggle) }
    var parentApproveNoAdmin by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceParentApproveWithoutAdmin) }
    var approveNowAllowed by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceApproveNowAllowed) }

    var matchThresholdText by remember(appSettings.configVersion) { mutableStateOf(String.format(Locale.US, "%.2f", appSettings.faceMatchThreshold)) }
    var reviewThresholdText by remember(appSettings.configVersion) { mutableStateOf(String.format(Locale.US, "%.2f", appSettings.faceReviewThreshold)) }
    var minQualityText by remember(appSettings.configVersion) { mutableStateOf(String.format(Locale.US, "%.2f", appSettings.faceMinQuality)) }
    var maxRolesText by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceMaxRolesPerFace.toString()) }
    var maxAccountsDeviceText by remember(appSettings.configVersion) { mutableStateOf(appSettings.faceMaxAccountsPerDevice.toString()) }
    var visibilityRoles by remember(appSettings.configVersion) {
        mutableStateOf((appSettings.faceVisibilityRoles.map { it.lowercase() } + "ceo").toSet())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = AdminCardBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Global & Account Enforcement", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    FaceToggleRow("Face Verification Master Switch", "Enable live camera anti-spoof verification app-wide", faceEnabled) { faceEnabled = it }
                    FaceToggleRow("Require for Every Account", "Prompt & enforce verification across all user accounts", requireAllAccounts) { requireAllAccounts = it }
                    FaceToggleRow("Auto-Approve Clean Faces", "Instantly verify & award Blue Tick on clean scans", autoApprove) { autoApprove = it }
                    FaceToggleRow("Reuse Verified Status", "Skip re-scan when applying for roles if already verified", reuseVerified) { reuseVerified = it }
                    FaceToggleRow("Duplicate Can Apply (Flagged)", "Route duplicate faces to Admin Review instead of instant block", duplicateCanApply) { duplicateCanApply = it }
                }
            }
        }

        item {
            Surface(
                color = AdminCardBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Per-Role Controls", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    FaceToggleRow("Required to Go Live", "Hosts must be face-verified before starting a broadcast", requireForLive) { requireForLive = it }
                    FaceToggleRow("Required for Host Application", "Require face verification when accepting Host invites", requireForHost) { requireForHost = it }
                    FaceToggleRow("Required for Agent / Agency", "Require face verification to register an Agency", requireForAgent) { requireForAgent = it }
                    FaceToggleRow("Upline Can Toggle Face Gate", "Allow approved agency uplines to toggle per-role checks", uplineCanToggle) { uplineCanToggle = it }
                    FaceToggleRow("Parent Approve Without Admin", "Allow parent agency approval on clean face status", parentApproveNoAdmin) { parentApproveNoAdmin = it }
                    FaceToggleRow("Approve Now Allowed", "Allow immediate approval shortcut in admin queues", approveNowAllowed) { approveNowAllowed = it }
                }
            }
        }

        item {
            Surface(
                color = AdminCardBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Thresholds & Caps", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PolicyNumberField("Match (0.45-0.99)", matchThresholdText, { matchThresholdText = it }, Modifier.weight(1f))
                        PolicyNumberField("Review (0.35-0.95)", reviewThresholdText, { reviewThresholdText = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PolicyNumberField("Min Quality (0.2-0.85)", minQualityText, { minQualityText = it }, Modifier.weight(1f))
                        PolicyNumberField("Max Roles / Face", maxRolesText, { maxRolesText = it }, Modifier.weight(1f))
                    }
                    PolicyNumberField("Max Accounts / Device (1-20)", maxAccountsDeviceText, { maxAccountsDeviceText = it }, Modifier.fillMaxWidth())

                    Text("Selfie Image Visibility Roles", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ceo", "super_admin", "moderator", "finance_admin").forEach { roleKey ->
                            val isSelected = roleKey in visibilityRoles
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (roleKey != "ceo") {
                                        visibilityRoles = if (isSelected) visibilityRoles - roleKey else visibilityRoles + roleKey
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (roleKey == "ceo") "CEO (Always)" else roleKey.replace("_", " ").uppercase(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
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

                    Button(
                        onClick = {
                            val matchVal = (matchThresholdText.toDoubleOrNull() ?: appSettings.faceMatchThreshold).coerceIn(0.45, 0.99)
                            val reviewVal = (reviewThresholdText.toDoubleOrNull() ?: appSettings.faceReviewThreshold).coerceIn(0.35, matchVal - 0.02)
                            val qualityVal = (minQualityText.toDoubleOrNull() ?: appSettings.faceMinQuality).coerceIn(0.20, 0.85)
                            val maxRolesVal = (maxRolesText.toIntOrNull() ?: appSettings.faceMaxRolesPerFace).coerceIn(1, 20)
                            val maxDevVal = (maxAccountsDeviceText.toIntOrNull() ?: appSettings.faceMaxAccountsPerDevice).coerceIn(1, 20)
                            onSave(
                                appSettings.copy(
                                    faceEnabled = faceEnabled,
                                    faceRequireForAllAccounts = requireAllAccounts,
                                    requireFaceVerificationForLive = requireForLive,
                                    faceRequireForHostApply = requireForHost,
                                    faceRequireForAgentApply = requireForAgent,
                                    faceAutoApprove = autoApprove,
                                    faceReuseVerified = reuseVerified,
                                    faceDuplicateCanApply = duplicateCanApply,
                                    faceUplineCanToggle = uplineCanToggle,
                                    faceParentApproveWithoutAdmin = parentApproveNoAdmin,
                                    faceApproveNowAllowed = approveNowAllowed,
                                    faceMatchThreshold = matchVal,
                                    faceReviewThreshold = reviewVal,
                                    faceMinQuality = qualityVal,
                                    faceMaxRolesPerFace = maxRolesVal,
                                    faceMaxAccountsPerDevice = maxDevVal,
                                    faceVisibilityRoles = (visibilityRoles + "ceo").toList()
                                )
                            )
                        },
                        enabled = !saving,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_save_face_settings_btn")
                    ) {
                        if (saving) {
                            CircularProgressIndicator(color = AdminBg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Save Dynamic Face Policy", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FaceStatMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AdminCardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(text = label, color = AdminMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FaceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = AdminMuted, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AdminBg,
                checkedTrackColor = AdminGold
            )
        )
    }
}

@Composable
private fun PolicyNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = AdminMuted, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = AdminGold,
            unfocusedBorderColor = AdminBorder
        ),
        modifier = modifier
    )
}

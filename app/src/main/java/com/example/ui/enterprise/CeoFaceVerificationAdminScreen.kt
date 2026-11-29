package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationLog
import com.example.data.faceverification.FaceVerificationRequest
import com.example.data.faceverification.FaceVerificationStatus
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.FaceVerificationPalette
import com.example.ui.components.FaceVerificationStatusChip
import com.example.ui.components.VirtualAssetImage
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

private enum class CeoFaceTab(val label: String) {
    PENDING("Pending & Appeals"),
    DUPLICATES("Duplicate Alerts"),
    DECIDED("Approved / Rejected"),
    LOGS("Activity Logs")
}

private enum class CeoFaceDecisionAction {
    APPROVE,
    REJECT_BLOCK,
    SUSPEND_ACCOUNT
}

/**
 * CEO Super Admin — Face Verification Management Dashboard (Black + Gold Luxury Theme).
 * Strictly accessible ONLY to the verified CEO Super Admin (`abudulrouf31@gmail.com`).
 * Allows the CEO to:
 * - Review all pending verification requests, face replacement requests, and duplicate face alerts.
 * - Inspect submitted real profile photographs alongside live camera captures & AI liveness/match scores.
 * - APPROVE (activate Face Verified + Blue Tick) or REJECT & PERMANENTLY BLOCK registrations.
 * - SUSPEND suspicious accounts involved in duplicate face registrations.
 * - Audit complete verification history and immutable admin activity logs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoFaceVerificationAdminScreen(
    isCeo: Boolean,
    requests: List<FaceVerificationRequest>,
    logs: List<FaceVerificationLog>,
    busy: Boolean,
    bannerMessage: String?,
    onDismissBanner: () -> Unit,
    onApprove: (FaceVerificationRequest, String) -> Unit,
    onRejectAndBlock: (FaceVerificationRequest, String) -> Unit,
    onSuspendAccount: (FaceVerificationRequest, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(CeoFaceTab.PENDING) }
    var searchQuery by remember { mutableStateOf("") }
    var activeDecisionTarget by remember { mutableStateOf<Pair<FaceVerificationRequest, CeoFaceDecisionAction>?>(null) }
    var decisionNote by remember { mutableStateOf("") }

    val pendingCount = remember(requests) {
        requests.count {
            val st = FaceVerificationStatus.fromCode(it.status)
            st == FaceVerificationStatus.CEO_APPROVAL_REQUIRED || st == FaceVerificationStatus.PENDING_VERIFICATION
        }
    }
    val duplicateCount = remember(requests) {
        requests.count {
            FaceVerificationStatus.fromCode(it.status) == FaceVerificationStatus.DUPLICATE_DETECTED ||
                !it.duplicateMatchedUid.isNullOrBlank()
        }
    }
    val verifiedCount = remember(requests) {
        requests.count { FaceVerificationStatus.fromCode(it.status) == FaceVerificationStatus.VERIFIED }
    }
    val rejectedCount = remember(requests) {
        requests.count { FaceVerificationStatus.fromCode(it.status) == FaceVerificationStatus.REJECTED }
    }

    val filteredRequests = remember(requests, selectedTab, searchQuery) {
        val q = searchQuery.trim().lowercase()
        requests.filter { req ->
            val st = FaceVerificationStatus.fromCode(req.status)
            val tabMatches = when (selectedTab) {
                CeoFaceTab.PENDING -> st == FaceVerificationStatus.CEO_APPROVAL_REQUIRED ||
                    st == FaceVerificationStatus.PENDING_VERIFICATION ||
                    st == FaceVerificationStatus.PROCESSING
                CeoFaceTab.DUPLICATES -> st == FaceVerificationStatus.DUPLICATE_DETECTED ||
                    !req.duplicateMatchedUid.isNullOrBlank()
                CeoFaceTab.DECIDED -> st == FaceVerificationStatus.VERIFIED ||
                    st == FaceVerificationStatus.REJECTED
                CeoFaceTab.LOGS -> false
            }
            val queryMatches = q.isBlank() ||
                req.userLalaId.lowercase().contains(q) ||
                req.userName.lowercase().contains(q) ||
                req.userId.lowercase().contains(q) ||
                req.userEmail.lowercase().contains(q) ||
                (req.duplicateMatchedLalaId?.lowercase()?.contains(q) == true)
            tabMatches && queryMatches
        }
    }

    val filteredLogs = remember(logs, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) logs else logs.filter { log ->
            log.targetLalaId.lowercase().contains(q) ||
                log.targetName.lowercase().contains(q) ||
                log.action.lowercase().contains(q) ||
                log.details.lowercase().contains(q)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(CeoLuxuryColors.ObsidianBg, CeoLuxuryColors.ObsidianSurface, CeoLuxuryColors.ObsidianBg)
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = CeoLuxuryColors.InkPrimary,
                        navigationIconContentColor = CeoLuxuryColors.LuxuryGold
                    ),
                    modifier = Modifier.statusBarsPadding(),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ceo_face_admin_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "Face Verification Control",
                                color = CeoLuxuryColors.LuxuryGold,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "CEO IDENTITY PROTECTION & BLUE TICK AUTHORITY",
                                color = CeoLuxuryColors.InkSecondary,
                                fontSize = 10.sp,
                                letterSpacing = 0.7.sp
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (!isCeo) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CeoGoldCard(highlightBorder = true) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = FaceVerificationPalette.DangerRed, modifier = Modifier.size(44.dp))
                            Text("CEO Authorization Required", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text(
                                text = "Only the authorized CEO Super Admin can review face verification submissions, approve replacements, or manage Blue Tick identity controls.",
                                color = CeoLuxuryColors.InkSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp)
                            .testTag("ceo_face_verification_admin_screen"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!bannerMessage.isNullOrBlank()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CeoLuxuryColors.LuxuryGold.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, CeoLuxuryColors.LuxuryGold.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = bannerMessage,
                                            color = CeoLuxuryColors.ChampagneGold,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = onDismissBanner) {
                                            Text("OK", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // KPI Summary Row
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CeoFaceKpiPill("Pending", "$pendingCount", CeoLuxuryColors.LuxuryGold, Modifier.weight(1f))
                                CeoFaceKpiPill("Duplicates", "$duplicateCount", FaceVerificationPalette.DangerRed, Modifier.weight(1f))
                                CeoFaceKpiPill("Verified", "$verifiedCount", FaceVerificationPalette.VerifiedBlue, Modifier.weight(1f))
                                CeoFaceKpiPill("Blocked", "$rejectedCount", Color(0xFF94A3B8), Modifier.weight(1f))
                            }
                        }

                        // Search Bar
                        item {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold) },
                                placeholder = { Text("Search User ID, Name, Email, or Duplicate ID...", color = CeoLuxuryColors.InkSecondary, fontSize = 12.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = CeoLuxuryColors.InkPrimary,
                                    unfocusedTextColor = CeoLuxuryColors.InkPrimary,
                                    focusedBorderColor = CeoLuxuryColors.LuxuryGold,
                                    unfocusedBorderColor = CeoLuxuryColors.GoldBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ceo_face_search_input")
                            )
                        }

                        // Filter Tabs
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CeoFaceTab.entries.forEach { tab ->
                                    val countBadge = when (tab) {
                                        CeoFaceTab.PENDING -> pendingCount
                                        CeoFaceTab.DUPLICATES -> duplicateCount
                                        CeoFaceTab.DECIDED -> verifiedCount + rejectedCount
                                        CeoFaceTab.LOGS -> logs.size
                                    }
                                    FilterChip(
                                        selected = selectedTab == tab,
                                        onClick = { selectedTab = tab },
                                        label = {
                                            Text(
                                                text = "${tab.label.substringBefore(" ")} ($countBadge)",
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CeoLuxuryColors.LuxuryGold.copy(alpha = 0.22f),
                                            selectedLabelColor = CeoLuxuryColors.LuxuryGold,
                                            containerColor = CeoLuxuryColors.ObsidianElevated,
                                            labelColor = CeoLuxuryColors.InkSecondary
                                        ),
                                        modifier = Modifier.testTag("ceo_face_tab_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        if (selectedTab == CeoFaceTab.LOGS) {
                            if (filteredLogs.isEmpty()) {
                                item {
                                    EmptyCeoFaceStateCard(
                                        icon = Icons.Default.History,
                                        title = "No Verification Activity Logs Yet",
                                        subtitle = "All live scans, duplicate rejections, CEO approvals, rejections, and suspensions are logged here immutably."
                                    )
                                }
                            } else {
                                items(filteredLogs, key = { it.id.ifBlank { it.logId } }) { log ->
                                    CeoFaceLogItemCard(log = log)
                                }
                            }
                        } else {
                            if (filteredRequests.isEmpty()) {
                                item {
                                    EmptyCeoFaceStateCard(
                                        icon = Icons.Default.FaceRetouchingNatural,
                                        title = "Queue Clear",
                                        subtitle = "No face verification records match this filter."
                                    )
                                }
                            } else {
                                items(filteredRequests, key = { it.id.ifBlank { it.requestId } }) { req ->
                                    CeoFaceRequestCard(
                                        request = req,
                                        busy = busy,
                                        onClickApprove = {
                                            decisionNote = ""
                                            activeDecisionTarget = req to CeoFaceDecisionAction.APPROVE
                                        },
                                        onClickReject = {
                                            decisionNote = ""
                                            activeDecisionTarget = req to CeoFaceDecisionAction.REJECT_BLOCK
                                        },
                                        onClickSuspend = {
                                            decisionNote = ""
                                            activeDecisionTarget = req to CeoFaceDecisionAction.SUSPEND_ACCOUNT
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation Dialog for CEO APPROVE / REJECT & BLOCK / SUSPEND ACCOUNT
    val pendingDecision = activeDecisionTarget
    if (pendingDecision != null) {
        val (targetReq, action) = pendingDecision
        val (title, confirmLabel, accentColor, defaultNote) = when (action) {
            CeoFaceDecisionAction.APPROVE -> Quad(
                "Approve Face Verification?",
                "APPROVE & ACTIVATE BLUE TICK",
                FaceVerificationPalette.EmeraldOk,
                "Identity verified and approved by CEO"
            )
            CeoFaceDecisionAction.REJECT_BLOCK -> Quad(
                "Reject & Permanently Block?",
                "REJECT & BLOCK",
                FaceVerificationPalette.DangerRed,
                "Face registration rejected and permanently blocked"
            )
            CeoFaceDecisionAction.SUSPEND_ACCOUNT -> Quad(
                "Suspend Suspicious Account?",
                "SUSPEND ACCOUNT",
                FaceVerificationPalette.DangerRed,
                "Account suspended for duplicate face registration attempt"
            )
        }

        AlertDialog(
            onDismissRequest = { activeDecisionTarget = null },
            containerColor = CeoLuxuryColors.ObsidianElevated,
            titleContentColor = CeoLuxuryColors.LuxuryGold,
            textContentColor = CeoLuxuryColors.InkPrimary,
            title = { Text(title, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "User: ${targetReq.userName} (ID: ${targetReq.userLalaId})\nRequest: ${FaceRequestType.fromCode(targetReq.requestType).displayLabel}",
                        color = CeoLuxuryColors.InkSecondary,
                        fontSize = 12.5.sp
                    )
                    OutlinedTextField(
                        value = decisionNote,
                        onValueChange = { decisionNote = it },
                        label = { Text("CEO Audit Note", color = CeoLuxuryColors.InkSecondary, fontSize = 12.sp) },
                        placeholder = { Text(defaultNote, color = Color(0xFF64748B), fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = CeoLuxuryColors.InkPrimary,
                            unfocusedTextColor = CeoLuxuryColors.InkPrimary,
                            focusedBorderColor = CeoLuxuryColors.LuxuryGold,
                            unfocusedBorderColor = CeoLuxuryColors.GoldBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ceo_face_decision_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalNote = decisionNote.trim().ifBlank { defaultNote }
                        when (action) {
                            CeoFaceDecisionAction.APPROVE -> onApprove(targetReq, finalNote)
                            CeoFaceDecisionAction.REJECT_BLOCK -> onRejectAndBlock(targetReq, finalNote)
                            CeoFaceDecisionAction.SUSPEND_ACCOUNT -> onSuspendAccount(targetReq, finalNote)
                        }
                        activeDecisionTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                    modifier = Modifier.testTag("ceo_face_confirm_action_btn")
                ) {
                    Text(confirmLabel, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDecisionTarget = null }) {
                    Text("Cancel", color = CeoLuxuryColors.InkSecondary)
                }
            }
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun CeoFaceKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CeoLuxuryColors.ObsidianElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(text = label, color = CeoLuxuryColors.InkSecondary, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun CeoFaceRequestCard(
    request: FaceVerificationRequest,
    busy: Boolean,
    onClickApprove: () -> Unit,
    onClickReject: () -> Unit,
    onClickSuspend: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }
    val submittedAt = request.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Now"
    val status = FaceVerificationStatus.fromCode(request.status)
    val isDuplicate = !request.duplicateMatchedUid.isNullOrBlank() || status == FaceVerificationStatus.DUPLICATE_DETECTED

    CeoGoldCard(highlightBorder = isDuplicate || status == FaceVerificationStatus.CEO_APPROVAL_REQUIRED) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header: User Info + Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = request.userName.ifBlank { "Unknown User" },
                            color = CeoLuxuryColors.InkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        BlueTickBadge(
                            blueTickVerified = status == FaceVerificationStatus.VERIFIED,
                            faceVerificationStatus = request.status,
                            size = 15.dp
                        )
                    }
                    Text(
                        text = "ID: ${request.userLalaId} • ${request.userRole.uppercase()} • $submittedAt",
                        color = CeoLuxuryColors.InkSecondary,
                        fontSize = 11.sp
                    )
                    if (request.userEmail.isNotBlank()) {
                        Text(
                            text = request.userEmail,
                            color = Color(0xFF94A3B8),
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FaceVerificationStatusChip(
                    statusCode = request.status,
                    blueTickVerified = status == FaceVerificationStatus.VERIFIED,
                    darkSurface = true
                )
            }

            // Request Type + AI Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryBadge(
                    label = FaceRequestType.fromCode(request.requestType).displayLabel,
                    accent = CeoLuxuryColors.LuxuryGold
                )
                TelemetryBadge(
                    label = "Match ${(request.matchScore * 100).roundToInt()}%",
                    accent = FaceVerificationPalette.VerifiedBlue
                )
                TelemetryBadge(
                    label = "Live ${(request.livenessScore * 100).roundToInt()}%",
                    accent = if (request.antiSpoofPassed) FaceVerificationPalette.EmeraldOk else FaceVerificationPalette.DangerRed
                )
            }

            // Side-by-side Submitted Profile Photo & Live Camera Scan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PhotoEvidenceBox(
                    title = "Uploaded Profile Photo",
                    imageUrl = request.profilePhotoUrl,
                    modifier = Modifier.weight(1f)
                )
                PhotoEvidenceBox(
                    title = "Live Camera Scan",
                    imageUrl = request.liveScanUrl,
                    modifier = Modifier.weight(1f)
                )
            }

            // Duplicate Face Alert Box (when detected)
            if (isDuplicate) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FaceVerificationPalette.DangerRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, FaceVerificationPalette.DangerRed.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = FaceVerificationPalette.DangerRed)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "DUPLICATE FACE ALERT (${(request.duplicateSimilarityScore * 100).roundToInt()}% similarity)",
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Matched Existing Account: ${request.duplicateMatchedName.orEmpty()} (ID: ${request.duplicateMatchedLalaId.orEmpty()})",
                                color = Color(0xFFFECACA),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            if (request.reason.isNotBlank()) {
                Text(
                    text = "Submission Note: ${request.reason}",
                    color = CeoLuxuryColors.InkPrimary,
                    fontSize = 12.sp
                )
            }
            if (request.aiSummary.isNotBlank()) {
                Text(
                    text = "AI Audit: ${request.aiSummary}",
                    color = CeoLuxuryColors.InkSecondary,
                    fontSize = 11.sp
                )
            }
            if (!request.ceoDecisionNote.isNullOrBlank()) {
                Text(
                    text = "CEO Decision: ${request.ceoDecisionNote}",
                    color = CeoLuxuryColors.LuxuryGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // CEO Action Controls: APPROVE | REJECT & BLOCK | SUSPEND ACCOUNT
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onClickApprove,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FaceVerificationPalette.EmeraldOk,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("ceo_face_approve_${request.id}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("APPROVE", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = onClickReject,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FaceVerificationPalette.DangerRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("ceo_face_reject_${request.id}")
                ) {
                    Icon(Icons.Default.GppBad, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("REJECT", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (isDuplicate || status != FaceVerificationStatus.VERIFIED) {
                OutlinedButton(
                    onClick = onClickSuspend,
                    enabled = !busy,
                    border = BorderStroke(1.dp, FaceVerificationPalette.DangerRed.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("ceo_face_suspend_${request.id}")
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, tint = FaceVerificationPalette.DangerRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Suspend Suspicious Account",
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoEvidenceBox(
    title: String,
    imageUrl: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = title, color = CeoLuxuryColors.InkSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A0D16))
                .border(1.dp, CeoLuxuryColors.GoldBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (imageUrl.isNotBlank()) {
                VirtualAssetImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Default.FaceRetouchingNatural, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun TelemetryBadge(label: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CeoFaceLogItemCard(log: FaceVerificationLog) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US) }
    val whenLabel = log.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Now"
    CeoGoldCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${log.targetName} (ID: ${log.targetLalaId})",
                    color = CeoLuxuryColors.InkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = log.action.uppercase(),
                    color = CeoLuxuryColors.LuxuryGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Text(
                text = log.details,
                color = CeoLuxuryColors.InkSecondary,
                fontSize = 12.sp
            )
            Text(
                text = "$whenLabel • Actor: ${log.actorRole.uppercase()} • Status: ${FaceVerificationStatus.fromCode(log.statusAfter).displayLabel}",
                color = Color(0xFF94A3B8),
                fontSize = 10.5.sp
            )
        }
    }
}

@Composable
private fun EmptyCeoFaceStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    CeoGoldCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold, modifier = Modifier.size(34.dp))
            Text(title, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = CeoLuxuryColors.InkSecondary, fontSize = 12.sp)
        }
    }
}

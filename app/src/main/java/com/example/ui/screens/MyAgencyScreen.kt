package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.AgentProfile
import com.example.data.AppSettings
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.HostInviteRecord
import com.example.data.agent.HostRemovalRequest
import com.example.data.policy.HostViolationRecord
import com.example.ui.agent.AgencyBadgeChip
import com.example.ui.agent.SubAgentOtpRegistrationDialog
import com.example.viewmodel.AgencyCenterViewModel
import com.example.viewmodel.SocialEconomyViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * High-definition, clean & smooth "My Agency" screen matching all user reference screenshots:
 * - State 1 (Not Joined): Choose Method 1 (Join Agent with live Agent ID lookup + Reminder confirm modal)
 *   or Method 2 (Apply to Create Own Agency / Contact Admin) + frosted Note card.
 * - State 2 (Joined Host): Celebratory open violet envelope with Congratulations letter, agency details,
 *   golden checkmark seal, and "I want to quit the agency >>" workflow routed to Agency Owner.
 * - State 3 (Approved Agency Owner): Copyable Agent ID, agency summary, incoming Host Quit Requests
 *   with direct Approve & Release / Reject controls, and quick link to full Agent Center.
 */
@Composable
fun MyAgencyScreen(
    myProfile: UserProfile,
    myOwnAgency: AgentProfile?,
    approvedAgents: List<AgentProfile>,
    appSettings: AppSettings,
    socialVm: SocialEconomyViewModel,
    hostRemovalRequests: List<HostRemovalRequest>,
    onSubmitQuitAgency: (UserProfile, String) -> Unit,
    onOwnerReviewHostQuit: (HostRemovalRequest, Boolean, String) -> Unit,
    onApplyForOwnAgency: (String, String) -> Unit,
    onOpenCustomerService: () -> Unit,
    onOpenFullAgentCenter: () -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    incomingHostInvites: List<HostInviteRecord> = emptyList(),
    approvedBadgesByUid: Map<String, AgencyBadgeRecord> = emptyMap(),
    myHostViolations: List<HostViolationRecord> = emptyList(),
    onRespondHostInvite: (HostInviteRecord, Boolean) -> Unit = { _, _ -> },
    agencyCenterVm: AgencyCenterViewModel? = null,
    initialSponsorLinkOrCode: String? = null
) {
    BackHandler(onBack = onBack)

    val clipboard = LocalClipboardManager.current
    val verifiedAgency by socialVm.verifiedAgencyPreview.collectAsState()
    val publicProfiles by socialVm.publicProfiles.collectAsState()
    val joinRequests by socialVm.agencyJoinRequests.collectAsState()

    val isOwnApprovedAgency = myOwnAgency?.status.equals("approved", ignoreCase = true)
    val isPendingOwnAgency = myOwnAgency?.status.equals("pending", ignoreCase = true)
    val isJoinedHost = !myProfile.hostAgencyUid.isNullOrBlank() && !isOwnApprovedAgency

    var agentIdInput by remember { mutableStateOf("") }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showQuitDialog by remember { mutableStateOf(false) }
    var showCreateAgencyDialog by remember { mutableStateOf(false) }
    var showSubAgentLinkDialog by remember { mutableStateOf(false) }
    var quitReasonInput by remember { mutableStateOf("") }
    var newAgencyNameInput by remember { mutableStateOf("") }
    var newAgencyCountryInput by remember { mutableStateOf(myProfile.countryName?.ifBlank { "Pakistan" } ?: "Pakistan") }

    LaunchedEffect(initialSponsorLinkOrCode, isOwnApprovedAgency) {
        if (!initialSponsorLinkOrCode.isNullOrBlank() && !isOwnApprovedAgency && agencyCenterVm != null) {
            agencyCenterVm.resetSubAgentFlow()
            showSubAgentLinkDialog = true
        }
    }

    // Instant local match across approvedAgents as the user types an Agent ID / numeric ID / invite code
    val localMatchedAgency = remember(agentIdInput, approvedAgents) {
        val raw = agentIdInput.trim()
        val cleaned = raw.uppercase()
        val digits = cleaned.filter { it.isDigit() }
        if (cleaned.length < 3) null
        else approvedAgents.firstOrNull { ag ->
            if (!ag.enabled || !ag.status.equals("approved", ignoreCase = true)) return@firstOrNull false
            val ownerDigits = ag.ownerLalaId?.filter { it.isDigit() }.orEmpty()
            val codeDigits = ag.agencyIdCode?.filter { it.isDigit() }.orEmpty()
            val inviteDigits = ag.inviteCode.filter { it.isDigit() }
            ag.inviteCode.equals(cleaned, ignoreCase = true) ||
                ag.agencyIdCode.equals(cleaned, ignoreCase = true) ||
                ag.ownerLalaId.equals(cleaned, ignoreCase = true) ||
                ag.agentUid == raw ||
                (digits.length >= 4 && (ownerDigits == digits || codeDigits == digits || inviteDigits == digits))
        }
    }

    // Automatic Firestore fallback lookup if not yet found in the local approvedAgents list
    LaunchedEffect(agentIdInput, localMatchedAgency) {
        val cleaned = agentIdInput.trim()
        if (cleaned.length < 3) {
            socialVm.clearVerifiedAgencyPreview()
        } else if (localMatchedAgency == null && cleaned.length >= 4) {
            delay(450L)
            socialVm.verifyAgencyCode(cleaned)
        }
    }

    val matchedAgency = localMatchedAgency ?: verifiedAgency?.takeIf { agentIdInput.trim().length >= 3 }

    // Resolve agency avatar & metadata from publicProfiles + approvedAgents
    val publicByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    val myLatestQuitRequest = remember(hostRemovalRequests, myProfile.userId, myProfile.hostAgencyUid) {
        hostRemovalRequests.firstOrNull {
            it.hostUid == myProfile.userId &&
                (myProfile.hostAgencyUid.isNullOrBlank() || it.agencyUid == myProfile.hostAgencyUid)
        }
    }
    val hasPendingQuitRequest = myLatestQuitRequest?.status in listOf("pending_agent", "pending_ceo")

    val incomingHostQuitsForOwner = remember(hostRemovalRequests, myProfile.userId) {
        hostRemovalRequests.filter {
            (it.agentUid == myProfile.userId || it.agencyUid == myProfile.userId) &&
                it.status == "pending_agent"
        }
    }

    val joinedAgencyProfile = remember(myProfile.hostAgencyUid, approvedAgents) {
        myProfile.hostAgencyUid?.let { uid -> approvedAgents.firstOrNull { it.agentUid == uid } }
    }

    val joinedDateFormatted = remember(joinRequests, myProfile.hostAgencyUid, myProfile.updatedAt) {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val matchingReq = joinRequests.firstOrNull {
            it.userUid == myProfile.userId &&
                it.targetAgentUid == myProfile.hostAgencyUid &&
                it.status == "approved"
        }
        val date = matchingReq?.createdAt?.toDate()
            ?: myProfile.updatedAt?.toDate()
            ?: Date()
        formatter.format(date)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (isJoinedHost) {
                    Brush.verticalGradient(listOf(Color(0xFFDCD8FF), Color(0xFFECEBFF), Color(0xFFF6F6FF)))
                } else {
                    Brush.verticalGradient(listOf(AgencySoftBg, Color(0xFFE7E6FF), Color(0xFFF4F3FF)))
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pure crisp white top bar matching screenshots
            Surface(
                color = Color.White,
                shadowElevation = 0.8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(54.dp)
                        .padding(horizontal = 6.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("my_agency_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = AgencyInkDark
                        )
                    }
                    Text(
                        text = "My Agency",
                        color = AgencyInkDark,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // Main scrollable body
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when {
                    // =============================================================
                    // STATE 3: APPROVED AGENCY OWNER VIEW
                    // =============================================================
                    isOwnApprovedAgency && myOwnAgency != null -> {
                        item(key = "owner_summary") {
                            val ownerAvatar = publicByUid[myOwnAgency.agentUid]?.avatarUri ?: myProfile.avatarUri
                            val displayAgentId = resolveAgencyDisplayId(myOwnAgency, publicByUid[myOwnAgency.agentUid])
                            val flag = countryFlagForName(myOwnAgency.country)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE5E2FF)),
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AgencyCircularAvatar(
                                            avatarUri = ownerAvatar,
                                            agencyName = myOwnAgency.agencyName,
                                            size = 54.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(
                                                    text = "${myOwnAgency.agencyName} $flag",
                                                    color = AgencyInkDark,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = "Verified Agency",
                                                    tint = AgencyCardFrameBlue,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "Agency Owner • Level ${myOwnAgency.agentLevel} • ${myOwnAgency.commissionRate}% Commission",
                                                color = AgencyInkSecondary,
                                                fontSize = 12.sp
                                            )
                                            approvedBadgesByUid[myOwnAgency.agentUid]?.takeIf { it.status == "approved" }?.let { b ->
                                                Spacer(Modifier.height(4.dp))
                                                AgencyBadgeChip(text = b.badgeText)
                                            }
                                        }
                                    }

                                    // Copyable Agent ID strip so hosts can enter it in Method 1
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF5F4FF),
                                        border = BorderStroke(1.dp, Color(0xFFE1DEFF)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Your Agent ID (Share with Hosts)",
                                                    color = AgencyInkSecondary,
                                                    fontSize = 11.sp
                                                )
                                                Text(
                                                    text = displayAgentId,
                                                    color = AgencyIndigoTitle,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(displayAgentId))
                                                    onNotify("Agent ID $displayAgentId copied!")
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, AgencyCardFrameBlue),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("copy_my_agent_id_btn")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.ContentCopy,
                                                    contentDescription = "Copy Agent ID",
                                                    tint = AgencyCardFrameBlue,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text("Copy ID", color = AgencyCardFrameBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = onOpenFullAgentCenter,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AgencyCardFrameBlue),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("open_full_agent_center_btn")
                                    ) {
                                        Text("Open Agent Center", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                }
                            }
                        }

                        // Incoming Host Quit Requests right inside My Agency for Owner convenience
                        if (incomingHostQuitsForOwner.isNotEmpty()) {
                            item(key = "owner_quit_header") {
                                Text(
                                    text = "Pending Host Quit Requests (${incomingHostQuitsForOwner.size})",
                                    color = AgencyInkDark,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 18.dp)
                                )
                            }
                            items(incomingHostQuitsForOwner, key = { it.id }) { req ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFFFD6E0)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${req.hostName} wants to quit your agency",
                                            color = AgencyInkDark,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Reason: ${req.reason}",
                                            color = AgencyInkSecondary,
                                            fontSize = 12.5.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { onOwnerReviewHostQuit(req, true, "Approved by Agency Owner") },
                                                shape = RoundedCornerShape(999.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(42.dp)
                                                    .testTag("owner_approve_quit_${req.id}")
                                            ) {
                                                Text("Approve & Release", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { onOwnerReviewHostQuit(req, false, "Declined by Agency Owner") },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(42.dp)
                                                    .testTag("owner_reject_quit_${req.id}")
                                            ) {
                                                Text("Reject", color = Color(0xFFEF4444), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "owner_note") {
                            MyAgencyNoteCard(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }

                    // =============================================================
                    // STATE 2: ALREADY JOINED A HOST AGENCY (CONGRATULATIONS VIEW)
                    // =============================================================
                    isJoinedHost -> {
                        val agencyOwnerPublic = myProfile.hostAgencyUid?.let { publicByUid[it] }
                        val resolvedName = joinedAgencyProfile?.agencyName?.takeIf { it.isNotBlank() }
                            ?: myProfile.agencyName?.takeIf { it.isNotBlank() }
                            ?: "Official Agency"
                        val resolvedCountry = joinedAgencyProfile?.country
                            ?: agencyOwnerPublic?.countryName
                            ?: "Pakistan"
                        val resolvedId = joinedAgencyProfile?.let { resolveAgencyDisplayId(it, agencyOwnerPublic) }
                            ?: myProfile.agencyCode?.takeIf { it.isNotBlank() }
                            ?: "VERIFIED"

                        item(key = "joined_envelope") {
                            Spacer(modifier = Modifier.height(10.dp))
                            CongratulationsEnvelopeCard(
                                userDisplayName = myProfile.displayName.ifBlank { "Host" },
                                agencyName = resolvedName,
                                agencyIdDisplay = resolvedId,
                                agencyCountry = resolvedCountry,
                                agencyAvatarUri = agencyOwnerPublic?.avatarUri,
                                joinedDateText = joinedDateFormatted,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .testTag("my_agency_congratulations_card")
                            )
                            val joinedBadge = myProfile.hostAgencyUid?.let { approvedBadgesByUid[it] }
                                ?.takeIf { it.status == "approved" }
                            if (joinedBadge != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    AgencyBadgeChip(text = joinedBadge.badgeText)
                                }
                            }
                        }

                        if (myHostViolations.isNotEmpty()) {
                            item(key = "host_violation_notice") {
                                val latest = myHostViolations.first()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFFFF0F0),
                                    border = BorderStroke(1.dp, Color(0xFFF5A3A3)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp)
                                        .testTag("my_host_violation_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (latest.permanentBan) "Permanent Host Violation Notice"
                                            else if (latest.banDurationHours > 0) "Temporary Restriction (${latest.banDurationHours}h)"
                                            else "Host Violation Notice (${latest.severity.uppercase()})",
                                            color = Color(0xFFB42318),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Reason: ${latest.reason.ifBlank { latest.penaltySummary.ifBlank { latest.violationType } }}",
                                            color = AgencyInkDark,
                                            fontSize = 12.sp
                                        )
                                        if (latest.issuedByName.isNotBlank()) {
                                            Text("Reviewed by: ${latest.issuedByName}", color = AgencyInkSecondary, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Live Quit Request Status Card (if pending or previously declined)
                        if (myLatestQuitRequest != null && myLatestQuitRequest.status != "approved") {
                            item(key = "quit_status_banner") {
                                val isPending = myLatestQuitRequest.status in listOf("pending_agent", "pending_ceo")
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isPending) Color(0xFFFFF8E5) else Color(0xFFFFF0F3),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPending) Color(0xFFF5C969) else Color(0xFFF7A8BA)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (isPending) {
                                                "Quit Request Pending Agency Owner Review"
                                            } else {
                                                "Previous Quit Request Declined"
                                            },
                                            color = if (isPending) Color(0xFF9A5B00) else Color(0xFFB42346),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isPending) {
                                                "Your request has been sent to $resolvedName. Reason: ${myLatestQuitRequest.reason}"
                                            } else {
                                                "Owner note: ${myLatestQuitRequest.agentDecisionNote ?: "Please contact your agency owner."}"
                                            },
                                            color = AgencyInkSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Exact Screenshot 6 bottom link: "I want to quit the agency >>"
                        item(key = "quit_agency_link") {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(
                                    onClick = {
                                        if (hasPendingQuitRequest) {
                                            onNotify("Your quit request is already awaiting Agency Owner approval.")
                                        } else {
                                            quitReasonInput = ""
                                            showQuitDialog = true
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("quit_agency_link_btn")
                                ) {
                                    Text(
                                        text = if (hasPendingQuitRequest) {
                                            "Quit request sent to Agency Owner"
                                        } else {
                                            "I want to quit the agency >>"
                                        },
                                        color = if (hasPendingQuitRequest) Color(0xFF8A8FA8) else Color(0xFF5D6480),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // =============================================================
                    // STATE 1: NOT YET JOINED (CHOOSE METHOD 1 OR METHOD 2)
                    // =============================================================
                    else -> {
                        item(key = "hero_banner") {
                            MyAgencyHeroBanner()
                        }

                        // Incoming Agency Invitations (Add Host workflow -> Host Accept / Reject)
                        val pendingInvites = incomingHostInvites.filter { it.status.equals("pending", ignoreCase = true) }
                        if (pendingInvites.isNotEmpty()) {
                            item(key = "incoming_invites_header") {
                                Text(
                                    text = "Agency Invitations (${pendingInvites.size})",
                                    color = AgencyInkDark,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 18.dp)
                                )
                            }
                            items(pendingInvites, key = { it.id }) { invite ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.2.dp, Color(0xFFC5B4FF)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .testTag("incoming_host_invite_${invite.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${invite.agencyName} invited you to join as a Host",
                                            color = AgencyInkDark,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.5.sp
                                        )
                                        Text(
                                            text = "Agency Code: ${invite.agencyCode}" +
                                                if (invite.note.isNotBlank()) " • ${invite.note}" else "",
                                            color = AgencyInkSecondary,
                                            fontSize = 12.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { onRespondHostInvite(invite, true) },
                                                shape = RoundedCornerShape(999.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7B3DF5)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                                    .testTag("accept_host_invite_${invite.id}")
                                            ) {
                                                Text("Accept & Join", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                            OutlinedButton(
                                                onClick = { onRespondHostInvite(invite, false) },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                                    .testTag("reject_host_invite_${invite.id}")
                                            ) {
                                                Text("Decline", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // METHOD 1: Join Agent (Scalloped Notebook Card matching Screenshots 1 & 4)
                        item(key = "method_1_card") {
                            ScallopedNotebookCard(
                                methodTitle = "Method 1",
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .testTag("my_agency_method_1_card")
                            ) {
                                Text(
                                    text = "Join Agent",
                                    color = AgencyIndigoTitle,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Agent ID will be provided by agent",
                                    color = Color(0xFF8C90A4),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )

                                // Clean light-gray rounded Agent ID Input
                                OutlinedTextField(
                                    value = agentIdInput,
                                    onValueChange = { agentIdInput = it.take(32) },
                                    placeholder = {
                                        Text(
                                            "Please enter agent's ID",
                                            color = Color(0xFFA0A4B8),
                                            fontSize = 14.sp
                                        )
                                    },
                                    trailingIcon = {
                                        if (agentIdInput.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    agentIdInput = ""
                                                    socialVm.clearVerifiedAgencyPreview()
                                                },
                                                modifier = Modifier.testTag("clear_agent_id_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear ID",
                                                    tint = Color(0xFF9EA2B8),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color(0xFFF5F6FA),
                                        unfocusedContainerColor = Color(0xFFF5F6FA),
                                        focusedBorderColor = AgencyCardFrameBlue,
                                        unfocusedBorderColor = Color(0xFFD5D7E8),
                                        focusedTextColor = AgencyInkDark,
                                        unfocusedTextColor = AgencyInkDark
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (agentIdInput.trim().length >= 3) {
                                                socialVm.verifyAgencyCode(agentIdInput)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("method1_agent_id_input")
                                )

                                // Live Agent Match Preview Card (Screenshot 4: Avatar + Agency Name + Flag)
                                if (matchedAgency != null) {
                                    val ownerPub = publicByUid[matchedAgency.agentUid]
                                    val flag = countryFlagForName(matchedAgency.country)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF7F7FC),
                                        border = BorderStroke(1.dp, Color(0xFFE5E3FA)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("matched_agency_preview_card")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AgencyCircularAvatar(
                                                avatarUri = ownerPub?.avatarUri,
                                                agencyName = matchedAgency.agencyName,
                                                size = 44.dp
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = matchedAgency.agencyName,
                                                    color = AgencyInkDark,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(text = flag, fontSize = 15.sp)
                                                    Text(
                                                        text = "ID: ${resolveAgencyDisplayId(matchedAgency, ownerPub)}",
                                                        color = AgencyInkSecondary,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.Verified,
                                                contentDescription = "Verified Agent",
                                                tint = Color(0xFF6B66FF),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                } else if (agentIdInput.trim().length >= 3) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "No matching agency yet — tap Search to verify",
                                            color = Color(0xFF8C90A4),
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { socialVm.verifyAgencyCode(agentIdInput) },
                                            modifier = Modifier.testTag("method1_search_btn")
                                        ) {
                                            Text("Search", color = AgencyCardFrameBlue, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        }
                                    }
                                }

                                // Full-width Pill Submit Button matching Screenshots 1 & 4
                                val isReadyToSubmit = matchedAgency != null
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isReadyToSubmit) {
                                                Brush.horizontalGradient(listOf(AgencyVioletCtaStart, AgencyVioletCtaEnd))
                                            } else {
                                                Brush.horizontalGradient(listOf(AgencyDisabledCta, AgencyDisabledCta))
                                            }
                                        )
                                        .clickable(enabled = agentIdInput.trim().length >= 3) {
                                            if (matchedAgency != null) {
                                                showReminderDialog = true
                                            } else {
                                                socialVm.verifyAgencyCode(agentIdInput)
                                            }
                                        }
                                        .testTag("method1_submit_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isReadyToSubmit) "Submit" else "Please enter agent's ID",
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // METHOD 2: Create Your Own Agency / Contact Admin (Scalloped Notebook Card)
                        item(key = "method_2_card") {
                            ScallopedNotebookCard(
                                methodTitle = "Method 2",
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .testTag("my_agency_method_2_card")
                            ) {
                                Text(
                                    text = "Create My Agency",
                                    color = AgencyIndigoTitle,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Want to build your own agency? Submit an agency application or contact official Admin directly.",
                                    color = Color(0xFF7F849C),
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center
                                )

                                if (isPendingOwnAgency && myOwnAgency != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFFF8E6),
                                        border = BorderStroke(1.dp, Color(0xFFF3C86A)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "Agency Application Pending Admin Approval",
                                                color = Color(0xFF9A5B00),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Agency: ${myOwnAgency.agencyName} • Code: ${myOwnAgency.inviteCode}. Once Admin approves, your Agent tools will unlock automatically.",
                                                color = AgencyInkSecondary,
                                                fontSize = 12.sp,
                                                lineHeight = 17.sp
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                Brush.horizontalGradient(listOf(Color(0xFF7B66FF), Color(0xFFEA58B5)))
                                            )
                                            .clickable { showCreateAgencyDialog = true }
                                            .testTag("method2_apply_agency_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Storefront,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Apply to Create Agency",
                                                color = Color.White,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    if (agencyCenterVm != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(46.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    Brush.horizontalGradient(listOf(Color(0xFF10B981), Color(0xFF059669)))
                                                )
                                                .clickable {
                                                    agencyCenterVm.resetSubAgentFlow()
                                                    showSubAgentLinkDialog = true
                                                }
                                                .testTag("method2_sub_agent_link_btn"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Key,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Open Agency via Agent Link (Get Code)",
                                                    color = Color.White,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = onOpenCustomerService,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, Color(0xFFD5D2FA)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("method2_contact_admin_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HeadsetMic,
                                        contentDescription = "Contact Admin",
                                        tint = AgencyIndigoTitle,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = "Contact Admin / Customer Service",
                                        color = AgencyIndigoTitle,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Frosted Note Card matching Screenshot 2
                        item(key = "note_card") {
                            MyAgencyNoteCard(
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // REMINDER CONFIRMATION MODAL DIALOG (Matches Screenshot 5 Exactly)
    // =========================================================================
    if (showReminderDialog && matchedAgency != null) {
        Dialog(onDismissRequest = { showReminderDialog = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_agency_reminder_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Reminder",
                            color = AgencyInkDark,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "1. Please kindly confirm you are willing to join this agency.",
                            color = Color(0xFF42465C),
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        Text(
                            text = "2. Every host can only join one agency.",
                            color = Color(0xFF42465C),
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                        Text(
                            text = "3. If you want to leave agency, you need to apply to your agent.",
                            color = Color(0xFF42465C),
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }

                    HorizontalDivider(color = Color(0xFFECEEF5), thickness = 0.8.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clickable { showReminderDialog = false }
                                .testTag("reminder_cancel_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                color = Color(0xFF8B90A6),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(30.dp)
                                .background(Color(0xFFECEEF5))
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clickable {
                                    val target = matchedAgency
                                    showReminderDialog = false
                                    socialVm.joinAgencyConfirmed(
                                        me = myProfile,
                                        agency = target,
                                        myOwnAgency = myOwnAgency,
                                        settings = appSettings
                                    ) {
                                        agentIdInput = ""
                                    }
                                }
                                .testTag("reminder_confirm_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Confirm",
                                color = Color(0xFF635BFF),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // QUIT AGENCY REQUEST DIALOG (Sent Directly to Agency Owner for Approval)
    // =========================================================================
    if (showQuitDialog) {
        AlertDialog(
            onDismissRequest = { showQuitDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Quit Agency Request",
                    color = AgencyInkDark,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your quit request will be sent to your Agency Owner (${myProfile.agencyName ?: "Agency"}). You will be released once the Agency Owner approves it.",
                        color = AgencyInkSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = quitReasonInput,
                        onValueChange = { quitReasonInput = it.take(220) },
                        label = { Text("Valid reason for leaving") },
                        placeholder = { Text("Explain why you want to leave...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quit_agency_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (quitReasonInput.trim().length < 4) {
                            onNotify("Please enter a valid reason (at least 4 characters)")
                        } else {
                            onSubmitQuitAgency(myProfile, quitReasonInput.trim())
                            showQuitDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AgencyCardFrameBlue),
                    modifier = Modifier.testTag("quit_agency_submit_btn")
                ) {
                    Text("Submit to Owner", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuitDialog = false }) {
                    Text("Cancel", color = AgencyInkSecondary)
                }
            }
        )
    }

    // =========================================================================
    // CREATE OWN AGENCY APPLICATION DIALOG (Method 2)
    // =========================================================================
    if (showCreateAgencyDialog) {
        AlertDialog(
            onDismissRequest = { showCreateAgencyDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Apply to Create Agency",
                    color = AgencyInkDark,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Submit your agency details to LALA LIVE Admin. Once approved, Agent tools will automatically unlock on your Me page.",
                        color = AgencyInkSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = newAgencyNameInput,
                        onValueChange = { newAgencyNameInput = it.take(60) },
                        label = { Text("Agency Name") },
                        placeholder = { Text("e.g. Royal Star Agency") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_agency_name_input")
                    )
                    OutlinedTextField(
                        value = newAgencyCountryInput,
                        onValueChange = { newAgencyCountryInput = it.take(40) },
                        label = { Text("Country") },
                        placeholder = { Text("e.g. Pakistan") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_agency_country_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newAgencyNameInput.trim().length < 3) {
                            onNotify("Please enter an agency name (at least 3 characters)")
                        } else {
                            onApplyForOwnAgency(
                                newAgencyNameInput.trim(),
                                newAgencyCountryInput.trim().ifBlank { "Pakistan" }
                            )
                            showCreateAgencyDialog = false
                            newAgencyNameInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AgencyCardFrameBlue),
                    modifier = Modifier.testTag("create_agency_submit_btn")
                ) {
                    Text("Submit Application", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateAgencyDialog = false }) {
                    Text("Cancel", color = AgencyInkSecondary)
                }
            }
        )
    }

    if (showSubAgentLinkDialog && agencyCenterVm != null) {
        val resolvedSponsor by agencyCenterVm.subAgentSponsor.collectAsState()
        val resolvedTarget by agencyCenterVm.subAgentTargetUser.collectAsState()
        val codeRec by agencyCenterVm.subAgentCodeRecord.collectAsState()
        val subBusy by agencyCenterVm.subAgentBusy.collectAsState()
        val subStatus by agencyCenterVm.subAgentStatusMessage.collectAsState()
        val subError by agencyCenterVm.subAgentError.collectAsState()
        val myNumericId = remember(myProfile.lalaId, myProfile.userId) {
            AgencyCenterEngine.resolveCanonicalAgencyCode(myProfile.lalaId, myProfile.userId)
        }

        SubAgentOtpRegistrationDialog(
            fixedSponsor = null,
            initialSponsorLinkOrCode = initialSponsorLinkOrCode.orEmpty(),
            defaultTargetUserId = myNumericId,
            defaultCountry = myProfile.countryName?.ifBlank { "Pakistan" } ?: "Pakistan",
            resolvedSponsor = resolvedSponsor,
            resolvedTargetUser = resolvedTarget,
            codeRecord = codeRec,
            busy = subBusy,
            statusMessage = subStatus,
            errorMessage = subError,
            onLookupSponsor = agencyCenterVm::lookupSponsorAgent,
            onLookupTargetUser = agencyCenterVm::lookupTargetUserForSubAgent,
            onRequestCode = agencyCenterVm::requestSubAgentCode,
            onVerifyAndOpen = { sponsor, targetId, otp, agName, ctry ->
                agencyCenterVm.verifyAndOpenSubAgency(
                    sponsor = sponsor,
                    targetUserIdInput = targetId,
                    verificationCode = otp,
                    customAgencyName = agName,
                    country = ctry
                ) {
                    showSubAgentLinkDialog = false
                    agencyCenterVm.resetSubAgentFlow()
                }
            },
            onDismiss = {
                agencyCenterVm.resetSubAgentFlow()
                showSubAgentLinkDialog = false
            }
        )
    }
}

private fun resolveAgencyDisplayId(
    agency: AgentProfile,
    ownerPublic: PublicProfile?
): String {
    val ownerDigits = (agency.ownerLalaId ?: ownerPublic?.lalaId).orEmpty().filter { it.isDigit() }
    if (ownerDigits.length >= 4) return ownerDigits
    val codeDigits = agency.agencyIdCode.orEmpty().filter { it.isDigit() }
    if (codeDigits.length >= 4) return codeDigits
    return agency.agencyIdCode?.takeIf { it.isNotBlank() }
        ?: agency.inviteCode.takeIf { it.isNotBlank() }
        ?: "AG-LIVE"
}

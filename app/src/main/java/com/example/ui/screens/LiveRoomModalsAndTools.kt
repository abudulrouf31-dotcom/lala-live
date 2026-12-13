package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ChairAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.LalaAvatarBadge

private val SheetIndigo = Color(0xFF5D5BFF)

// --- 1. GUARDIAN RULES & ACTIVATION SHEET (Matches 0d7cb596 Screenshot) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardianRulesSheet(
    room: LiveRoom,
    onActivateGuardian: (tier: String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1D1048),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.25f)) }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Rules",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF331D73)
                    ) {
                        Text(
                            text = "👑 ${room.guardianCount} Active Guardians",
                            fontSize = 11.sp,
                            color = Color(0xFFFDE68A),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            item {
                GuardianRuleSection(
                    title = "Guardian Levels",
                    body = "Guardians are divided into three tiers: Silver, Gold, and King. If a user holds multiple Guardian levels simultaneously, only the highest level will be displayed."
                )
            }
            item {
                GuardianRuleSection(
                    title = "Privileges",
                    body = "• Priority Display: Guardians receive priority visibility in the live stream audience list.\n" +
                        "• Exclusive Badge: Guardian badges will be displayed in the live stream and on personal profiles.\n" +
                        "• Entrance Effects: Guardians enjoy special entrance effects when entering the live stream.\n" +
                        "• Chat Bubble: Exclusive Guardian chat bubbles are available in the live stream.\n" +
                        "• Privilege Gifts: Guardians unlock exclusive Privilege Gifts in the Gift Center."
                )
            }
            item {
                GuardianRuleSection(
                    title = "Revenue Sharing",
                    body = "The host receives 50% of the Guardian revenue as their share."
                )
            }
            item {
                GuardianRuleSection(
                    title = "Guardian List Ranking",
                    body = "Sorted by Guardian level from highest to lowest (King > Gold > Silver). Within the same level, users are ranked by their total contribution value in descending order."
                )
            }
            item {
                Text(
                    text = "Become a Guardian for ${room.hostName}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFDE68A)
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("Silver", "🛡️", Color(0xFF94A3B8)),
                        Triple("Gold", "🏅", Color(0xFFF59E0B)),
                        Triple("King", "👑", Color(0xFFA855F7))
                    ).forEach { (tier, icon, tint) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tint.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, tint),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onActivateGuardian(tier); onDismiss() }
                                .testTag("activate_guardian_${tier.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(icon, fontSize = 20.sp)
                                Text(tier, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("Activate", fontSize = 10.sp, color = Color(0xFFE2E8F0))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardianRuleSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = body,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            color = Color(0xFFD2C8EE)
        )
    }
}

// --- 2. MIC MANAGEMENT SHEET (Application guest | Invite to Mic | Gear -> Live mic settings) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicManagementSheet(
    room: LiveRoom,
    isHost: Boolean,
    audienceProfiles: List<PublicProfile>,
    onApproveRequest: (String) -> Unit,
    onRejectRequest: (String) -> Unit,
    onRequestMic: () -> Unit,
    onInviteToSeat: (PublicProfile) -> Unit,
    onUpdateMicSettings: (approvalRequired: Boolean, scope: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Application guest, 1 = Invite to Mic
    var showSettingsPage by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        contentColor = Color(0xFF1A1C24),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFD1D5DB)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 500.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            if (showSettingsPage) {
                // Live mic settings view (Matches 51775a96 Screenshot)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showSettingsPage = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF1F2330))
                    }
                    Text(
                        text = "Live mic settings",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1F2330),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.size(48.dp))
                }
                HorizontalDivider(color = Color(0xFFF1F3F7))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Co-host requests must be approved",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1F2330)
                        )
                        Switch(
                            checked = room.micApprovalRequired,
                            enabled = isHost,
                            onCheckedChange = { onUpdateMicSettings(it, room.micRequestScope) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SheetIndigo
                            )
                        )
                    }
                    HorizontalDivider(color = Color(0xFFF3F4F6))
                    Text(
                        text = "Who can request to join the mic",
                        fontSize = 12.sp,
                        color = Color(0xFF8C92A4),
                        fontWeight = FontWeight.Medium
                    )
                    listOf(
                        "all" to "All audiences",
                        "fans" to "Fans-only"
                    ).forEach { (key, label) ->
                        val active = room.micRequestScope == key
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable(enabled = isHost) { onUpdateMicSettings(room.micApprovalRequired, key) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, fontSize = 14.sp, color = Color(0xFF1F2330))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (active) SheetIndigo else Color.Transparent)
                                    .border(1.5.dp, if (active) SheetIndigo else Color(0xFFD1D5DB), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Header tabs + Gear button (Matches c79e7c83 & 57142d65 Screenshots)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        listOf(
                            "Call Queue (${room.micRequests.size})",
                            "Take on Call / Invite"
                        ).forEachIndexed { idx, label ->
                            val sel = selectedTab == idx
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { selectedTab = idx }
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 14.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) Color(0xFF1F2330) else Color(0xFF8C92A4)
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(if (sel) Color(0xFF1F2330) else Color.Transparent)
                                )
                            }
                        }
                    }
                    if (isHost) {
                        IconButton(
                            onClick = { showSettingsPage = true },
                            modifier = Modifier.testTag("mic_settings_gear_btn")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Live mic settings", tint = Color(0xFF374151))
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFFF1F3F7))

                if (selectedTab == 0) {
                    // Application guest tab
                    if (room.micRequests.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF3F4F6)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MicNone, contentDescription = null, tint = Color(0xFF9CA3AF), modifier = Modifier.size(34.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("No More Data", fontSize = 13.sp, color = Color(0xFF9CA3AF))
                            if (!isHost) {
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = { onRequestMic(); onDismiss() },
                                    colors = ButtonDefaults.buttonColors(containerColor = SheetIndigo),
                                    shape = RoundedCornerShape(22.dp)
                                ) {
                                    Text("Apply for Mic Seat")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(room.micRequests) { req ->
                                val parts = req.split(":")
                                val name = parts.getOrNull(1) ?: req
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF8F9FC),
                                    border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LalaAvatarBadge(name = name, size = 36.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2330))
                                            Text("Requested to join mic", fontSize = 11.sp, color = Color(0xFF6B7280))
                                        }
                                        if (isHost) {
                                            TextButton(onClick = { onRejectRequest(req) }) {
                                                Text("Decline", fontSize = 12.sp, color = Color(0xFFEF4444))
                                            }
                                            Button(
                                                onClick = { onApproveRequest(req) },
                                                colors = ButtonDefaults.buttonColors(containerColor = SheetIndigo),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(18.dp)
                                            ) {
                                                Text("Accept", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Invite to Mic / Take on Call tab (Search + Friends row + Room audience list)
                    var audienceSearch by remember { mutableStateOf("") }
                    val filteredAudience = remember(audienceProfiles, audienceSearch) {
                        val q = audienceSearch.trim().lowercase()
                        if (q.isEmpty()) audienceProfiles
                        else audienceProfiles.filter {
                            it.displayName.lowercase().contains(q) ||
                                it.lalaId.lowercase().contains(q) ||
                                it.userId.lowercase().contains(q)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = audienceSearch,
                                onValueChange = { audienceSearch = it },
                                placeholder = { Text("Search name or Lala ID to take on call...", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("mic_invite_search_input")
                            )
                        }
                        if (filteredAudience.isNotEmpty()) {
                            item {
                                Text("Quick Take on Call", fontSize = 12.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(filteredAudience.take(10), key = { it.userId }) { user ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(62.dp)
                                                .clickable { onInviteToSeat(user) }
                                        ) {
                                            ProfileThumbCircle(user.avatarUri, user.displayName, 44.dp)
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = user.displayName,
                                                fontSize = 11.sp,
                                                color = Color(0xFF1F2330),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Text("Room Audience (${filteredAudience.size})", fontSize = 12.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.SemiBold)
                        }
                        if (filteredAudience.isEmpty()) {
                            item {
                                Text("No matching audience members found.", fontSize = 12.sp, color = Color(0xFF9CA3AF))
                            }
                        } else {
                            items(filteredAudience, key = { "aud_${it.userId}" }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ProfileThumbCircle(user.avatarUri, user.displayName, 40.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1F2330),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEF3C7)) {
                                                Text(
                                                    "Lv.${user.wealthLevel}",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFFD97706),
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                "ID:${user.lalaId.replace(Regex("[^0-9]"), "")}",
                                                fontSize = 10.sp,
                                                color = Color(0xFF9CA3AF)
                                            )
                                        }
                                    }
                                    FilledTonalIconButton(
                                        onClick = { onInviteToSeat(user) },
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = Color(0xFFEEF0FF),
                                            contentColor = SheetIndigo
                                        )
                                    ) {
                                        Icon(Icons.Default.ChairAlt, contentDescription = "Invite to Mic", modifier = Modifier.size(18.dp))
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

// --- 3. HOST TOOLS & FEATURES CENTER GRID SHEET (Matches 03dcc94b Screenshot) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostToolsGridSheet(
    room: LiveRoom,
    isHost: Boolean,
    isMicMuted: Boolean,
    isVideoEnabled: Boolean,
    isRecording: Boolean,
    elapsedSeconds: Int,
    audienceProfiles: List<PublicProfile>,
    onToggleMic: () -> Unit,
    onToggleVideo: () -> Unit,
    onToggleRecording: () -> Unit,
    onSelectTheme: (String) -> Unit,
    onSelectTextBubble: (String) -> Unit,
    onResizeSeats: (Int) -> Unit,
    onToggleModerator: (String) -> Unit,
    onUpdateRoomSetting: (Map<String, Any?>, String) -> Unit,
    onSetWishTarget: (Int) -> Unit,
    onShareRoom: () -> Unit,
    onOpenFeatureRoute: (String) -> Unit,
    onOpenRolesManager: (() -> Unit)? = null,
    onFlipCamera: (() -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var subModal by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xF0181924),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.25f)) }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 1: Host Tools
            item {
                Text("Host Tools", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                val hostTools = listOf(
                    ToolGridEntry("Admins & Bans", Icons.Default.AdminPanelSettings, null) {
                        if (onOpenRolesManager != null) {
                            onDismiss()
                            onOpenRolesManager()
                        } else {
                            subModal = "admins"
                        }
                    },
                    ToolGridEntry("My theme", Icons.Default.Palette, null) { subModal = "theme" },
                    ToolGridEntry("Text Bubble", Icons.Default.ChatBubbleOutline, null) { subModal = "bubble" },
                    ToolGridEntry("Live Data", Icons.Default.BarChart, null) { subModal = "live_data" },
                    ToolGridEntry("Live Management", Icons.Default.Tune, null) { subModal = "management" },
                    ToolGridEntry("Ambient Sound", Icons.Default.MusicNote, if (room.ambientSoundEnabled) "On" else null) {
                        onUpdateRoomSetting(mapOf("ambientSoundEnabled" to !room.ambientSoundEnabled), if (!room.ambientSoundEnabled) "Ambient sound ON" else "Ambient sound OFF")
                    },
                    ToolGridEntry("Screen recording", Icons.Default.FiberManualRecord, if (isRecording) "REC" else null) {
                        onToggleRecording()
                    },
                    ToolGridEntry("Gem Reset", Icons.Default.RestartAlt, "Display") { subModal = "gem_reset" },
                    ToolGridEntry("Live Stream Intro", Icons.Default.Description, null) { subModal = "intro" }
                )
                ToolGridRows(entries = hostTools, columns = 5)
            }

            // Section 2: Basic Tools
            item {
                Text("Basic Tools", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                val basicTools = buildList {
                    add(ToolGridEntry("Microphone", if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic, if (isMicMuted) "Off" else "On") { onToggleMic() })
                    add(ToolGridEntry("Video", if (isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff, if (isVideoEnabled) "On" else "Off") { onToggleVideo() })
                    if (onFlipCamera != null) {
                        add(ToolGridEntry("Flip Cam", Icons.Default.Cameraswitch, null) { onFlipCamera() })
                    }
                    if (onMinimize != null) {
                        add(ToolGridEntry("Minimize", Icons.Default.PictureInPictureAlt, null) { onDismiss(); onMinimize() })
                    }
                    add(ToolGridEntry("Message", Icons.AutoMirrored.Filled.Message, null) { onDismiss(); onOpenFeatureRoute("messages") })
                    add(ToolGridEntry("Share", Icons.Default.Share, null) { onShareRoom(); onDismiss() })
                    add(ToolGridEntry("LIVE Event", Icons.Default.Event, null) { subModal = "event" })
                    add(ToolGridEntry("Effect & Msg", Icons.Default.AutoAwesome, if (room.effectsEnabled) "On" else "Off") {
                        onUpdateRoomSetting(mapOf("effectsEnabled" to !room.effectsEnabled), if (!room.effectsEnabled) "Gift effects enabled" else "Gift effects muted")
                    })
                    add(ToolGridEntry("Noise Reduction", Icons.Default.GraphicEq, if (room.noiseReductionEnabled) "On" else "Off") {
                        onUpdateRoomSetting(mapOf("noiseReductionEnabled" to !room.noiseReductionEnabled), if (!room.noiseReductionEnabled) "Noise reduction ON" else "Noise reduction OFF")
                    })
                }
                ToolGridRows(entries = basicTools, columns = 5)
            }

            // Section 3: Features Center (colorful circular icons)
            item {
                Text("Features Center", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                val features = listOf(
                    FeatureCenterEntry("Fruit Roller", "\uD83C\uDF53", Color(0xFFEF4444)) { onDismiss(); onOpenFeatureRoute("fruit_roller") },
                    FeatureCenterEntry("Rank", "🏆", Color(0xFFF59E0B)) { onDismiss(); onOpenFeatureRoute("ranking") },
                    FeatureCenterEntry("Rewards", "🎁", Color(0xFFF97316)) { onDismiss(); onOpenFeatureRoute("reward") },
                    FeatureCenterEntry("Store", "🛍️", Color(0xFF14B8A6)) { onDismiss(); onOpenFeatureRoute("store") },
                    FeatureCenterEntry("VIP", "👑", Color(0xFFEAB308)) { onDismiss(); onOpenFeatureRoute("vip") },
                    FeatureCenterEntry("Gift Center", "🎀", Color(0xFFEC4899)) { onDismiss(); onOpenFeatureRoute("gift_center") },
                    FeatureCenterEntry("Bag", "🎒", Color(0xFF8B5CF6)) { onDismiss(); onOpenFeatureRoute("bag") },
                    FeatureCenterEntry("Gift Gallery", "🖼️", Color(0xFFA855F7)) { onDismiss(); onOpenFeatureRoute("gift_center") },
                    FeatureCenterEntry("Gift Collection", "💎", Color(0xFF3B82F6)) { onDismiss(); onOpenFeatureRoute("medals") },
                    FeatureCenterEntry("Coins Trading", "🪙", Color(0xFFD97706)) { onDismiss(); onOpenFeatureRoute("coins_trading") },
                    FeatureCenterEntry("Gift Wish", "⭐", Color(0xFF06B6D4)) { subModal = "wish" }
                )
                features.chunked(5).forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { feat ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = feat.onClick),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(feat.tint.copy(alpha = 0.22f))
                                        .border(1.dp, feat.tint.copy(alpha = 0.65f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(feat.emoji, fontSize = 18.sp)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = feat.label,
                                    fontSize = 10.sp,
                                    color = Color(0xFFD2D5E2),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    lineHeight = 12.sp,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    // Sub-dialogs triggered from Host Tools
    when (subModal) {
        "theme" -> {
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("My Room Theme") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SocialEconomyCatalogs.partyRoomThemes.forEach { t ->
                            val sel = room.roomTheme == t
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) SheetIndigo.copy(alpha = 0.16f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (sel) SheetIndigo else Color(0xFFD1D5DB)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectTheme(t)
                                        subModal = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(t, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                                    if (sel) Icon(Icons.Default.Check, contentDescription = null, tint = SheetIndigo)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { subModal = null }) { Text("Close") } }
            )
        }
        "bubble" -> {
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Text Bubble Style") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LalaCatalogs.textBubblePresets.forEach { preset ->
                            val sel = room.textBubbleStyle == preset.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(preset.bgArgb),
                                border = BorderStroke(if (sel) 2.dp else 1.dp, Color(preset.borderArgb)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectTextBubble(preset.id)
                                        subModal = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(preset.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    if (sel) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { subModal = null }) { Text("Done") } }
            )
        }
        "management" -> {
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Live Management") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Switch Party Seat Layout (6 / 9 / 12 / 18):", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(6, 9, 12, 18)) { count ->
                                FilterChip(
                                    selected = room.seatCount == count,
                                    onClick = { if (isHost) onResizeSeats(count) },
                                    label = { Text("$count Seats") },
                                    modifier = Modifier.testTag("live_mgmt_seat_$count")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Allow audience gifts", fontSize = 13.sp)
                            Switch(
                                checked = room.allowAudienceGifts,
                                enabled = isHost,
                                onCheckedChange = {
                                    onUpdateRoomSetting(mapOf("allowAudienceGifts" to it), if (it) "Audience gifts ON" else "Audience gifts OFF")
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lock public chat", fontSize = 13.sp)
                            Switch(
                                checked = room.moderationLocked,
                                enabled = isHost,
                                onCheckedChange = {
                                    onUpdateRoomSetting(mapOf("moderationLocked" to it), if (it) "Public chat locked" else "Public chat unlocked")
                                }
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { subModal = null }) { Text("Done") } }
            )
        }
        "admins" -> {
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Room Admins (${room.moderatorUids.size})") },
                text = {
                    if (audienceProfiles.isEmpty()) {
                        Text("No users available to assign as Room Admin.")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            audienceProfiles.take(6).forEach { u ->
                                val isAdmin = u.userId in room.moderatorUids
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(u.displayName, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    TextButton(onClick = { if (isHost) onToggleModerator(u.userId) }) {
                                        Text(if (isAdmin) "Remove" else "Make Admin")
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { subModal = null }) { Text("Close") } }
            )
        }
        "live_data" -> {
            val hrs = elapsedSeconds / 3600
            val mins = (elapsedSeconds % 3600) / 60
            val secs = elapsedSeconds % 60
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Live Stream Data") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Duration: %02d:%02d:%02d".format(hrs, mins, secs))
                        Text("Active Viewers: ${room.viewerCount}")
                        Text("Points Earned: ${room.pointsEarned}")
                        Text("New Followers: ${room.newFollowers}")
                        Text("Gift Wish Progress: ${room.wishProgress} / ${room.wishTarget}")
                        Text("Room Theme: ${room.roomTheme}")
                    }
                },
                confirmButton = { Button(onClick = { subModal = null }) { Text("OK") } }
            )
        }
        "intro" -> {
            var draft by remember(room.roomIntro) { mutableStateOf(room.roomIntro ?: "") }
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Live Stream Intro") },
                text = {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 280) draft = it },
                        label = { Text("Room notice / intro") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateRoomSetting(mapOf("roomIntro" to draft.trim().ifBlank { null }), "Room intro updated")
                        subModal = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { subModal = null }) { Text("Cancel") } }
            )
        }
        "wish" -> {
            var wishDraft by remember(room.wishTarget) { mutableStateOf(room.wishTarget.toString()) }
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Set Gift Wish Goal") },
                text = {
                    OutlinedTextField(
                        value = wishDraft,
                        onValueChange = { wishDraft = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Target gifts (e.g. 166)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        val target = wishDraft.toIntOrNull()?.coerceIn(1, 999999) ?: 166
                        onSetWishTarget(target)
                        subModal = null
                    }) { Text("Save Wish") }
                },
                dismissButton = { TextButton(onClick = { subModal = null }) { Text("Cancel") } }
            )
        }
        "gem_reset" -> {
            var resetMode by remember { mutableStateOf("session") }
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("Room Gem Display Reset") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Reset the on-screen live room gem counter for audience goals. This is a display-only counter and NEVER reduces your earned Gems or Wallet balance.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = resetMode == "session",
                                onClick = { resetMode = "session" },
                                label = { Text("Reset Per Session") }
                            )
                            FilterChip(
                                selected = resetMode == "daily",
                                onClick = { resetMode = "daily" },
                                label = { Text("Reset Daily") }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateRoomSetting(
                            mapOf("gemDisplayResetMode" to resetMode, "gemDisplayResetAtMillis" to System.currentTimeMillis()),
                            if (resetMode == "session") "Gem display counter set to Reset Per Session (earnings preserved)"
                            else "Gem display counter set to Reset Daily (earnings preserved)"
                        )
                        subModal = null
                    }) { Text("Apply Reset Mode") }
                },
                dismissButton = { TextButton(onClick = { subModal = null }) { Text("Cancel") } }
            )
        }
        "event" -> {
            AlertDialog(
                onDismissRequest = { subModal = null },
                title = { Text("LIVE Event") },
                text = { Text("Open Streamer Center from the Live Summary or Me screen to manage scheduled LIVE Events.") },
                confirmButton = {
                    Button(onClick = { subModal = null; onDismiss(); onOpenFeatureRoute("streamer_center") }) {
                        Text("Open Streamer Center")
                    }
                },
                dismissButton = { TextButton(onClick = { subModal = null }) { Text("Close") } }
            )
        }
    }
}

private data class ToolGridEntry(
    val label: String,
    val icon: ImageVector,
    val badge: String?,
    val onClick: () -> Unit
)

private data class FeatureCenterEntry(
    val label: String,
    val emoji: String,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
private fun ToolGridRows(entries: List<ToolGridEntry>, columns: Int) {
    entries.chunked(columns).forEach { row ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            row.forEach { item ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = item.onClick),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, contentDescription = item.label, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        if (!item.badge.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (item.badge == "On") Color(0xFF22C55E) else if (item.badge == "REC") Color(0xFFEF4444) else Color(0xFF4B5563)
                            ) {
                                Text(
                                    text = item.badge,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        color = Color(0xFFD2D5E2),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        lineHeight = 12.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// --- 4. EMOJI & STICKER PICKER SHEET WITH DICE ROLLER (Matches 522c64c2 Screenshot) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomEmojiStickerSheet(
    onPickSticker: (LiveStickerItem) -> Unit,
    onRollDice: () -> Unit,
    onDismiss: () -> Unit
) {
    val packs = listOf("Mascot" to "😊", "Bear" to "🐻", "Frog" to "🐸", "Lemon" to "🍋")
    var selectedPack by remember { mutableStateOf("Mascot") }
    val packItems = remember(selectedPack) {
        LalaCatalogs.liveRoomStickers.filter { it.pack == selectedPack }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        contentColor = Color(0xFF1F2330),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFD1D5DB)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(packItems, key = { it.code }) { sticker ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF6F7FB))
                            .clickable { onPickSticker(sticker); onDismiss() }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("sticker_${sticker.code}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(sticker.emoji, fontSize = 26.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = sticker.label,
                            fontSize = 10.sp,
                            color = Color(0xFF4B5563),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFECEEF4))

            // Bottom category bar + Dice mini-roller
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    packs.forEach { (packName, emoji) ->
                        val active = selectedPack == packName
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color(0xFFEEF0FF) else Color.Transparent)
                                .border(1.dp, if (active) SheetIndigo else Color.Transparent, RoundedCornerShape(10.dp))
                                .clickable { selectedPack = packName },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { onRollDice(); onDismiss() },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFFFFF3E0),
                        contentColor = Color(0xFFD97706)
                    ),
                    modifier = Modifier.testTag("room_roll_dice_btn")
                ) {
                    Text("🎲 Roll Dice", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// --- 5. AUDIENCE & CONTRIBUTION LIST SHEET (Matches 11cb55d6 Screenshot) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudienceAndContributionSheet(
    room: LiveRoom,
    audienceProfiles: List<PublicProfile>,
    messages: List<LiveRoomMessage>,
    onInviteUser: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var topTab by remember { mutableIntStateOf(0) } // 0 = Audience, 1 = Contribution List
    var subFilter by remember { mutableStateOf("All") }

    val filteredAudience = remember(audienceProfiles, subFilter) {
        when (subFilter) {
            "VIP" -> audienceProfiles.filter { it.vipTier > 0 }
            "Guardian" -> audienceProfiles.filter { it.wealthLevel >= 5 }
            else -> audienceProfiles
        }
    }

    val contributors = remember(messages) {
        messages
            .filter { it.type == "gift" && (it.giftValue ?: 0) > 0 }
            .groupBy { it.senderUid }
            .map { (_, list) ->
                Triple(
                    list.first().senderName,
                    list.first().senderLevel ?: 1,
                    list.sumOf { it.giftValue ?: 0 }
                )
            }
            .sortedByDescending { it.third }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        contentColor = Color(0xFF1F2330),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFD1D5DB)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 500.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Audience (${room.viewerCount})", "Contribution List").forEachIndexed { idx, label ->
                    val sel = topTab == idx
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { topTab = idx }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) Color(0xFF1F2330) else Color(0xFF8C92A4)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(if (sel) Color(0xFF1F2330) else Color.Transparent)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFF1F3F7))

            if (topTab == 0) {
                // Sub-filter pills: All, Guardian, VIP
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All", "Guardian", "VIP").forEach { pill ->
                        val active = subFilter == pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) Color(0xFF1F2330) else Color(0xFFF3F4F6),
                            modifier = Modifier.clickable { subFilter = pill }
                        ) {
                            Text(
                                text = pill,
                                fontSize = 12.sp,
                                color = if (active) Color.White else Color(0xFF4B5563),
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (filteredAudience.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No audience in this category yet", fontSize = 13.sp, color = Color(0xFF9CA3AF))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredAudience, key = { it.userId }) { user ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProfileThumbCircle(user.avatarUri, user.displayName, 40.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${user.displayName} ${LalaCatalogs.countryFlags[user.countryCode] ?: ""}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF1F2330),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Lv.${user.wealthLevel} • VIP ${user.vipTier}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF6B7280)
                                    )
                                }
                                TextButton(onClick = { onInviteUser(user); onDismiss() }) {
                                    Text("Invite", fontSize = 12.sp, color = SheetIndigo, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            } else {
                // Contribution List
                if (contributors.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Send the first gift to top the Contribution List!", fontSize = 13.sp, color = Color(0xFF9CA3AF))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(contributors.size) { index ->
                            val (name, lv, coins) = contributors[index]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (index == 0) Color(0xFFF59E0B) else Color(0xFF6B7280),
                                    modifier = Modifier.width(30.dp)
                                )
                                LalaAvatarBadge(name = name, size = 36.dp, highlightGold = index == 0)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2330))
                                    Text("Lv.$lv Supporter", fontSize = 11.sp, color = Color(0xFF6B7280))
                                }
                                Text("🪙 $coins", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- 6. PK MATCH & OPPONENT SELECTOR SHEET ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PkMatchSelectorSheet(
    currentRoom: LiveRoom,
    otherLiveRooms: List<LiveRoom>,
    otherProfiles: List<PublicProfile>,
    onStartPk: (opponentUid: String, opponentName: String, opponentAvatar: String?, durationSeconds: Int) -> Unit,
    onEndPk: () -> Unit,
    onDismiss: () -> Unit
) {
    var durationSeconds by remember { mutableIntStateOf(240) } // 4 min default like screenshot 03:57

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF191528),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.25f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("⚡ PK Battle Center", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (currentRoom.pkActive) {
                    TextButton(onClick = { onEndPk(); onDismiss() }) {
                        Text("End PK", color = Color(0xFFFB7185), fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(180 to "3 Min", 240 to "4 Min", 300 to "5 Min").forEach { (secs, label) ->
                    FilterChip(
                        selected = durationSeconds == secs,
                        onClick = { durationSeconds = secs },
                        label = { Text(label) }
                    )
                }
            }

            // Random PK Quick Match button (routes through server-authoritative matchmaking)
            val randomCandidateRoom = otherLiveRooms.firstOrNull {
                it.hostUid != currentRoom.hostUid && it.status == "live" && it.roomType == "video"
            }
            Button(
                onClick = {
                    val uid = randomCandidateRoom?.hostUid.orEmpty()
                    val name = randomCandidateRoom?.hostName.orEmpty()
                    val avatar = randomCandidateRoom?.coverUri
                    onStartPk(uid, name, avatar, durationSeconds)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("start_random_pk_btn")
            ) {
                Icon(Icons.Default.FlashOn, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Start Random PK Match", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            val candidates = otherLiveRooms.filter { it.hostUid != currentRoom.hostUid && it.status == "live" }
            if (candidates.isNotEmpty()) {
                Text("Live Hosts Online (${candidates.size})", fontSize = 12.sp, color = Color(0xFFC4B5FD), fontWeight = FontWeight.SemiBold)
                candidates.take(5).forEach { target ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileThumbCircle(target.coverUri, target.hostName, 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(target.hostName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text("${target.category} • ${target.viewerCount} viewers", fontSize = 11.sp, color = Color(0xFFB3A9D6))
                            }
                            Button(
                                onClick = {
                                    onStartPk(target.hostUid, target.hostName, target.coverUri, durationSeconds)
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SheetIndigo),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("PK", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileThumbCircle(
    imageUri: String?,
    fallbackName: String,
    size: androidx.compose.ui.unit.Dp
) {
    if (!imageUri.isNullOrBlank()) {
        AsyncImage(
            model = imageUri,
            contentDescription = fallbackName,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        LalaAvatarBadge(name = fallbackName, size = size)
    }
}

// --- LIVE MIC, AUDIO, VOLUME, VOICE EFFECT & QUALITY STUDIO SHEET ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveAudioQualityStudioSheet(
    room: LiveRoom,
    isHost: Boolean,
    isMicMuted: Boolean,
    zegoState: com.example.live.zego.ZegoSessionUiState,
    onToggleMic: () -> Unit,
    onMicVolumeChange: (Int) -> Unit,
    onRoomPlayVolumeChange: (Int) -> Unit,
    onSpeakerRouteToggle: (Boolean) -> Unit,
    onAudioEnhancementsChange: (ans: Boolean, aec: Boolean, agc: Boolean) -> Unit,
    onVoiceReverbChange: (String) -> Unit,
    onVideoQualityChange: (String) -> Unit,
    onAudioQualityChange: (String) -> Unit,
    onResizeSeats: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xF7140928),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0x66FDE68A)) }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Mic, Audio & Live Quality Studio",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFDE68A)
                        )
                        Text(
                            text = "Tune voice clarity, volume, reverb, quality & party seats",
                            fontSize = 11.sp,
                            color = Color(0xFFC4B5FD)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isMicMuted) Color(0x44EF4444) else Color(0x4410B981),
                        border = BorderStroke(1.dp, if (isMicMuted) Color(0xFFEF4444) else Color(0xFF34D399)),
                        modifier = Modifier
                            .clickable(onClick = onToggleMic)
                            .testTag("audio_studio_mic_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Toggle Mic",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isMicMuted) "Mic Off" else "Mic Live",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Mic Boost & Room Speaker Volume Sliders
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1F103D),
                    border = BorderStroke(1.dp, Color(0x44A855F7))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🎙️ Microphone Boost Volume", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("${zegoState.micCaptureVolume}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                        }
                        Slider(
                            value = zegoState.micCaptureVolume.toFloat(),
                            onValueChange = { onMicVolumeChange(it.toInt()) },
                            valueRange = 0f..200f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFDE68A),
                                activeTrackColor = Color(0xFFA855F7)
                            ),
                            modifier = Modifier.testTag("audio_studio_mic_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🔊 Room Speaker Volume", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("${zegoState.roomPlayVolume}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                        }
                        Slider(
                            value = zegoState.roomPlayVolume.toFloat(),
                            onValueChange = { onRoomPlayVolumeChange(it.toInt()) },
                            valueRange = 0f..200f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF34D399),
                                activeTrackColor = Color(0xFF10B981)
                            ),
                            modifier = Modifier.testTag("audio_studio_speaker_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Audio Output Route", fontSize = 12.5.sp, color = Color(0xFFD8CCF2))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = zegoState.speakerRouteEnabled,
                                    onClick = { onSpeakerRouteToggle(true) },
                                    label = { Text("Speaker", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = !zegoState.speakerRouteEnabled,
                                    onClick = { onSpeakerRouteToggle(false) },
                                    label = { Text("Earpiece", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // Voice Clarity (ANS / AEC / AGC) & Voice Studio Reverb Presets
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1F103D),
                    border = BorderStroke(1.dp, Color(0x44A855F7))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("✨ Crystal Voice Clarity & Effects", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = zegoState.ansEnabled,
                                onClick = { onAudioEnhancementsChange(!zegoState.ansEnabled, zegoState.aecEnabled, zegoState.agcEnabled) },
                                label = { Text("Noise Cut", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = zegoState.aecEnabled,
                                onClick = { onAudioEnhancementsChange(zegoState.ansEnabled, !zegoState.aecEnabled, zegoState.agcEnabled) },
                                label = { Text("Echo Cancel", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = zegoState.agcEnabled,
                                onClick = { onAudioEnhancementsChange(zegoState.ansEnabled, zegoState.aecEnabled, !zegoState.agcEnabled) },
                                label = { Text("Auto Boost", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Voice Studio Effect:", fontSize = 12.sp, color = Color(0xFFC4B5FD))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("Natural", "Studio Warm", "Concert", "KTV")) { preset ->
                                FilterChip(
                                    selected = zegoState.voiceReverbPreset == preset,
                                    onClick = { onVoiceReverbChange(preset) },
                                    label = { Text(preset, fontSize = 11.5.sp) },
                                    modifier = Modifier.testTag("audio_preset_${preset.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }
                }
            }

            // Live Video & Audio Quality Controls
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF1F103D),
                    border = BorderStroke(1.dp, Color(0x44A855F7))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("📡 Live Broadcast Quality", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                        Text("Video Resolution:", fontSize = 12.sp, color = Color(0xFFC4B5FD))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SD 360p", "SD 540p", "HD 720p", "Full HD 1080p").forEach { q ->
                                FilterChip(
                                    selected = zegoState.videoQualityPreset == q,
                                    onClick = { onVideoQualityChange(q) },
                                    label = { Text(q, fontSize = 11.sp) },
                                    modifier = Modifier.testTag("video_quality_${q.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                        Text("Audio Bitrate & Stereo:", fontSize = 12.sp, color = Color(0xFFC4B5FD))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Standard", "HD Voice", "Hi-Fi Studio").forEach { aq ->
                                FilterChip(
                                    selected = zegoState.audioQualityPreset == aq,
                                    onClick = { onAudioQualityChange(aq) },
                                    label = { Text(aq, fontSize = 11.sp) },
                                    modifier = Modifier.testTag("audio_quality_${aq.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }
                }
            }

            // Host Party Seat Layout Switcher (6 / 9 / 12 / 18 Seats)
            if (isHost && room.roomType == "voice_party") {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF1F103D),
                        border = BorderStroke(1.dp, Color(0x66FDE68A))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("🪑 Party Room Seats (6 / 9 / 12 / 18)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDE68A))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(6, 9, 12, 18).forEach { count ->
                                    val selected = room.seatCount == count
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onResizeSeats(count) },
                                        label = { Text("$count", fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("audio_studio_seats_$count")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

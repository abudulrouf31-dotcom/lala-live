package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Verified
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

private val PoppoIndigo = Color(0xFF5D5BFF)
private val PoppoDarkSheet = Color(0xFF1A1B22)
private val PoppoDarkCard = Color(0xFF242631)

// --- VISUAL MINI SEAT-GRID SELECTOR ICON (4 / 6 / 9 / 12 / 16 SEATS) ---

@Composable
fun SeatLayoutGridIcon(
    seatCount: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val activeColor = if (selected) Color(0xFFFFE58A) else Color.White.copy(alpha = 0.50f)
    val boxBrush = if (selected) {
        Brush.verticalGradient(listOf(Color(0x886B14EC), Color(0x88C81EFF)))
    } else {
        Brush.verticalGradient(listOf(Color(0x44280B5C), Color(0x33160638)))
    }
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(Color(0xFFFFF2B0), Color(0xFFFFC131), Color(0xFFFF96E8)))
    } else {
        Brush.linearGradient(listOf(Color(0x55B98CFF), Color(0x33FFFFFF)))
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(boxBrush)
            .border(if (selected) 1.5.dp else 0.9.dp, borderBrush, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
            .testTag("party_seat_option_$seatCount")
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center
        ) {
            when (seatCount) {
                4 -> MiniSeatMatrix(rows = 2, cols = 2, color = activeColor, gap = 3.dp, corner = 3.dp)
                6 -> MiniSeatMatrix(rows = 2, cols = 3, color = activeColor, gap = 2.5.dp, corner = 2.dp)
                9 -> MiniSeatMatrix(rows = 3, cols = 3, color = activeColor, gap = 2.dp, corner = 2.dp)
                12 -> MiniSeatMatrix(rows = 3, cols = 4, color = activeColor, gap = 1.8.dp, corner = 1.5.dp)
                16 -> MiniSeatMatrix(rows = 4, cols = 4, color = activeColor, gap = 1.5.dp, corner = 1.5.dp)
                else -> MiniSeatMatrix(rows = 3, cols = 6, color = activeColor, gap = 1.2.dp, corner = 1.2.dp)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = "$seatCount",
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (selected) Color(0xFFFFE58A) else Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun MiniSeatMatrix(
    rows: Int,
    cols: Int,
    color: Color,
    gap: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        repeat(rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                repeat(cols) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(corner))
                            .background(color)
                    )
                }
            }
        }
    }
}

// --- LIVE PHOTO & COVER POLICIES SCREEN (Matches Poppo Live Photo Screenshots) ---

private data class CoverAuditRule(
    val title: String,
    val emoji: String,
    val tint: Color
)

private val CoverAuditViolations = listOf(
    CoverAuditRule("Blurred figure", "🌫️", Color(0xFFE5E7EB)),
    CoverAuditRule("Collage, Multiple people", "👥", Color(0xFFFDE68A)),
    CoverAuditRule("Images with watermarks, text", "🔤", Color(0xFFBFDBFE)),
    CoverAuditRule("Border", "🖼️", Color(0xFFDDD6FE)),
    CoverAuditRule("Seductive pictures", "🚫", Color(0xFFFECACA)),
    CoverAuditRule("Indecent action", "⚠️", Color(0xFFFED7AA)),
    CoverAuditRule("Not myself", "🎭", Color(0xFFE2E8F0)),
    CoverAuditRule("Monochrome photo", "⬛", Color(0xFFD1D5DB)),
    CoverAuditRule("Minors", "🔞", Color(0xFFFBCFE8))
)

@Composable
fun LivePhotoPolicyScreen(
    currentCoverUri: String?,
    coverMode: String,
    dailyUploadsUsed: Int,
    onCoverModeChange: (String) -> Unit,
    onPickNewCover: (Uri) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickNewCover(uri)
    }

    val hasCustomCover = !currentCoverUri.isNullOrBlank()
    val coverScore = if (hasCustomCover) 90 else 70
    val scoreMessage = if (hasCustomCover) {
        "90 points! High-quality cover, priority exposure active 💪"
    } else {
        "70 points! Standard cover, improvement rewarded 💪"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFFF8F9FC)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("live_photo_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFF1F2330))
                }
                Text(
                    text = "Live Photo",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1F2330),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(48.dp))
            }

            // Professional Mode / Chill Mode tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("professional" to "Professional Mode", "chill" to "Chill Mode").forEach { (key, label) ->
                    val selected = coverMode == key
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { onCoverModeChange(key) }
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("cover_mode_$key")
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color(0xFF1A1C24) else Color(0xFF8C92A4)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(0xFF1A1C24) else Color.Transparent)
                        )
                    }
                }
            }

            // Pink daily limit notice banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFF0F3))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Cover upload limited to 5 times daily. ($dailyUploadsUsed/5 used today)",
                    fontSize = 12.sp,
                    color = Color(0xFFE11D48),
                    fontWeight = FontWeight.Medium
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Current cover preview + quality score
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFE7E9F5))
                                .clickable {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                        ) {
                            if (hasCustomCover) {
                                AsyncImage(
                                    model = currentCoverUri,
                                    contentDescription = "Current Live Cover",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED)))
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PhotoCamera,
                                        contentDescription = "Upload cover",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            // Verified heart badge bottom center
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF38BDF8)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Favorite,
                                    contentDescription = "Cover Score $coverScore",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = scoreMessage,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1F2330),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Professional Mode Benefits Card
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFECEEF5))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (coverMode == "professional") {
                                    "Broadcast in Professional Mode and unlock these benefits"
                                } else {
                                    "Chill Mode • Relaxed Social Streaming"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF232634),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            BenefitItemRow(
                                number = "1",
                                title = "Start the hourly task",
                                subtitle = "Challenge hourly tasks and easily earn points",
                                icon = Icons.Default.CardGiftcard,
                                iconTint = PoppoIndigo
                            )
                            BenefitItemRow(
                                number = "2",
                                title = "Unlock random PK",
                                subtitle = "Get randomly matched for a PK and instantly meet people with shared interests",
                                icon = Icons.Default.FlashOn,
                                iconTint = Color(0xFF6366F1)
                            )
                            BenefitItemRow(
                                number = "3",
                                title = "Activate the exclusive badge",
                                subtitle = "Wear your verified badge and showcase your unique identity",
                                icon = Icons.Default.Verified,
                                iconTint = Color(0xFF3B82F6)
                            )
                            BenefitItemRow(
                                number = "4",
                                title = "Select high-quality covers",
                                subtitle = "90+ points: basic traffic support with 30+ exposures. 60–80 points: optimize your cover for more recommendations.",
                                icon = Icons.Default.AutoAwesome,
                                iconTint = Color(0xFF8B5CF6)
                            )
                        }
                    }
                }

                // Audit policy 3x3 grid ("The cover cannot pass the audit")
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFECEEF5))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "The cover cannot pass the audit",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F2330),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            CoverAuditViolations.chunked(3).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { rule ->
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(rule.tint),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(rule.emoji, fontSize = 26.sp)
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(bottom = 5.dp)
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFEF4444)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = "Not allowed",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = rule.title,
                                                fontSize = 11.sp,
                                                lineHeight = 13.sp,
                                                color = Color(0xFF4B5563),
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Change Cover CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = dailyUploadsUsed < 5,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PoppoIndigo,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("change_cover_picker_btn")
                ) {
                    Text(
                        text = if (dailyUploadsUsed < 5) "Change Cover" else "Daily Cover Limit Reached (5/5)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BenefitItemRow(
    number: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "$number.",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = PoppoIndigo
                )
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1F2330)
                )
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF22C55E),
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = Color(0xFF6B7280)
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        }
    }
}

// --- PRE-LIVE "..." MORE OPTIONS BOTTOM SHEET (Matches 369a8f30 Screenshot) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreLiveMoreSheet(
    allowAudienceGifts: Boolean,
    invisibleSpectators: Boolean,
    publicChatOpen: Boolean,
    roomPassword: String,
    roomIntro: String,
    micApprovalRequired: Boolean,
    micRequestScope: String,
    onToggleAudienceGifts: (Boolean) -> Unit,
    onToggleInvisibleSpectators: (Boolean) -> Unit,
    onTogglePublicChat: (Boolean) -> Unit,
    onSavePassword: (String) -> Unit,
    onSaveIntro: (String) -> Unit,
    onSaveSpeechSettings: (approvalRequired: Boolean, scope: String) -> Unit,
    onScheduleEvent: (title: String, category: String, whenLabel: String) -> Unit,
    onDismiss: () -> Unit
) {
    var showKeyRoomDialog by remember { mutableStateOf(false) }
    var showIntroDialog by remember { mutableStateOf(false) }
    var showSpeechDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showAssistantDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PoppoDarkSheet,
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.25f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "More",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )

            MoreSwitchRow(
                title = "Allow audience to send gifts",
                checked = allowAudienceGifts,
                onCheckedChange = onToggleAudienceGifts,
                testTagName = "more_allow_gifts_switch"
            )
            MoreSwitchRow(
                title = "Invisible Spectators",
                checked = invisibleSpectators,
                onCheckedChange = onToggleInvisibleSpectators,
                testTagName = "more_invisible_switch"
            )
            MoreSwitchRow(
                title = "Public Chat Open (Assistant)",
                checked = publicChatOpen,
                onCheckedChange = onTogglePublicChat,
                testTagName = "more_public_chat_switch"
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))
            MoreNavRow(
                title = "Live Assistant",
                badgeText = "Active",
                showRedDot = false,
                onClick = { showAssistantDialog = true }
            )
            MoreNavRow(
                title = "LIVE Event",
                badgeText = "Schedule",
                showRedDot = true,
                onClick = { showEventDialog = true }
            )
            MoreNavRow(
                title = "Key room",
                badgeText = if (roomPassword.isBlank()) "Open" else "Locked",
                showRedDot = false,
                onClick = { showKeyRoomDialog = true }
            )
            MoreNavRow(
                title = "Live Stream Introduction",
                badgeText = if (roomIntro.isBlank()) "Not set" else "Saved",
                showRedDot = false,
                onClick = { showIntroDialog = true }
            )
            MoreNavRow(
                title = "Speech Settings",
                badgeText = when (micRequestScope) {
                    "fans" -> "Fans"
                    else -> "All"
                },
                showRedDot = false,
                onClick = { showSpeechDialog = true }
            )
        }
    }

    if (showKeyRoomDialog) {
        var pwdDraft by remember(roomPassword) { mutableStateOf(roomPassword) }
        AlertDialog(
            onDismissRequest = { showKeyRoomDialog = false },
            title = { Text("Key Room Password") },
            text = {
                OutlinedTextField(
                    value = pwdDraft,
                    onValueChange = { if (it.length <= 16) pwdDraft = it },
                    label = { Text("Enter password (blank = open room)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onSavePassword(pwdDraft.trim()); showKeyRoomDialog = false }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showKeyRoomDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showIntroDialog) {
        var introDraft by remember(roomIntro) { mutableStateOf(roomIntro) }
        AlertDialog(
            onDismissRequest = { showIntroDialog = false },
            title = { Text("Live Stream Introduction") },
            text = {
                OutlinedTextField(
                    value = introDraft,
                    onValueChange = { if (it.length <= 280) introDraft = it },
                    label = { Text("Welcome announcement for viewers") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onSaveIntro(introDraft.trim()); showIntroDialog = false }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showIntroDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSpeechDialog) {
        var approvalDraft by remember(micApprovalRequired) { mutableStateOf(micApprovalRequired) }
        var scopeDraft by remember(micRequestScope) { mutableStateOf(micRequestScope) }
        AlertDialog(
            onDismissRequest = { showSpeechDialog = false },
            title = { Text("Speech & Mic Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Require host approval", fontSize = 13.sp)
                        Switch(checked = approvalDraft, onCheckedChange = { approvalDraft = it })
                    }
                    Text("Who can request to join mic:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    listOf("all" to "All audiences", "fans" to "Fans-only").forEach { (key, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scopeDraft = key }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = scopeDraft == key, onClick = { scopeDraft = key })
                            Spacer(Modifier.width(6.dp))
                            Text(label, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveSpeechSettings(approvalDraft, scopeDraft)
                    showSpeechDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSpeechDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEventDialog) {
        var evtTitle by remember { mutableStateOf("") }
        var evtTime by remember { mutableStateOf("Tonight 21:00") }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Create LIVE Event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = evtTitle,
                        onValueChange = { if (it.length <= 80) evtTitle = it },
                        label = { Text("Event Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = evtTime,
                        onValueChange = { if (it.length <= 40) evtTime = it },
                        label = { Text("Schedule Time") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (evtTitle.isNotBlank()) {
                        onScheduleEvent(evtTitle.trim(), "Party", evtTime.trim().ifEmpty { "Soon" })
                        showEventDialog = false
                    }
                }) { Text("Publish Event") }
            },
            dismissButton = {
                TextButton(onClick = { showEventDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAssistantDialog) {
        AlertDialog(
            onDismissRequest = { showAssistantDialog = false },
            title = { Text("Live Assistant") },
            text = {
                Text(
                    "Live Assistant automatically welcomes new viewers, monitors room safety rules, highlights big gifts with ticker ribbons, and tracks your hourly income task progress.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(onClick = { showAssistantDialog = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun MoreSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTagName: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, color = Color(0xFFE5E7F0), fontWeight = FontWeight.Medium)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTagName),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = PoppoIndigo,
                uncheckedThumbColor = Color(0xFF9CA3AF),
                uncheckedTrackColor = PoppoDarkCard
            )
        )
    }
}

@Composable
private fun MoreNavRow(
    title: String,
    badgeText: String,
    showRedDot: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, color = Color(0xFFE5E7F0), fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (showRedDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                )
            }
            if (badgeText.isNotEmpty()) {
                Text(badgeText, fontSize = 12.sp, color = Color(0xFF9CA3AF))
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFF9CA3AF),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// --- STREAMER CENTER SCREEN (Live Data, Host Broadcast History & Scheduled LIVE Events) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamerCenterScreen(
    myHostRooms: List<com.example.data.LiveRoom>,
    liveEvents: List<com.example.data.LiveEvent>,
    onBack: () -> Unit,
    onGoLive: () -> Unit,
    onScheduleEvent: (title: String, category: String, whenLabel: String) -> Unit
) {
    BackHandler(onBack = onBack)
    var showCreateEvent by remember { mutableStateOf(false) }

    val totalSeconds = remember(myHostRooms) { myHostRooms.sumOf { it.durationSeconds } }
    val totalPoints = remember(myHostRooms) { myHostRooms.sumOf { it.pointsEarned } }
    val totalViewers = remember(myHostRooms) { myHostRooms.sumOf { it.viewerCount } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Streamer Center", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("streamer_center_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onGoLive) {
                        Text("Go Live", fontWeight = FontWeight.Bold, color = PoppoIndigo)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED))))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Creator Analytics", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${myHostRooms.size}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text("Sessions", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                            Column {
                                Text("${totalSeconds / 60}m", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text("Live Time", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                            Column {
                                Text("$totalPoints", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFDE68A))
                                Text("Points", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                            Column {
                                Text("$totalViewers", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text("Viewers", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                            }
                        }
                        Button(
                            onClick = onGoLive,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = PoppoIndigo),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Start Live", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("LIVE Events (${liveEvents.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = { showCreateEvent = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Create Event", fontSize = 12.sp)
                    }
                }
            }

            if (liveEvents.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No upcoming LIVE events yet. Tap Create Event to announce your next show!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(liveEvents.size) { idx ->
                    val evt = liveEvents[idx]
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(evt.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("${evt.category} • ${evt.scheduledLabel}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("🔔 ${evt.reminderCount}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PoppoIndigo)
                        }
                    }
                }
            }

            item {
                Text("Recent Broadcasts (${myHostRooms.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            items(myHostRooms.size) { idx ->
                val rm = myHostRooms[idx]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rm.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${if (rm.roomType == "voice_party") "Party (${rm.seatCount} seats)" else "Video Live"} • ${rm.durationSeconds / 60}m • ${rm.viewerCount} viewers",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("${rm.pointsEarned} pts", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                    }
                }
            }
        }
    }

    if (showCreateEvent) {
        var evtTitle by remember { mutableStateOf("") }
        var evtTime by remember { mutableStateOf("Tonight 21:00") }
        AlertDialog(
            onDismissRequest = { showCreateEvent = false },
            title = { Text("Schedule LIVE Event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = evtTitle,
                        onValueChange = { if (it.length <= 80) evtTitle = it },
                        label = { Text("Event Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = evtTime,
                        onValueChange = { if (it.length <= 40) evtTime = it },
                        label = { Text("Schedule Time") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (evtTitle.isNotBlank()) {
                        onScheduleEvent(evtTitle.trim(), "Party", evtTime.trim().ifEmpty { "Soon" })
                        showCreateEvent = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateEvent = false }) { Text("Cancel") } }
        )
    }
}


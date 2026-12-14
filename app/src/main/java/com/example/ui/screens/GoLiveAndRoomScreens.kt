package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Duo
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.*
import com.example.data.live.*
import com.example.data.pk.*
import com.example.live.music.LiveMusicTrack
import com.example.live.music.LiveMusicUiState
import com.example.live.network.ConnectivityUiState
import com.example.live.network.ZegoRecoveryPhase
import com.example.live.zego.ZegoBeautySettings
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSessionUiState
import com.example.ui.components.*
import com.example.ui.social.AnimatedGiftEffectOverlay
import com.example.ui.theme.LocalLalaBrand
import com.example.viewmodel.GiftAnimationEvent
import kotlinx.coroutines.delay

private val IndigoCta = LalaLuxuryColors.RoyalPurple

data class LiveLaunchConfig(
    val title: String,
    val category: String,
    val language: String,
    val roomType: String,
    val seatCount: Int,
    val privateRoom: Boolean,
    val coverUri: String?,
    val coverMode: String,
    val allowAudienceGifts: Boolean,
    val invisibleSpectators: Boolean,
    val micApprovalRequired: Boolean,
    val micRequestScope: String,
    val roomIntro: String?,
    val roomPassword: String?,
    val videoParty: Boolean,
    val roomTheme: String,
    val streamQuality: String = "HD 720p"
)

// --- MODULE 10 & 11: GO LIVE & HOLD A PARTY SETUP SCREEN (Matches 974e44fc & 4bf1b28e) ---

@Composable
fun GoLiveSetupScreen(
    initialPartyMode: Boolean = false,
    profile: UserProfile? = null,
    dailyCoverUploadsUsed: Int = 0,
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    beautySettings: ZegoBeautySettings = zegoState.beautySettings,
    onUpdateBeautySettings: (ZegoBeautySettings) -> Unit = {},
    onBindZegoPreLivePreview: (TextureView, Boolean) -> Unit = { _, _ -> },
    onStopZegoPreLivePreview: (TextureView?) -> Unit = {},
    onSwitchZegoCamera: (Boolean) -> Unit = {},
    onUploadCoverPhoto: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onUploadPartyBackground: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    friendsList: List<PublicProfile> = emptyList(),
    onInviteFriend: (PublicProfile) -> Unit = {},
    onScheduleEvent: (title: String, category: String, whenLabel: String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    onOpenRanking: () -> Unit,
    onOpenFaceVerification: () -> Unit = {},
    onOpenEditProfile: () -> Unit = {},
    requireFaceVerification: Boolean = false,
    requireProfileAndCover: Boolean = false,
    isStartingLive: Boolean = false,
    liveStartError: String? = null,
    onDismissLiveStartError: () -> Unit = {},
    onLaunchConfigured: (LiveLaunchConfig) -> Unit
) {
    val handleSafeBack = {
        onStopZegoPreLivePreview(null)
        onBack()
    }
    BackHandler(onBack = handleSafeBack)
    val context = LocalContext.current
    val partyRulesPrefs = remember(context) {
        context.getSharedPreferences("lala_party_rules_prefs", android.content.Context.MODE_PRIVATE)
    }

    var isPartyMode by remember { mutableStateOf(initialPartyMode) }
    var partySubMode by remember { mutableStateOf("voice") } // "voice" | "video" | "voice_video"
    var seatCount by remember { mutableIntStateOf(6) }
    var videoSeatCount by remember { mutableIntStateOf(0) }
    var selectedBgKey by remember { mutableStateOf("velvet") }
    var customBgUrl by remember { mutableStateOf<String?>(null) }
    var streamQuality by remember(zegoState.telemetry.userTargetPreset) {
        mutableStateOf(zegoState.telemetry.userTargetPreset)
    }
    var title by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var category by remember { mutableStateOf(PartyRoomCatalogs.partyTags.first()) }
    var privateRoom by remember { mutableStateOf(false) }
    var roomPassword by remember { mutableStateOf("") }
    var roomIntro by remember { mutableStateOf("") }
    var roomTheme by remember { mutableStateOf(SocialEconomyCatalogs.partyRoomThemes.first()) }
    var allowAudienceGifts by remember { mutableStateOf(true) }
    var invisibleSpectators by remember { mutableStateOf(false) }
    var publicChatOpen by remember { mutableStateOf(true) }
    var micApprovalRequired by remember { mutableStateOf(true) }
    var micRequestScope by remember { mutableStateOf("all") }
    var coverMode by remember { mutableStateOf("professional") }
    var coverUri by remember(profile?.coverUri) { mutableStateOf(profile?.coverUri) }
    var uploadsUsed by remember(dailyCoverUploadsUsed) { mutableIntStateOf(dailyCoverUploadsUsed) }
    var useFrontCamera by remember { mutableStateOf(true) }

    var showCoverPolicyScreen by remember { mutableStateOf(false) }
    var showPartyCoverSheet by remember { mutableStateOf(false) }
    var showPartyBackgroundSheet by remember { mutableStateOf(false) }
    var showPartySeatModeSheet by remember { mutableStateOf(false) }
    var showPartyInviteSheet by remember { mutableStateOf(false) }
    var showPartyRulesDialog by remember(isPartyMode) {
        mutableStateOf(isPartyMode && !partyRulesPrefs.getBoolean("party_rules_accepted", false))
    }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showBeautyStudioSheet by remember { mutableStateOf(false) }
    var readinessWarning by remember { mutableStateOf<String?>(null) }

    val encodedPartyTheme = remember(selectedBgKey, customBgUrl, partySubMode, videoSeatCount) {
        PartyRoomConfigCodec.encode(
            backgroundKey = selectedBgKey,
            customBackgroundUrl = customBgUrl,
            seatMode = partySubMode,
            videoSeatCount = videoSeatCount
        )
    }

    val readiness = remember(profile, coverUri, requireFaceVerification, requireProfileAndCover) {
        GoLiveReadinessGate.evaluate(
            profile = profile,
            selectedCoverUri = coverUri,
            requireFaceVerification = requireFaceVerification,
            requireProfileAndCover = requireProfileAndCover,
            requireCoverPhoto = false
        )
    }
    LaunchedEffect(readiness.canGoLive) {
        if (readiness.canGoLive) readinessWarning = null
    }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPerm = result[Manifest.permission.CAMERA]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        hasAudioPerm = result[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    LaunchedEffect(Unit) {
        val missing = buildList {
            if (!hasCameraPerm) add(Manifest.permission.CAMERA)
            if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
        }
        if (missing.isNotEmpty()) {
            permLauncher.launch(missing.toTypedArray())
        }
    }

    if (showCoverPolicyScreen) {
        LivePhotoPolicyScreen(
            currentCoverUri = coverUri?.takeIf { it.isNotBlank() },
            coverMode = coverMode,
            dailyUploadsUsed = uploadsUsed,
            onCoverModeChange = { coverMode = it },
            onPickNewCover = { picked ->
                onUploadCoverPhoto(picked) { savedDataUri ->
                    coverUri = savedDataUri
                    uploadsUsed = (uploadsUsed + 1).coerceAtMost(3)
                }
            },
            onBack = { showCoverPolicyScreen = false }
        )
        return
    }

    if (isPartyMode) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF14071B))) {
            PartyRoomBackgroundLayer(
                roomTheme = encodedPartyTheme,
                videoParty = partySubMode != "voice",
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Row: Rules icon + Close X
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x55180A26),
                        border = BorderStroke(0.7.dp, Color(0x44FFFFFF)),
                        modifier = Modifier.clickable { showPartyRulesDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = "Party Rules", tint = Color(0xFFFDE68A), modifier = Modifier.size(14.dp))
                            Text("Rules", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(
                        onClick = handleSafeBack,
                        modifier = Modifier.testTag("go_live_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Party Setup", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }

                // Scrollable Setup Card + Live Seat Preview
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Clean Translucent Top Setup Card (Cover + Title X/100 + Party Tags)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0x8A1A0E26),
                        border = BorderStroke(0.8.dp, Color(0x33FFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF2D1642))
                                        .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(14.dp))
                                        .clickable { showPartyCoverSheet = true }
                                        .testTag("go_live_change_cover_box")
                                ) {
                                    val previewModel = remember(coverUri) {
                                        resolveLalaImageModel(coverUri?.takeIf { it.isNotBlank() })
                                    }
                                    if (previewModel != null) {
                                        AsyncImage(
                                            model = previewModel,
                                            contentDescription = "Room Cover",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Brush.linearGradient(listOf(Color(0xFF5B21B6), Color(0xFF9333EA)))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.AddPhotoAlternate,
                                                contentDescription = "Add Required Cover",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color(0xCC8B5CF6))
                                            .padding(vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (coverUri.isNullOrBlank()) "Cover" else "Change",
                                            fontSize = 10.sp,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    TextField(
                                        value = title,
                                        onValueChange = { if (it.length <= 100) title = it },
                                        placeholder = {
                                            Text("Enter party room title (11-100 chars)", fontSize = 13.5.sp, color = Color.White.copy(alpha = 0.6f))
                                        },
                                        maxLines = 2,
                                        textStyle = LocalTextStyle.current.copy(fontSize = 14.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold),
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = Color.Transparent,
                                            unfocusedContainerColor = Color.Transparent,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            cursorColor = Color(0xFFEC72F8)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("go_live_title_input")
                                    )
                                    Text(
                                        text = "${title.length}/100",
                                        fontSize = 11.sp,
                                        color = if (title.length in 11..100) Color(0xFFD8B4FE) else Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }

                            HorizontalDivider(color = Color(0x22FFFFFF))

                            Text(
                                text = "Choose your party tag:",
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                fontWeight = FontWeight.Medium
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PartyRoomCatalogs.partyTags) { tag ->
                                    val active = category == tag
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (active) Brush.horizontalGradient(listOf(Color(0xFFEC72F8), Color(0xFFA87BFF)))
                                                else Brush.horizontalGradient(listOf(Color(0x26FFFFFF), Color(0x26FFFFFF)))
                                            )
                                            .clickable { category = tag }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .testTag("party_tag_${tag.replace(" ", "_").lowercase()}")
                                    ) {
                                        Text(
                                            text = tag,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live Seat Preview directly on selected background
                    PartySetupSeatPreviewGrid(
                        hostName = profile?.displayName ?: "Host",
                        hostAvatarUri = profile?.avatarUri ?: coverUri,
                        seatMode = partySubMode,
                        seatCount = seatCount,
                        videoSeatCount = videoSeatCount,
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    GoLiveReadinessChecklistCard(
                        readiness = readiness,
                        warningMessage = readinessWarning,
                        onVerifyFace = onOpenFaceVerification,
                        onUploadProfilePhoto = onOpenEditProfile,
                        onUploadCoverPhoto = { showPartyCoverSheet = true }
                    )
                }

                // Bottom Controls: Share + Seat Count + Gallery / Start Party / More + Party|Live Switcher
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Share + Seat Mode Quick Controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(42.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clickable { showPartyInviteSheet = true }
                                .testTag("party_setup_share_btn")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x38FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share party", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Text("Share", fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.88f))
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clickable { showPartySeatModeSheet = true }
                                .testTag("party_setup_seats_btn")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x38FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (partySubMode) {
                                        "video" -> Icons.Default.Videocam
                                        "voice_video" -> Icons.Default.Duo
                                        else -> Icons.Default.EventSeat
                                    },
                                    contentDescription = "Seat mode",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text("$seatCount", fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.88f), fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!readiness.canGoLive) {
                        GoLiveReadinessChecklistCard(
                            readiness = readiness,
                            warningMessage = readinessWarning,
                            onVerifyFace = onOpenFaceVerification,
                            onUploadProfilePhoto = onOpenEditProfile,
                            onUploadCoverPhoto = { showPartyCoverSheet = true }
                        )
                    }
                    if (!liveStartError.isNullOrBlank()) {
                        LiveStartErrorBanner(
                            error = liveStartError,
                            onDismiss = onDismissLiveStartError
                        )
                    }

                    // Primary Row: Background Gallery + Start Party Gradient Pill + More/Beauty
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x38FFFFFF))
                                .clickable { showPartyBackgroundSheet = true }
                                .testTag("party_setup_bg_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Select party background", tint = Color.White, modifier = Modifier.size(22.dp))
                        }

                        val remainingSteps = (readiness.requiredCount - readiness.completedCount).coerceAtLeast(0)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(25.dp))
                                .background(
                                    if (isStartingLive) {
                                        Brush.horizontalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9)))
                                    } else {
                                        Brush.horizontalGradient(listOf(Color(0xFFEC72F8), Color(0xFFA87BFF)))
                                    }
                                )
                                .clickable(enabled = !isStartingLive) {
                                    if (!readiness.canGoLive) {
                                        readinessWarning = readiness.blockingMessage
                                        when {
                                            readiness.faceVerificationRequired && !readiness.hasFaceVerification -> onOpenFaceVerification()
                                            readiness.profileAndCoverRequired && !readiness.hasProfilePhoto -> onOpenEditProfile()
                                            readiness.effectiveCoverRequired && !readiness.hasCoverPhoto -> showPartyCoverSheet = true
                                        }
                                        return@clickable
                                    }
                                    val needsCameraForParty = partySubMode == "video" || partySubMode == "voice_video"
                                    val audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    val cameraGranted = !needsCameraForParty ||
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    hasAudioPerm = audioGranted
                                    if (needsCameraForParty) hasCameraPerm = cameraGranted
                                    if (!audioGranted || !cameraGranted) {
                                        val req = buildList {
                                            if (!audioGranted) add(Manifest.permission.RECORD_AUDIO)
                                            if (!cameraGranted) add(Manifest.permission.CAMERA)
                                        }
                                        readinessWarning = if (needsCameraForParty) {
                                            "Camera and microphone permissions are required to start Video Party."
                                        } else {
                                            "Microphone permission is required to start Audio Live."
                                        }
                                        permLauncher.launch(req.toTypedArray())
                                        return@clickable
                                    }
                                    val cleanTitle = title.trim().ifEmpty { "${profile?.displayName ?: "Lala"}'s $category Party" }
                                    onLaunchConfigured(
                                        LiveLaunchConfig(
                                            title = cleanTitle.take(100),
                                            category = category,
                                            language = "English",
                                            roomType = "voice_party",
                                            seatCount = seatCount,
                                            privateRoom = privateRoom,
                                            coverUri = coverUri,
                                            coverMode = coverMode,
                                            allowAudienceGifts = allowAudienceGifts,
                                            invisibleSpectators = invisibleSpectators,
                                            micApprovalRequired = micApprovalRequired,
                                            micRequestScope = micRequestScope,
                                            roomIntro = roomIntro.trim().ifBlank { null },
                                            roomPassword = roomPassword.trim().ifBlank { null },
                                            videoParty = partySubMode == "video" || partySubMode == "voice_video",
                                            roomTheme = encodedPartyTheme,
                                            streamQuality = streamQuality
                                        )
                                    )
                                }
                                .testTag("go_live_start_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isStartingLive) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.2.dp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Starting Party...",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            } else {
                                Text(
                                    text = if (!readiness.canGoLive) {
                                        if (!readiness.hasCoverPhoto) "Select Cover Photo" else "Complete $remainingSteps Step(s)"
                                    } else {
                                        "Start party"
                                    },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x38FFFFFF))
                                .clickable {
                                    if (partySubMode != "voice") showBeautyStudioSheet = true else showMoreSheet = true
                                }
                                .testTag("go_live_more_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (partySubMode != "voice") Icons.Default.AutoFixHigh else Icons.Default.Tune,
                                contentDescription = "Party Settings",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Bottom Party | Live Switcher
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(true to "Party", false to "Live").forEach { (partyFlag, label) ->
                            val active = isPartyMode == partyFlag
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { isPartyMode = partyFlag }
                                    .testTag(if (partyFlag) "mode_switch_party" else "mode_switch_live")
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 15.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.55f)
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(if (active) Color(0xFFEC72F8) else Color.Transparent)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showPartyRulesDialog) {
            PartyRulesAgreementDialog(
                onAgreed = {
                    partyRulesPrefs.edit().putBoolean("party_rules_accepted", true).apply()
                    showPartyRulesDialog = false
                },
                onDismiss = { showPartyRulesDialog = false }
            )
        }

        if (showPartyCoverSheet) {
            ChangeRoomCoverSheet(
                currentCoverUri = coverUri ?: profile?.avatarUri,
                dailyUploadsUsed = uploadsUsed,
                onPickNewCover = { picked ->
                    onUploadCoverPhoto(picked) { savedUrl ->
                        coverUri = savedUrl
                        uploadsUsed = (uploadsUsed + 1).coerceAtMost(3)
                    }
                },
                onDismiss = { showPartyCoverSheet = false }
            )
        }

        if (showPartyBackgroundSheet) {
            SelectPartyBackgroundSheet(
                selectedBgKey = selectedBgKey,
                customBackgroundUrl = customBgUrl,
                onSelectPreset = { presetId ->
                    selectedBgKey = presetId
                    customBgUrl = null
                },
                onUploadCustomBackground = { uri ->
                    customBgUrl = uri.toString()
                    selectedBgKey = "custom"
                    onUploadPartyBackground(uri) { uploadedUrl ->
                        customBgUrl = uploadedUrl
                    }
                },
                onDismiss = { showPartyBackgroundSheet = false }
            )
        }

        if (showPartySeatModeSheet) {
            PartySeatModeSheet(
                currentMode = partySubMode,
                currentSeatCount = seatCount,
                currentVideoSeats = videoSeatCount,
                onConfirm = { mode, total, vidCount ->
                    partySubMode = mode
                    seatCount = total
                    videoSeatCount = vidCount
                },
                onDismiss = { showPartySeatModeSheet = false }
            )
        }

        if (showPartyInviteSheet) {
            PartyInviteFriendsSheet(
                friends = friendsList,
                onInvite = onInviteFriend,
                onDismiss = { showPartyInviteSheet = false }
            )
        }

        if (showMoreSheet) {
            PreLiveMoreSheet(
                allowAudienceGifts = allowAudienceGifts,
                invisibleSpectators = invisibleSpectators,
                publicChatOpen = publicChatOpen,
                roomPassword = roomPassword,
                roomIntro = roomIntro,
                micApprovalRequired = micApprovalRequired,
                micRequestScope = micRequestScope,
                onToggleAudienceGifts = { allowAudienceGifts = it },
                onToggleInvisibleSpectators = { invisibleSpectators = it },
                onTogglePublicChat = { publicChatOpen = it },
                onSavePassword = { roomPassword = it },
                onSaveIntro = { roomIntro = it },
                onSaveSpeechSettings = { req, scope ->
                    micApprovalRequired = req
                    micRequestScope = scope
                },
                onScheduleEvent = onScheduleEvent,
                onDismiss = { showMoreSheet = false }
            )
        }

        if (showBeautyStudioSheet) {
            ZegoBeautyStudioSheet(
                settings = beautySettings,
                isZegoConfigured = zegoState.isConfigured,
                effectsEnvReady = zegoState.effectsEnvReady,
                onUpdateSettings = onUpdateBeautySettings,
                onDismiss = { showBeautyStudioSheet = false }
            )
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E0B1A))) {
        // Backdrop: Bright, crystal-clear real ZEGOCLOUD GPU Camera Preview (no heavy dark purple haze)
        if ((!isPartyMode || partySubMode == "video") && hasCameraPerm) {
            if (zegoState.isConfigured) {
                ZegoLocalPreviewSurface(
                    onBindView = { view -> onBindZegoPreLivePreview(view, useFrontCamera) },
                    onUnbindView = { view -> onStopZegoPreLivePreview(view) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LiveCameraSurface(useFrontCamera = useFrontCamera, modifier = Modifier.fillMaxSize())
            }
            // Light edge vignette only so text remains legible while face stays bright & clear
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0x44000000),
                                0.25f to Color.Transparent,
                                0.68f to Color.Transparent,
                                1.0f to Color(0xAA000000)
                            )
                        )
                    )
            )
        } else {
            LalaCosmicStageBackdrop(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Close + Frosted Cover & Title Card (Screenshot 1)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if ((!isPartyMode || partySubMode == "video") && !hasCameraPerm) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0x88000000),
                                modifier = Modifier.clickable {
                                    permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text("Enable Camera", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                }
                            }
                        } else if (!isPartyMode || partySubMode == "video") {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x44000000))
                                    .clickable {
                                        val nextFront = !useFrontCamera
                                        useFrontCamera = nextFront
                                        if (zegoState.isConfigured) {
                                            onSwitchZegoCamera(nextFront)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Cameraswitch, contentDescription = "Flip Camera", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0x44000000))
                                .clickable { showMoreSheet = true }
                                .testTag("go_live_more_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MoreHoriz, contentDescription = "More live options", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0x44000000))
                                .clickable(onClick = handleSafeBack)
                                .testTag("go_live_close_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Go Live", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Frosted Translucent Glass Cover + Title Card (Screenshot 1)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0x66000000),
                    border = BorderStroke(0.6.dp, Color(0x33FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Square Cover Photo + Purple "Change" Pill
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF2B2240))
                                .clickable { showCoverPolicyScreen = true }
                                .testTag("go_live_change_cover_box")
                        ) {
                            val previewImg = coverUri?.takeIf { it.isNotBlank() }
                            val decodedPreview = remember(previewImg) { resolveLalaImageModel(previewImg) }
                            if (decodedPreview != null) {
                                AsyncImage(
                                    model = decodedPreview,
                                    contentDescription = "Stream Cover",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(listOf(Color(0xFF5B21B6), Color(0xFF9333EA)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.AddPhotoAlternate,
                                        contentDescription = "Change Cover",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color(0xE68B5CF6))
                                    .padding(vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (coverUri.isNullOrBlank()) "Cover" else "Change",
                                    fontSize = 10.5.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        // Right Editable Room Title + 0/30 Counter
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(74.dp)
                        ) {
                            TextField(
                                value = title,
                                onValueChange = { if (it.length <= 30) title = it },
                                placeholder = {
                                    Text(
                                        "Add a live title...",
                                        fontSize = 15.sp,
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    fontSize = 15.5.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                ),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    cursorColor = Color(0xFFE879F9)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.CenterStart)
                                    .testTag("go_live_title_input")
                            )
                            Text(
                                text = "${title.length}/30",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 4.dp, bottom = 2.dp)
                            )
                        }
                    }
                }

                // Readiness Gate Card when cover photo or admin requirement is incomplete
                if (!readiness.canGoLive) {
                    GoLiveReadinessChecklistCard(
                        readiness = readiness,
                        warningMessage = readinessWarning,
                        onVerifyFace = onOpenFaceVerification,
                        onUploadProfilePhoto = onOpenEditProfile,
                        onUploadCoverPhoto = { showCoverPolicyScreen = true }
                    )
                }
                if (!liveStartError.isNullOrBlank()) {
                    LiveStartErrorBanner(
                        error = liveStartError,
                        onDismiss = onDismissLiveStartError
                    )
                }
            }

            // Bottom Overlay: Share & Fans Club -> Big Purple-Pink "Live" Pill + Beauty Wand -> Party | Live Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Share & Fans Club quick action icons (Screenshot 1)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Join my live stream on LALA LIVE!")
                                }
                                runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Live")) }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(23.dp))
                        Text("Share", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenRanking)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.FavoriteBorder, contentDescription = "Fans Club", tint = Color.White, modifier = Modifier.size(23.dp))
                        Text("Fans Club", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }

                // Primary CTA Row: Centered Big Purple-Pink Pill ("Live") + Right Round Beauty Wand Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Spacer(Modifier.size(48.dp))

                    val remainingSteps = (readiness.requiredCount - readiness.completedCount).coerceAtLeast(0)
                    val ctaLabel = when {
                        !readiness.canGoLive && !readiness.hasCoverPhoto -> "Select Cover Photo"
                        !readiness.canGoLive -> "Complete $remainingSteps Step${if (remainingSteps == 1) "" else "s"}"
                        isPartyMode -> "Start party"
                        else -> "Live"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (isStartingLive) {
                                    Brush.horizontalGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9)))
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFF067FF), Color(0xFFB57BFF), Color(0xFF9E6BFF))
                                    )
                                }
                            )
                            .clickable(enabled = !isStartingLive) {
                                if (!readiness.canGoLive) {
                                    readinessWarning = readiness.blockingMessage
                                    when {
                                        readiness.faceVerificationRequired && !readiness.hasFaceVerification -> onOpenFaceVerification()
                                        readiness.profileAndCoverRequired && !readiness.hasProfilePhoto -> onOpenEditProfile()
                                        readiness.effectiveCoverRequired && !readiness.hasCoverPhoto -> showCoverPolicyScreen = true
                                    }
                                    return@clickable
                                }
                                val needsCamera = !isPartyMode || partySubMode == "video"
                                val audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                val cameraGranted = !needsCamera ||
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                hasAudioPerm = audioGranted
                                if (needsCamera) hasCameraPerm = cameraGranted
                                if (!audioGranted || !cameraGranted) {
                                    val req = buildList {
                                        if (!audioGranted) add(Manifest.permission.RECORD_AUDIO)
                                        if (!cameraGranted) add(Manifest.permission.CAMERA)
                                    }
                                    readinessWarning = if (needsCamera) {
                                        "Camera and microphone permissions are required to start Video Live."
                                    } else {
                                        "Microphone permission is required to start Audio Live."
                                    }
                                    permLauncher.launch(req.toTypedArray())
                                    return@clickable
                                }
                                val finalTitle = title.trim().ifEmpty {
                                    if (isPartyMode) "$category Party Lounge" else "$category Live"
                                }
                                onLaunchConfigured(
                                    LiveLaunchConfig(
                                        title = finalTitle,
                                        category = category,
                                        language = "English",
                                        roomType = if (isPartyMode) "voice_party" else "video",
                                        seatCount = if (isPartyMode) seatCount else 0,
                                        privateRoom = privateRoom,
                                        coverUri = coverUri,
                                        coverMode = coverMode,
                                        allowAudienceGifts = allowAudienceGifts,
                                        invisibleSpectators = invisibleSpectators,
                                        micApprovalRequired = micApprovalRequired,
                                        micRequestScope = micRequestScope,
                                        roomIntro = roomIntro.trim().ifBlank { null },
                                        roomPassword = roomPassword.trim().ifBlank { null },
                                        videoParty = isPartyMode && partySubMode == "video",
                                        roomTheme = roomTheme,
                                        streamQuality = streamQuality
                                    )
                                )
                            }
                            .testTag("go_live_start_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isStartingLive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = Color.White
                                )
                                Text(
                                    text = "Starting Live...",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        } else {
                            Text(
                                text = ctaLabel,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }

                    // Right Round Beauty Wand Button (Screenshot 1)
                    val beautyActive = beautySettings.toEffectiveParams().active
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (beautyActive) Color(0xAA8B5CF6) else Color(0x66000000))
                            .border(
                                width = if (beautyActive) 1.2.dp else 0.7.dp,
                                color = if (beautyActive) Color(0xFFE879F9) else Color(0x55FFFFFF),
                                shape = CircleShape
                            )
                            .clickable { showBeautyStudioSheet = true }
                            .testTag("go_live_beauty_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AutoFixHigh,
                            contentDescription = "Beauty Filters",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Bottom Party | Live Switcher with Short Pink Underline Pill (Screenshot 1)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(true to "Party", false to "Live").forEach { (partyFlag, label) ->
                        val active = isPartyMode == partyFlag
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { isPartyMode = partyFlag }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag(if (partyFlag) "mode_switch_party" else "mode_switch_live")
                        ) {
                            Text(
                                text = label,
                                fontSize = if (active) 17.sp else 16.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.65f)
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Color(0xFFEC4899) else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        PreLiveMoreSheet(
            allowAudienceGifts = allowAudienceGifts,
            invisibleSpectators = invisibleSpectators,
            publicChatOpen = publicChatOpen,
            roomPassword = roomPassword,
            roomIntro = roomIntro,
            micApprovalRequired = micApprovalRequired,
            micRequestScope = micRequestScope,
            onToggleAudienceGifts = { allowAudienceGifts = it },
            onToggleInvisibleSpectators = { invisibleSpectators = it },
            onTogglePublicChat = { publicChatOpen = it },
            onSavePassword = { roomPassword = it },
            onSaveIntro = { roomIntro = it },
            onSaveSpeechSettings = { req, scope ->
                micApprovalRequired = req
                micRequestScope = scope
            },
            onScheduleEvent = onScheduleEvent,
            onDismiss = { showMoreSheet = false }
        )
    }

    if (showBeautyStudioSheet) {
        ZegoBeautyStudioSheet(
            settings = beautySettings,
            isZegoConfigured = zegoState.isConfigured,
            effectsEnvReady = zegoState.effectsEnvReady,
            onUpdateSettings = onUpdateBeautySettings,
            onDismiss = { showBeautyStudioSheet = false }
        )
    }
}

@Composable
private fun GoLiveReadinessChecklistCard(
    readiness: GoLiveReadinessResult,
    warningMessage: String?,
    onVerifyFace: () -> Unit,
    onUploadProfilePhoto: () -> Unit,
    onUploadCoverPhoto: () -> Unit
) {
    // When Admin has turned all pre-live gates OFF, start Live directly with a clean stage UI
    if (readiness.requiredCount == 0) return

    if (readiness.canGoLive) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xAA0C2E26),
            border = BorderStroke(1.dp, Color(0xAA34D399)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("go_live_readiness_verified_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = "Ready to Go Live",
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(18.dp)
                )
                val readySummary = buildList {
                    if (readiness.faceVerificationRequired) add("Face Verified")
                    if (readiness.profileAndCoverRequired) {
                        add("Profile Photo")
                        add("Live Cover Ready")
                    }
                }.joinToString(" • ")
                Text(
                    text = readySummary.ifBlank { "Ready to Go Live" },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD1FAE5)
                )
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xD920083F),
        border = BorderStroke(1.2.dp, Color(0xCCFF8A65)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("go_live_readiness_checklist_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Go Live Locked",
                        tint = LalaLuxuryColors.GoldBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Required Before Going Live",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = LalaLuxuryColors.GoldBright
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0x44FF7A7A)
                ) {
                    Text(
                        text = "${readiness.completedCount}/${readiness.requiredCount} Done",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD6D6),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (!warningMessage.isNullOrBlank()) {
                Text(
                    text = warningMessage,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = Color(0xFFFFB4B4),
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (readiness.faceVerificationRequired) {
                GoLiveRequirementRow(
                    title = "Face Verification",
                    subtitle = if (readiness.hasFaceVerification) "Blue Tick verified" else "Verify your face to unlock live",
                    completed = readiness.hasFaceVerification,
                    actionLabel = "Verify",
                    actionTag = "go_live_req_face_btn",
                    onAction = onVerifyFace
                )
            }
            if (readiness.profileAndCoverRequired) {
                GoLiveRequirementRow(
                    title = "Profile Photo",
                    subtitle = if (readiness.hasProfilePhoto) "Profile avatar uploaded" else "Upload a clear profile photo",
                    completed = readiness.hasProfilePhoto,
                    actionLabel = "Add Photo",
                    actionTag = "go_live_req_avatar_btn",
                    onAction = onUploadProfilePhoto
                )
            }
            if (readiness.effectiveCoverRequired) {
                GoLiveRequirementRow(
                    title = "Live Cover Photo",
                    subtitle = if (readiness.hasCoverPhoto) "Live cover photo set" else "Upload or select a cover photo before going live",
                    completed = readiness.hasCoverPhoto,
                    actionLabel = "Select Cover",
                    actionTag = "go_live_req_cover_btn",
                    onAction = onUploadCoverPhoto
                )
            }
        }
    }
}

@Composable
private fun LiveStartErrorBanner(
    error: String,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xE63B0A1A),
        border = BorderStroke(1.dp, Color(0xCCFB7185)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("go_live_error_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = "Live start error",
                tint = Color(0xFFFDA4AF),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = error,
                fontSize = 12.sp,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Dismiss error",
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun GoLiveRequirementRow(
    title: String,
    subtitle: String,
    completed: Boolean,
    actionLabel: String,
    actionTag: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (completed) Color(0x3310B981) else Color(0x33FFFFFF))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (completed) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = if (completed) "$title completed" else "$title required",
            tint = if (completed) Color(0xFF34D399) else Color(0xFFFFB74D),
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = if (completed) Color(0xFFA7F3D0) else Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (completed) {
            Text(
                text = "Done",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF34D399)
            )
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LalaLuxuryColors.GoldBright,
                modifier = Modifier
                    .clickable(onClick = onAction)
                    .testTag(actionTag)
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF210742),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

// --- MODULE 12: PARTY LIVE & VIDEO LIVE ROOM SCREEN (All Poppo Overlays, Seats, PK & Tools) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveRoomScreen(
    currentUid: String,
    room: LiveRoom,
    messages: List<LiveRoomMessage>,
    seats: List<LiveRoomSeat>,
    activeViewers: List<LiveRoomViewer> = emptyList(),
    effectiveCoins: Long,
    otherLiveRooms: List<LiveRoom> = emptyList(),
    giftCatalog: List<GiftCenterItem> = SocialEconomyCatalogs.defaultGiftCatalog,
    latestGiftEffect: GiftAnimationEvent? = null,
    isSendingGift: Boolean = false,
    onEnqueueRoomGiftAnimation: (GiftAnimationEvent) -> Unit = {},
    onClearGiftEffect: () -> Unit = {},
    onSendChat: (String) -> Unit,
    onSendSticker: (LiveStickerItem) -> Unit = {},
    onRollDice: () -> Unit = {},
    onSendGift: (GiftCatalogItem, Int) -> Unit,
    onSendEconomyGift: ((GiftCenterItem, Int) -> Unit)? = null,
    onStartPkBattle: (opponentUid: String, opponentName: String, opponentAvatar: String?, durationSeconds: Int) -> Unit = { _, _, _, _ -> },
    onEndPkBattle: () -> Unit = {},
    onBoostPkFlower: () -> Unit = {},
    onActivateGuardian: (tier: String) -> Unit = {},
    onSeatAction: (LiveRoomSeat, String) -> Unit,
    onRequestMic: () -> Unit = {},
    onApproveMicRequest: (String) -> Unit = {},
    onRejectMicRequest: (String) -> Unit = {},
    onAssignUserToSeat: (PublicProfile) -> Unit = {},
    onToggleModerator: (String) -> Unit = {},
    onResizeSeats: (Int) -> Unit = {},
    onUpdateRoomSetting: (Map<String, Any?>, String) -> Unit = { _, _ -> },
    friendsList: List<PublicProfile> = emptyList(),
    networkQuality: NetworkQualityLevel = NetworkQualityLevel.EXCELLENT,
    seatInvitations: List<SeatInvitation> = emptyList(),
    customBadgeUrls: Map<String, String> = emptyMap(),
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    onBindZegoLocal: (TextureView) -> Unit = {},
    onUnbindZegoLocal: (TextureView) -> Unit = {},
    onBindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    onUnbindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    onZegoCameraToggle: (Boolean) -> Unit = {},
    onZegoSwitchCamera: (Boolean) -> Unit = {},
    onZegoMicMute: (Boolean) -> Unit = {},
    onRespondSeatInvitation: (SeatInvitation, Boolean) -> Unit = { _, _ -> },
    onMinimize: (cameraEnabled: Boolean, micMuted: Boolean, useFrontCamera: Boolean, elapsedSeconds: Int) -> Unit = { _, _, _, _ -> },
    onInviteFriend: (PublicProfile) -> Unit = {},
    onOpenFeatureRoute: (String) -> Unit = {},
    musicState: LiveMusicUiState = LiveMusicUiState(),
    onPickLocalMusicUris: (List<Uri>) -> Unit = {},
    onSearchOnlineMusic: (String) -> Unit = {},
    onPlayOnlineMusicTrack: (LiveMusicTrack) -> Unit = {},
    onEnqueueOnlineMusicTrack: (LiveMusicTrack) -> Unit = {},
    onPlayMusicQueueIndex: (Int) -> Unit = {},
    onRemoveMusicFromQueue: (String) -> Unit = {},
    onToggleMusicPlayPause: () -> Unit = {},
    onPrevMusic: () -> Unit = {},
    onNextMusic: () -> Unit = {},
    onMusicVolumeChange: (Int) -> Unit = {},
    onMicVolumeChange: (Int) -> Unit = {},
    onCloseMusicBar: () -> Unit = {},
    onMuteUserInRoom: (targetUid: String, targetName: String, mute: Boolean) -> Unit = { _, _, _ -> },
    onKickUserFromRoom: (targetUid: String, targetName: String) -> Unit = { _, _ -> },
    onRoomPlayVolumeChange: (Int) -> Unit = {},
    onSpeakerRouteToggle: (Boolean) -> Unit = {},
    onAudioEnhancementsChange: (Boolean, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onVoiceReverbChange: (String) -> Unit = {},
    onVideoQualityChange: (String) -> Unit = {},
    onAudioQualityChange: (String) -> Unit = {},
    onDeleteRoomMessage: (messageId: String) -> Unit = {},
    onUpdateRoomAnnouncement: (String) -> Unit = {},
    onBlockUserInRoom: (targetUid: String, targetName: String) -> Unit = { _, _ -> },
    connectivityState: ConnectivityUiState = ConnectivityUiState(),
    onUpdateBeautySettings: (ZegoBeautySettings) -> Unit = {},
    onAutoStreamQualityChange: (Boolean) -> Unit = {},
    onReconnectLiveNow: () -> Unit = {},
    unreadMessagesCount: Int = 0,
    onClearRoomChat: () -> Unit = {},
    onUploadPartyBackground: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onSendGiftToTarget: ((gift: GiftCenterItem, quantity: Int, targetUid: String, targetName: String) -> Unit)? = null,
    pkInvitations: List<PkInvitation> = emptyList(),
    activeRandomPkSearchId: String? = null,
    activePkBattle: PkBattleDoc? = null,
    pkBattleHistory: List<PkBattleDoc> = emptyList(),
    pkWinnerAnnouncement: PkBattleResultAnnouncement? = null,
    defaultPkDurationSeconds: Int = 300,
    followedUids: Set<String> = emptySet(),
    onInitiateRandomPk: (durationSeconds: Int) -> Unit = {},
    onCancelRandomPk: () -> Unit = {},
    onSendPkInvite: (targetRoom: LiveRoom, mode: String, durationSeconds: Int) -> Unit = { _, _, _ -> },
    onSendPkInviteById: (targetIdQuery: String, mode: String, durationSeconds: Int) -> Unit = { _, _, _ -> },
    onCancelPkInvite: (invitationId: String) -> Unit = {},
    onRespondPkInvite: (PkInvitation, Boolean) -> Unit = { _, _ -> },
    onMutePkOpponentAudio: (Boolean) -> Unit = {},
    onPkTimerExpired: () -> Unit = {},
    onDismissPkWinnerAnnouncement: () -> Unit = {},
    onToggleFollowUser: (PublicProfile) -> Unit = {},
    onOpenDirectChatWithUser: (PublicProfile) -> Unit = {},
    roomModeration: RoomModerationProps = RoomModerationProps(),
    giftStatusBanner: String? = null,
    onReportRoom: () -> Unit,
    onEndOrLeave: (durationSeconds: Int) -> Unit
) {
    val brand = LocalLalaBrand.current
    val context = LocalContext.current
    val isHost = room.hostUid == currentUid
    val roomRoles = roomModeration.roomRoles
    val roomBans = roomModeration.roomBans
    val myActiveRoomBan = roomModeration.myActiveRoomBan
    val myRoomRole = remember(room.hostUid, room.moderatorUids, currentUid, roomRoles) {
        RoomPermissionEngine.resolveRole(room, currentUid, roomRoles)
    }
    val myRoomPermissions = remember(room.hostUid, room.moderatorUids, currentUid, roomRoles) {
        RoomPermissionEngine.resolvePermissions(room, currentUid, roomRoles)
    }
    val isRoomStaffOrOwner = myRoomRole == RoomRole.OWNER || myRoomRole == RoomRole.ADMIN || myRoomRole == RoomRole.MODERATOR
    val isPartyRoom = room.roomType == "voice_party"
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    val serverPkEndsAtMillis = remember(
        activePkBattle?.endsAtMillis,
        room.pkEndsAtMillis,
        room.pkStartedAtMillis,
        room.pkDurationSeconds
    ) {
        when {
            (activePkBattle?.endsAtMillis ?: 0L) > 0L -> activePkBattle!!.endsAtMillis
            room.pkEndsAtMillis > 0L -> room.pkEndsAtMillis
            room.pkStartedAtMillis > 0L -> room.pkStartedAtMillis + room.pkDurationSeconds.coerceAtLeast(60) * 1000L
            else -> 0L
        }
    }
    var pkRemainingSeconds by remember(room.pkActive, room.pkBattleId, serverPkEndsAtMillis) {
        mutableIntStateOf(
            if (room.pkActive && serverPkEndsAtMillis > 0L) {
                ((serverPkEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
            } else {
                room.pkDurationSeconds.coerceAtLeast(60)
            }
        )
    }
    var pkNowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var chatFilter by remember { mutableStateOf("All") }
    var showChatInputBar by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    var useFrontCamera by remember { mutableStateOf(true) }
    var cameraEnabled by remember { mutableStateOf(true) }
    var opponentAudioMuted by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var showExitOrMinimizeDialog by remember { mutableStateOf(false) }
    var confirmEndLiveArmed by remember { mutableStateOf(false) }
    var showBeautyStudioSheet by remember { mutableStateOf(false) }
    var showTelemetrySheet by remember { mutableStateOf(false) }
    var showMusicStudioSheet by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var announcementDraft by remember(room.announcementText) { mutableStateOf(room.announcementText.orEmpty()) }
    var selectedMessageForMod by remember { mutableStateOf<LiveRoomMessage?>(null) }
    var activeEntryEffect by remember { mutableStateOf<LiveRoomEntryEffectEvent?>(null) }
    var lastEntryEffectMsgId by remember(room.id) { mutableStateOf<String?>(null) }
    var heartBurstCounter by remember { mutableIntStateOf(0) }
    var roomEndedNotified by remember(room.id) { mutableStateOf(false) }

    // Trigger synchronized Live Room Entry Effect (Admin-uploaded Entrance Effects + 3D Vehicles + VIP Ribbons)
    LaunchedEffect(room.id) {
        val selfProfile = friendsList.firstOrNull { it.userId == currentUid }
        val selfEntryId = selfProfile?.equippedEntryEffectId?.takeIf { it.isNotBlank() }
        val selfEntryUrl = selfProfile?.equippedEntryEffectUrl?.takeIf { it.isNotBlank() }
        if (selfProfile != null && (selfEntryId != null || selfEntryUrl != null)) {
            activeEntryEffect = LiveRoomEntryEffectEvent(
                id = "self_enter_${room.id}_${currentUid}",
                userName = selfProfile.displayName.ifBlank { "Creator" },
                userAvatarUri = selfProfile.avatarUri,
                userLevel = maxOf(selfProfile.userLevel, selfProfile.wealthLevel).coerceAtLeast(1),
                vipTier = selfProfile.vipTier,
                frameId = selfProfile.equippedFrameId,
                entryEffectId = selfEntryId,
                userId = currentUid,
                userLalaId = selfProfile.lalaId,
                frameAssetUrl = selfProfile.equippedFrameUrl,
                entryAssetUrl = selfEntryUrl
            )
        }
    }

    LaunchedEffect(messages.size) {
        val latestJoin = messages.lastOrNull { it.type == "join" }
        if (latestJoin != null && latestJoin.id != lastEntryEffectMsgId) {
            lastEntryEffectMsgId = latestJoin.id
            val joinProfile = friendsList.firstOrNull { it.userId == latestJoin.senderUid }
            val joinLevel = (latestJoin.senderLevel ?: joinProfile?.wealthLevel ?: 1)
                .coerceIn(0, com.example.data.level.MAX_CONFIGURABLE_LEVEL)
            val resolvedEntryId = latestJoin.entryEffectId?.takeIf { it.isNotBlank() }
                ?: joinProfile?.equippedEntryEffectId?.takeIf { it.isNotBlank() }
            val resolvedEntryUrl = joinProfile?.equippedEntryEffectUrl?.takeIf { it.isNotBlank() }
            val resolvedFrameId = latestJoin.senderFrameId?.takeIf { it.isNotBlank() }
                ?: joinProfile?.equippedFrameId?.takeIf { it.isNotBlank() }
            if (joinLevel >= 1 || resolvedEntryId != null || resolvedEntryUrl != null || latestJoin.senderVipTier > 0 || resolvedFrameId != null) {
                activeEntryEffect = LiveRoomEntryEffectEvent(
                    id = latestJoin.id,
                    userName = latestJoin.senderName,
                    userAvatarUri = latestJoin.senderAvatarUri ?: joinProfile?.avatarUri,
                    userLevel = joinLevel,
                    vipTier = latestJoin.senderVipTier,
                    frameId = resolvedFrameId,
                    entryEffectId = resolvedEntryId,
                    userId = latestJoin.senderUid,
                    userLalaId = joinProfile?.lalaId.orEmpty(),
                    frameAssetUrl = joinProfile?.equippedFrameUrl,
                    entryAssetUrl = resolvedEntryUrl
                )
            }
        }
    }

    // Real-time ROOM_ENDED / permanent closure detection for viewers and moderation-terminated hosts
    val isPermanentlyClosed = !room.status.equals("live", ignoreCase = true) || room.endedAtMillis > 0L
    val hasRoomEndedSignal = isPermanentlyClosed ||
        (!isHost && messages.any { it.stickerCode == LiveRoomLifecycleEngine.ROOM_ENDED_EVENT_PREFIX })
    LaunchedEffect(hasRoomEndedSignal) {
        if (hasRoomEndedSignal && !roomEndedNotified) {
            roomEndedNotified = true
            delay(if (isHost) 300L else 900L)
            onEndOrLeave(elapsedSeconds)
        }
    }

    // Real-time Kick Out & Active Timed/Lifetime Ban ejection for viewers
    val isKickedOut = !isHost && currentUid in room.kickedUids
    val isActivelyBannedNow = !isHost && myActiveRoomBan != null && myActiveRoomBan.isActiveAt(System.currentTimeMillis())
    LaunchedEffect(isKickedOut, isActivelyBannedNow) {
        if ((isKickedOut || isActivelyBannedNow) && !roomEndedNotified) {
            roomEndedNotified = true
            onEndOrLeave(elapsedSeconds)
        }
    }

    // Modal sheets
    var showGiftSheet by remember { mutableStateOf(false) }
    var showEmojiSheet by remember { mutableStateOf(false) }
    var showHostToolsSheet by remember { mutableStateOf(false) }
    var showPartyToolsSheet by remember { mutableStateOf(false) }
    var showRolesAndBansSheet by remember { mutableStateOf(false) }
    var banDialogTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showPartySeatModeSheet by remember { mutableStateOf(false) }
    var showPartyBgSheet by remember { mutableStateOf(false) }
    var showPartyInviteSheet by remember { mutableStateOf(false) }
    var showClosePartyConfirm by remember { mutableStateOf(false) }
    var showAudioStudioSheet by remember { mutableStateOf(false) }
    var showMicSheet by remember { mutableStateOf(false) }
    var showGuardianSheet by remember { mutableStateOf(false) }
    var showAudienceSheet by remember { mutableStateOf(false) }
    var showPkSheet by remember { mutableStateOf(false) }
    var selectedSeat by remember { mutableStateOf<LiveRoomSeat?>(null) }
    var inspectedUserProfile by remember { mutableStateOf<Tuple4User?>(null) }
    var clearedMessageIds by remember(room.id) { mutableStateOf<Set<String>>(emptySet()) }

    // Password lock check for Key rooms
    val needsPassword = !isHost && !room.roomPassword.isNullOrBlank()
    var passwordUnlocked by remember(room.id) { mutableStateOf(!needsPassword) }
    var enteredPassword by remember(room.id) { mutableStateOf("") }
    var passwordError by remember(room.id) { mutableStateOf(false) }

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val avPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val prevAudio = hasAudioPerm
        val prevCamera = hasCameraPerm
        hasAudioPerm = granted[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        hasCameraPerm = granted[Manifest.permission.CAMERA]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        if ((hasAudioPerm && !prevAudio) || (hasCameraPerm && !prevCamera)) {
            onReconnectLiveNow()
        }
    }

    LaunchedEffect(room.id, isHost) {
        if (isHost) {
            val needsCamera = room.roomType == "video" || room.videoParty
            val needed = buildList {
                if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
                if (needsCamera && !hasCameraPerm) add(Manifest.permission.CAMERA)
            }
            if (needed.isNotEmpty()) {
                avPermissionLauncher.launch(needed.toTypedArray())
            }
        }
    }

    LaunchedEffect(room.id) {
        while (true) {
            delay(1000L)
            elapsedSeconds++
            pkNowTickMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(room.pkActive, room.id, room.pkBattleId, serverPkEndsAtMillis) {
        if (room.pkActive && serverPkEndsAtMillis > 0L) {
            var expirationTriggered = false
            while (true) {
                val rem = ((serverPkEndsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
                pkRemainingSeconds = rem
                if (rem <= 0) {
                    if (!expirationTriggered) {
                        expirationTriggered = true
                        onPkTimerExpired()
                    }
                    break
                }
                delay(500L)
            }
        }
    }

    LaunchedEffect(pkWinnerAnnouncement?.battleId) {
        if (pkWinnerAnnouncement != null) {
            delay(8_000L)
            onDismissPkWinnerAnnouncement()
        }
    }

    // Real-time room-wide gift animation observer: uses initial-snapshot baseline (clock-skew immune!)
    // so BOTH Host, Receiver, and every Viewer always see gift overlays in real time on screen.
    val seenGiftMsgIds = remember(room.id) { mutableSetOf<String>() }
    var giftBaselineCaptured by remember(room.id) { mutableStateOf(false) }
    LaunchedEffect(room.id, messages) {
        val giftMsgs = messages.filter { it.type == "gift" && it.id.isNotBlank() }
        if (!giftBaselineCaptured) {
            // Seed existing historical gifts from the first loaded snapshot so they don't replay on entry,
            // while any gift arriving right after entry triggers immediately regardless of device clock skew.
            if (messages.isNotEmpty()) {
                giftMsgs.forEach { seenGiftMsgIds.add(it.id) }
                giftBaselineCaptured = true
            } else {
                // Empty room on entry -> mark baseline captured immediately so the very first gift animates!
                giftBaselineCaptured = true
            }
            return@LaunchedEffect
        }
        giftMsgs.forEach { msg ->
            if (seenGiftMsgIds.add(msg.id)) {
                val txId = msg.id.removePrefix("gm_").ifBlank { msg.id }
                val catalogMatch = giftCatalog.firstOrNull {
                    it.name.equals(msg.giftName.orEmpty(), ignoreCase = true)
                }
                val resolvedCategory = msg.giftCategory?.ifBlank { null } ?: catalogMatch?.category ?: "Normal"
                onEnqueueRoomGiftAnimation(
                    GiftAnimationEvent(
                        id = txId,
                        senderName = msg.senderName.ifBlank { "Supporter" },
                        receiverName = msg.receiverName?.ifBlank { null } ?: room.hostName,
                        giftName = msg.giftName?.ifBlank { null } ?: catalogMatch?.name ?: "Gift",
                        giftEmoji = msg.giftEmoji?.ifBlank { null } ?: catalogMatch?.emoji ?: "🎁",
                        giftCategory = resolvedCategory,
                        quantity = (msg.giftQuantity ?: 1).coerceAtLeast(1),
                        totalCoins = (msg.giftValue ?: catalogMatch?.coinCost ?: 1).coerceAtLeast(1),
                        animationUrl = catalogMatch?.animationUrl,
                        isAnimated = catalogMatch?.isAnimated == true ||
                            resolvedCategory.equals("Animated", ignoreCase = true) ||
                            resolvedCategory.equals("Luxury", ignoreCase = true) ||
                            resolvedCategory.equals("Royal", ignoreCase = true) ||
                            resolvedCategory.equals("Vehicle", ignoreCase = true),
                        hasSound = catalogMatch?.hasSound == true ||
                            resolvedCategory.equals("Voice", ignoreCase = true) ||
                            !catalogMatch?.soundUrl.isNullOrBlank(),
                        soundUrl = catalogMatch?.soundUrl
                    )
                )
            }
        }
    }

    // Automatic clean exit if network stays disconnected for > 12s while inside a room
    val isNetworkOffline = !connectivityState.isConnected
    LaunchedEffect(isNetworkOffline, room.id) {
        if (isNetworkOffline) {
            delay(12_000L)
            onEndOrLeave(elapsedSeconds)
        }
    }

    BackHandler {
        if (isHost) {
            showExitOrMinimizeDialog = true
        } else {
            onEndOrLeave(elapsedSeconds)
        }
    }

    if (!passwordUnlocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF150B2E), Color(0xFF090512)))),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A1033),
                border = BorderStroke(1.dp, brand.gold),
                modifier = Modifier.padding(24.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🔒 Key Room", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Enter the password set by ${room.hostName} to join.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFD6CBEF))
                    OutlinedTextField(
                        value = enteredPassword,
                        onValueChange = { enteredPassword = it; passwordError = false },
                        label = { Text("Room Password") },
                        singleLine = true,
                        isError = passwordError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (passwordError) {
                        Text("Incorrect password. Please try again.", color = brand.rose, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onEndOrLeave(0) }, modifier = Modifier.weight(1f)) { Text("Leave") }
                        Button(
                            onClick = {
                                if (enteredPassword.trim() == room.roomPassword?.trim()) passwordUnlocked = true else passwordError = true
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Unlock") }
                    }
                }
            }
        }
        return
    }

    val roomBackdropColors = when (room.roomTheme) {
        "Royal Champagne" -> listOf(Color(0xFF332008), Color(0xFF1D1107), Color(0xFF0D0704))
        "Neon Violet Club" -> listOf(Color(0xFF3A0F78), Color(0xFF1D0745), Color(0xFF0C0322))
        "Aurora Galaxy" -> listOf(Color(0xFF0A2444), Color(0xFF160B42), Color(0xFF08041B))
        "Midnight Emerald" -> listOf(Color(0xFF073125), Color(0xFF0B1C2E), Color(0xFF050B16))
        else -> listOf(Color(0xFF2D0A63), Color(0xFF17063A), Color(0xFF0B031F))
    }

    val hostSeat = seats.firstOrNull { it.seatNumber == 1 }
    val mySeat = seats.firstOrNull { it.occupantUid == currentUid }
    // When a viewer joins an audio seat or is accepted into a 4-person video call, request missing
    // RECORD_AUDIO / CAMERA permissions immediately so ZEGOCLOUD begins publishing without delay.
    LaunchedEffect(mySeat?.id, mySeat?.videoEnabled, isHost) {
        if (!isHost && mySeat != null) {
            val needsCamera = mySeat.videoEnabled && (room.roomType == "video" || room.videoParty)
            val missing = buildList {
                if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
                if (needsCamera && !hasCameraPerm) add(Manifest.permission.CAMERA)
            }
            if (missing.isNotEmpty()) {
                avPermissionLauncher.launch(missing.toTypedArray())
            }
        }
    }
    val activeBubblePreset = remember(room.textBubbleStyle) {
        LalaCatalogs.textBubblePresets.firstOrNull { it.id == room.textBubbleStyle } ?: LalaCatalogs.textBubblePresets.first()
    }
    val filteredMessages = remember(messages, chatFilter, clearedMessageIds, room.chatClearedAtMillis) {
        val clearedCutoff = room.chatClearedAtMillis
        val visible = messages.filter { msg ->
            if (msg.id in clearedMessageIds) return@filter false
            if (clearedCutoff > 0L) {
                val msgTime = msg.createdAt?.toDate()?.time
                if (msgTime != null && msgTime < clearedCutoff) return@filter false
            }
            true
        }
        when (chatFilter) {
            "Room" -> visible.filter { it.type in listOf("system", "join", "gift", "megaphone") }
            "Chat" -> visible.filter { it.type in listOf("chat", "sticker", "dice") }
            else -> visible
        }
    }
    val cleanHostId = remember(room.hostLalaId) {
        room.hostLalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }
    }
    val decodedPartyTheme = remember(room.roomTheme, room.videoParty) {
        PartyRoomConfigCodec.decode(room.roomTheme, room.videoParty)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(roomBackdropColors))
    ) {
        // Party Room HD Photo / Custom Gallery Background OR Cosmic Concert Stage for PK
        if (isPartyRoom) {
            PartyRoomBackgroundLayer(
                roomTheme = room.roomTheme,
                videoParty = room.videoParty,
                modifier = Modifier.fillMaxSize()
            )
        } else if (room.pkActive) {
            LalaCosmicStageBackdrop(
                baseColors = roomBackdropColors,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Full-screen Video Live Stage Backdrop (when Video Live and not in split PK)
        if (!isPartyRoom && !room.pkActive) {
            val primaryRemoteStream = zegoState.primaryRemoteVideoStream
            if (isHost) {
                if (cameraEnabled) {
                    if (zegoState.isConfigured) {
                        ZegoLocalPreviewSurface(
                            onBindView = onBindZegoLocal,
                            onUnbindView = onUnbindZegoLocal,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LiveCameraSurface(useFrontCamera = useFrontCamera, modifier = Modifier.fillMaxSize())
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFF141830), Color(0xFF0A0D1D)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.VideocamOff, contentDescription = "Camera paused", tint = Color(0xFF94A3B8), modifier = Modifier.size(44.dp))
                            Text("Camera Paused • Audio Still Live", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            } else if (zegoState.isConfigured && primaryRemoteStream != null) {
                ZegoRemoteVideoSurface(
                    streamId = primaryRemoteStream.streamId,
                    onBindRemoteView = onBindZegoRemote,
                    onUnbindRemoteView = onUnbindZegoRemote,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!room.coverUri.isNullOrBlank()) {
                AsyncImage(
                    model = resolveLalaImageModel(room.coverUri),
                    contentDescription = room.hostName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x52080915),
                                Color.Transparent,
                                Color.Transparent,
                                Color(0x88080915)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // --- TOP HUD ROW 1: Host Profile Pill (opens Profile Card) + Viewer Count (0-based) + Close ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0x66000000),
                        border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                        modifier = Modifier
                            .clickable {
                                inspectedUserProfile = Tuple4User(
                                    uid = room.hostUid,
                                    name = room.hostName,
                                    numericId = cleanHostId,
                                    avatarUri = room.coverUri,
                                    country = room.hostCountry,
                                    seat = hostSeat
                                )
                            }
                            .testTag("live_host_profile_pill")
                    ) {
                        val hostProfile = remember(friendsList, room.hostUid) {
                            friendsList.firstOrNull { it.userId == room.hostUid }
                        }
                        val hostLiveAvatar = hostProfile?.avatarUri?.takeIf { it.isNotBlank() } ?: room.coverUri
                        val hostFrameId = hostProfile?.equippedFrameId?.takeIf { it.isNotBlank() }
                        Row(
                            modifier = Modifier.padding(start = 3.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hostFrameId != null) {
                                FramedUserAvatar(
                                    avatarUri = hostLiveAvatar,
                                    displayName = room.hostName,
                                    frameId = hostFrameId,
                                    frameAssetUrl = hostProfile.equippedFrameUrl,
                                    size = 32.dp,
                                    userLevel = hostProfile.wealthLevel,
                                    vipTier = hostProfile.vipTier
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        .padding(1.dp)
                                ) {
                                    ProfileThumbCircle(hostLiveAvatar, room.hostName, 32.dp)
                                }
                            }
                            Spacer(Modifier.width(7.dp))
                            Column(modifier = Modifier.widthIn(max = 112.dp)) {
                                Text(
                                    text = if (isPartyRoom) room.title.ifBlank { room.hostName } else room.hostName,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isPartyRoom) "ID:$cleanHostId" else "💎 ${room.pointsEarned}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPartyRoom) Color.White.copy(alpha = 0.8f) else Color(0xFFF9A8D4)
                                )
                            }
                            if (!isPartyRoom) {
                                Spacer(Modifier.width(6.dp))
                                val hostFollowed = room.hostUid in followedUids
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                if (hostFollowed) listOf(Color(0xFF9CA3AF), Color(0xFF6B7280))
                                                else listOf(Color(0xFFFF6B9D), Color(0xFFEC4899))
                                            )
                                        )
                                        .clickable {
                                            if (isHost) {
                                                showGuardianSheet = true
                                            } else {
                                                val matchedHost = friendsList.firstOrNull { it.userId == room.hostUid }
                                                    ?: PublicProfile(
                                                        userId = room.hostUid,
                                                        displayName = room.hostName,
                                                        lalaId = cleanHostId,
                                                        avatarUri = room.coverUri,
                                                        countryName = room.hostCountry
                                                    )
                                                onToggleFollowUser(matchedHost)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (hostFollowed) Icons.Default.Check else Icons.Rounded.Favorite,
                                        contentDescription = if (isHost) "Fans Club" else "Follow Host",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isPartyRoom) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient))
                                .border(0.8.dp, Color(0xFFFFF8D6), CircleShape)
                                .clickable { showGuardianSheet = true }
                                .testTag("live_guardian_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            LalaCrownArtwork(modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Exact 0-Based Viewer Count Chip (Host NOT counted) + Share + Minimize + Close
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x66000000),
                        border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                        modifier = Modifier
                            .clickable { showAudienceSheet = true }
                            .testTag("live_audience_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val activeGuestCount = seats.count { !it.occupantUid.isNullOrBlank() && it.occupantUid != room.hostUid }
                            val displayViewerCount = maxOf(
                                activeViewers.size,
                                room.viewerCount.coerceAtLeast(0),
                                activeGuestCount,
                                if (!isHost) 1 else 0
                            )
                            Icon(Icons.Default.Person, contentDescription = "Viewers", tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(
                                text = "$displayViewerCount",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Close Button (X) — Minimize/PiP lives cleanly inside the bottom ≡ menu
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x55000000))
                            .border(0.7.dp, Color(0x38FFFFFF), CircleShape)
                            .clickable { showExitOrMinimizeDialog = true }
                            .testTag("live_room_exit_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "End or Leave Live", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // --- TOP HUD ROW 2 (CLEAN STATUS BAR): Hour Ranking + Live Signal Telemetry ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudMiniChip(
                    text = if (room.pointsEarned > 0L) "🪙 Hour • ${room.pointsEarned}" else "🪙 Hour",
                    bg = Color(0x73000000)
                ) { onOpenFeatureRoute("ranking") }
                if (zegoState.isConfigured) {
                    LiveNetworkTelemetryChip(
                        connectivity = connectivityState,
                        zegoState = zegoState,
                        networkQuality = networkQuality,
                        onClick = { showTelemetrySheet = true }
                    )
                }
                if (isRecording) {
                    HudMiniChip(text = "● REC", bg = Color(0xCCDC2626)) { isRecording = false }
                }
            }

            // Actionable Mic / Camera permission banner for hosts and seated speakers
            val needsMicNow = (isHost || mySeat != null) && !hasAudioPerm
            val needsCamNow = (isHost || mySeat != null) && (!isPartyRoom || room.videoParty) && !hasCameraPerm
            if (needsMicNow || needsCamNow) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xCC991B1B),
                    border = BorderStroke(0.8.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier
                        .clickable {
                            val req = buildList {
                                if (needsMicNow) add(Manifest.permission.RECORD_AUDIO)
                                if (needsCamNow) add(Manifest.permission.CAMERA)
                            }
                            if (req.isNotEmpty()) avPermissionLauncher.launch(req.toTypedArray())
                        }
                        .testTag("live_enable_av_perm_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.MicOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (needsCamNow && needsMicNow) "Camera & Mic permission off — Tap to Enable"
                            else if (needsCamNow) "Camera permission off — Tap to Enable"
                            else "Mic permission off — Tap to Enable",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Smooth in-room glassmorphic recovery pill (weak signal -> reconnecting -> restored / manual retry)
            LiveStreamReconnectingPill(
                connectivity = connectivityState,
                zegoState = zegoState,
                onRetryNow = onReconnectLiveNow
            )

            // ZegoCloud setup diagnostic banner (shown ONLY for unconfigured/setup issues, never during smooth auto-recovery)
            val zegoSetupNotice = zegoState.configurationNotice?.takeIf { it.isNotBlank() }
                ?: zegoState.lastError?.takeIf {
                    it.isNotBlank() &&
                        !zegoState.isConfigured &&
                        !zegoState.recovery.phase.isRecovering &&
                        zegoState.connectionState != ZegoConnectionState.RECONNECTING &&
                        zegoState.recovery.phase != ZegoRecoveryPhase.NEEDS_MANUAL_RETRY
                }
            if (zegoSetupNotice != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xCC7C2D12),
                    border = BorderStroke(0.8.dp, Color(0xFFFBBF24)),
                    modifier = Modifier
                        .clickable { onReconnectLiveNow() }
                        .testTag("live_zego_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry ZegoCloud", tint = Color(0xFFFDE68A), modifier = Modifier.size(14.dp))
                        Text(
                            text = "$zegoSetupNotice • Tap to Retry",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFEF3C7),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // --- LIVE TICKER RIBBONS ("پٹیاں") ---
            LiveTickerRibbons(room = room, messages = messages)

            // --- INCOMING SEAT INVITATION BANNER (if Host invited this user to a seat) ---
            val myPendingInvite = remember(seatInvitations, currentUid) {
                seatInvitations.firstOrNull { it.targetUid == currentUid && it.status == "pending" }
            }
            myPendingInvite?.let { invite ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xEE1E1B4B),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    modifier = Modifier.fillMaxWidth().testTag("seat_invitation_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${invite.hostName} invited you to Seat #${invite.seatNumber}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Accept to join the mic stage",
                                color = Color(0xFFCBD5E1),
                                fontSize = 10.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { onRespondSeatInvitation(invite, false) }) {
                                Text("Decline", color = Color(0xFFF87171), fontSize = 11.sp)
                            }
                            Button(
                                onClick = { onRespondSeatInvitation(invite, true) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Accept", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // --- INCOMING REAL-TIME PK CHALLENGE BANNER (for Live Host) ---
            val incomingPkInvite = remember(pkInvitations, currentUid, isHost, room.pkActive, pkNowTickMs) {
                if (!isHost || room.pkActive) null
                else pkInvitations.firstOrNull {
                    it.targetUid == currentUid &&
                        it.status == "pending" &&
                        it.fromUid != currentUid &&
                        (it.expiresAtMillis == 0L || it.expiresAtMillis > pkNowTickMs)
                }
            }
            incomingPkInvite?.let { pkInv ->
                IncomingPkInviteBanner(
                    invite = pkInv,
                    onAccept = { onRespondPkInvite(pkInv, true) },
                    onDecline = { onRespondPkInvite(pkInv, false) }
                )
            }

            // --- AUTHORITATIVE PK RESULT BANNER (WIN / LOSE / DRAW) ---
            pkWinnerAnnouncement?.let { result ->
                val accent = when (result.outcome) {
                    PkResultType.WIN -> Color(0xFFFACC15)
                    PkResultType.DRAW -> Color(0xFF38BDF8)
                    PkResultType.LOSE -> Color(0xFFFB7185)
                }
                val title = when (result.outcome) {
                    PkResultType.WIN -> "🏆 PK VICTORY!"
                    PkResultType.DRAW -> "🤝 PK DRAW"
                    PkResultType.LOSE -> "⚔️ PK FINISHED"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xEC161028),
                    border = BorderStroke(1.2.dp, accent),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable { onDismissPkWinnerAnnouncement() }
                        .testTag("pk_winner_announcement_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text(title, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
                            Text(
                                text = "Winner: ${result.winnerName} • Score ${result.myScore} - ${result.opponentScore} vs ${result.opponentName}",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Dismiss PK result",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // --- STAGE AREA: PK Split-Screen OR Party Multi-Seat Grid OR Full-Screen Video Spacer ---
            if (room.pkActive) {
                PkSplitBattleStage(
                    room = room,
                    isHost = isHost,
                    useFrontCamera = useFrontCamera,
                    pkRemainingSeconds = pkRemainingSeconds,
                    hostMicMuted = hostSeat?.muted == true,
                    opponentAudioMuted = opponentAudioMuted,
                    onToggleHostMic = {
                        hostSeat?.let {
                            onSeatAction(it, "mute")
                            onZegoMicMute(!it.muted)
                        }
                    },
                    onToggleOpponentAudio = {
                        opponentAudioMuted = !opponentAudioMuted
                        onMutePkOpponentAudio(opponentAudioMuted)
                    },
                    onBoostFlower = { showGiftSheet = true },
                    onOpenGiftSheet = { showGiftSheet = true },
                    onOpponentClick = {
                        val oppUid = room.pkOpponentUid.orEmpty()
                        if (oppUid.isNotBlank()) {
                            val oppProfile = friendsList.firstOrNull { it.userId == oppUid }
                            inspectedUserProfile = Tuple4User(
                                uid = oppUid,
                                name = room.pkOpponentName ?: oppProfile?.displayName ?: "PK Opponent",
                                numericId = oppProfile?.lalaId.orEmpty(),
                                avatarUri = room.pkOpponentAvatar ?: oppProfile?.avatarUri,
                                country = oppProfile?.countryName ?: "Global",
                                seat = null
                            )
                        }
                    },
                    zegoState = zegoState,
                    onBindZegoLocal = onBindZegoLocal,
                    onUnbindZegoLocal = onUnbindZegoLocal,
                    onBindZegoRemote = onBindZegoRemote,
                    onUnbindZegoRemote = onUnbindZegoRemote
                )
            } else if (isPartyRoom) {
                PartyMultiSeatStage(
                    room = room,
                    seats = seats,
                    currentUid = currentUid,
                    useFrontCamera = useFrontCamera,
                    onSeatClick = { selectedSeat = it },
                    knownProfiles = friendsList,
                    zegoState = zegoState,
                    onBindZegoLocal = onBindZegoLocal,
                    onUnbindZegoLocal = onUnbindZegoLocal,
                    onBindZegoRemote = onBindZegoRemote,
                    onUnbindZegoRemote = onUnbindZegoRemote
                )
            } else {
                // Video Live: Clean unobstructed host camera (Cam/Flip/Mic moved into ≡ menu) + guest call rail
                val activeVideoGuests = remember(seats, room.hostUid) {
                    VideoCallSeatPolicy.activeGuestSeats(room, seats)
                        .take(VideoCallSeatPolicy.MAX_VIDEO_GUESTS)
                }
                Box(
                    modifier = Modifier
                        .weight(1.75f)
                        .fillMaxWidth()
                ) {
                    if (activeVideoGuests.isNotEmpty()) {
                        FourPersonVideoCallGuestRail(
                            room = room,
                            guestSeats = activeVideoGuests,
                            currentUid = currentUid,
                            isHost = isHost,
                            hasCameraPerm = hasCameraPerm,
                            zegoState = zegoState,
                            onBindZegoLocal = onBindZegoLocal,
                            onUnbindZegoLocal = onUnbindZegoLocal,
                            onBindZegoRemote = onBindZegoRemote,
                            onUnbindZegoRemote = onUnbindZegoRemote,
                            onFlipSelfCamera = {
                                useFrontCamera = !useFrontCamera
                                onZegoSwitchCamera(useFrontCamera)
                            },
                            onSeatAction = onSeatAction,
                            onSeatClick = { selectedSeat = it },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp)
                        )
                    }
                }
            }

            // Real-time Host Call / Mic Request Banner with 1-tap Accept & Reject
            if (isHost && room.micRequests.isNotEmpty()) {
                val latestReq = room.micRequests.last()
                val latestName = latestReq.substringAfter(":", latestReq).ifBlank { "Viewer" }
                val pendingCount = room.micRequests.size
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE6201048),
                    border = BorderStroke(1.dp, LalaLuxuryColors.GoldBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showMicSheet = true }
                        .testTag("host_pending_call_request_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isPartyRoom) Icons.Default.Mic else Icons.Default.VideoCall,
                            contentDescription = "Pending call request",
                            tint = LalaLuxuryColors.GoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$latestName wants to join ${if (isPartyRoom) "mic seat" else "video call"}",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pendingCount > 1) {
                                Text(
                                    text = "+${pendingCount - 1} more pending • Tap to review all",
                                    color = LalaLuxuryColors.GoldBright,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0x33EF4444),
                            modifier = Modifier
                                .clickable { onRejectMicRequest(latestReq) }
                                .testTag("banner_reject_call_req")
                        ) {
                            Text(
                                text = "Reject",
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF10B981),
                            modifier = Modifier
                                .clickable { onApproveMicRequest(latestReq) }
                                .testTag("banner_accept_call_req")
                        ) {
                            Text(
                                text = "Accept",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Collapsible Room Announcement: hidden into tiny 📢 icon button when empty or collapsed
            val hasAnnouncementText = !room.announcementText.isNullOrBlank()
            var announcementExpanded by remember(room.id, hasAnnouncementText) { mutableStateOf(hasAnnouncementText) }
            if (hasAnnouncementText || isHost) {
                if (hasAnnouncementText && announcementExpanded) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x99250A54),
                        border = BorderStroke(0.9.dp, Brush.horizontalGradient(listOf(LalaLuxuryColors.GoldBright, Color(0xAAC89CFF)))),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isHost) showAnnouncementDialog = true else announcementExpanded = false
                            }
                            .testTag("live_room_announcement_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Campaign,
                                contentDescription = "Announcement",
                                tint = LalaLuxuryColors.GoldBright,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = room.announcementText.orEmpty(),
                                color = Color.White.copy(alpha = 0.96f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Hide announcement",
                                tint = LalaLuxuryColors.GoldBright.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { announcementExpanded = false }
                                    .testTag("live_room_announcement_collapse")
                            )
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x88250A54),
                            border = BorderStroke(0.8.dp, LalaLuxuryColors.GoldBright.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .size(28.dp)
                                .clickable {
                                    if (hasAnnouncementText) announcementExpanded = true
                                    else if (isHost) showAnnouncementDialog = true
                                }
                                .testTag("live_room_announcement_pill")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = if (hasAnnouncementText) "Show announcement" else "Pin announcement",
                                    tint = LalaLuxuryColors.GoldBright,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Floating Mini Music Player Bar (when music is active/queued)
            if (musicState.playerVisible && musicState.currentTrack != null) {
                FloatingMiniMusicBar(
                    musicState = musicState,
                    onTogglePlayPause = onToggleMusicPlayPause,
                    onNext = onNextMusic,
                    onOpenStudio = { showMusicStudioSheet = true },
                    onClose = onCloseMusicBar
                )
            }

            LiveRoomChatAndBottomBar(
                room = room,
                currentUid = currentUid,
                isHost = isHost,
                isPartyRoom = isPartyRoom,
                isRoomStaffOrOwner = isRoomStaffOrOwner,
                cleanHostId = cleanHostId,
                roomRoles = roomRoles,
                hostSeat = hostSeat,
                mySeat = mySeat,
                seats = seats,
                friendsList = friendsList,
                customBadgeUrls = customBadgeUrls,
                activeBubblePreset = activeBubblePreset,
                filteredMessages = filteredMessages,
                chatFilter = chatFilter,
                showChatInputBar = showChatInputBar,
                chatInput = chatInput,
                unreadMessagesCount = unreadMessagesCount,
                onChatFilterChange = { chatFilter = it },
                onToggleChatInputBar = { showChatInputBar = !showChatInputBar },
                onChatInputChange = { chatInput = it },
                onSendChat = { text ->
                    onSendChat(text)
                    chatInput = ""
                    showChatInputBar = false
                },
                onSelectMessageForMod = { selectedMessageForMod = it },
                onInspectUser = { inspectedUserProfile = it },
                onSeatAction = onSeatAction,
                onZegoMicMute = onZegoMicMute,
                onZegoCameraToggle = onZegoCameraToggle,
                onCameraEnabledChange = { cameraEnabled = it },
                onOpenPartySeatMode = { showPartySeatModeSheet = true },
                onOpenMicSheet = { showMicSheet = true },
                onOpenFeatureRoute = onOpenFeatureRoute,
                onOpenPartyTools = { showPartyToolsSheet = true },
                onOpenHostTools = { showHostToolsSheet = true },
                onOpenEmojiSheet = { showEmojiSheet = true },
                onOpenGiftSheet = { showGiftSheet = true },
                onOpenPkOrBoost = { if (isHost) showPkSheet = true else onBoostPkFlower() }
            )
        }

        // Animated Floating Heart Particle Burst on tap
        if (heartBurstCounter > 0) {
            val floatProgress = remember(heartBurstCounter) { Animatable(0f) }
            LaunchedEffect(heartBurstCounter) {
                floatProgress.snapTo(0f)
                floatProgress.animateTo(1f, animationSpec = tween(950))
            }
            if (floatProgress.value < 0.99f) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF4D94).copy(alpha = 1f - floatProgress.value),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 26.dp, bottom = (90 + (floatProgress.value * 210f)).dp)
                        .size((24 + floatProgress.value * 10f).dp)
                )
            }
        }

        // Synchronized Live Room Entry Effect Overlay
        LiveRoomEntryEffectOverlay(
            event = activeEntryEffect,
            onDismiss = { activeEntryEffect = null },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 116.dp)
        )

        // ROOM_ENDED viewer overlay notice
        if (hasRoomEndedSignal) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xEE181828),
                border = BorderStroke(1.dp, Color(0xFFEF4444)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Live Session Ended", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("The host has concluded this live stream.", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                }
            }
        }

        // Animated Gift Effect Banner Overlay
        AnimatedGiftEffectOverlay(
            event = latestGiftEffect,
            onFinished = onClearGiftEffect,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        )

        // Party Mode Full-Screen Minimize / Exit Overlay
        if (isPartyRoom && showExitOrMinimizeDialog) {
            PartyMinimizeOrExitOverlay(
                onMinimize = {
                    showExitOrMinimizeDialog = false
                    onMinimize(cameraEnabled, mySeat?.muted ?: hostSeat?.muted ?: false, useFrontCamera, elapsedSeconds)
                },
                onExitClick = {
                    showExitOrMinimizeDialog = false
                    if (isHost) {
                        showClosePartyConfirm = true
                    } else {
                        onEndOrLeave(elapsedSeconds)
                    }
                },
                onDismiss = { showExitOrMinimizeDialog = false }
            )
        }
    }

    // --- MUSIC STUDIO SHEET ---
    if (showMusicStudioSheet) {
        LiveMusicStudioSheet(
            musicState = musicState,
            onDismiss = { showMusicStudioSheet = false },
            onPickLocalUris = onPickLocalMusicUris,
            onSearchOnline = onSearchOnlineMusic,
            onPlayOnlineTrack = onPlayOnlineMusicTrack,
            onEnqueueTrack = onEnqueueOnlineMusicTrack,
            onPlayQueueIndex = onPlayMusicQueueIndex,
            onRemoveFromQueue = onRemoveMusicFromQueue,
            onTogglePlayPause = onToggleMusicPlayPause,
            onPrevious = onPrevMusic,
            onNext = onNextMusic,
            onMusicVolumeChange = onMusicVolumeChange,
            onMicVolumeChange = onMicVolumeChange
        )
    }

    // --- HOST ANNOUNCEMENT DIALOG ---
    if (showAnnouncementDialog && isHost) {
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = { Text("Pin Room Announcement", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = announcementDraft,
                    onValueChange = { if (it.length <= 180) announcementDraft = it },
                    placeholder = { Text("Welcome viewers, share schedule or rules...") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateRoomAnnouncement(announcementDraft)
                    showAnnouncementDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel") }
            }
        )
    }

    // --- CHAT MODERATION, ROLES, PERMISSIONS & TIMED/LIFETIME BAN SHEETS ---
    LiveRoomModerationAndRoleSheets(
        room = room,
        currentUid = currentUid,
        isHost = isHost,
        isRoomStaffOrOwner = isRoomStaffOrOwner,
        myRoomRole = myRoomRole,
        myRoomPermissions = myRoomPermissions,
        roomRoles = roomRoles,
        roomBans = roomBans,
        friendsList = friendsList,
        selectedMessageForMod = selectedMessageForMod,
        showRolesAndBansSheet = showRolesAndBansSheet,
        banDialogTarget = banDialogTarget,
        onDismissSelectedMessage = { selectedMessageForMod = null },
        onDismissRolesAndBansSheet = { showRolesAndBansSheet = false },
        onOpenRolesAndBansSheet = { showRolesAndBansSheet = true },
        onRequestBanTarget = { uid, name -> banDialogTarget = uid to name },
        onDismissBanDialog = { banDialogTarget = null },
        onAssignUserToSeat = onAssignUserToSeat,
        onMuteUserInRoom = onMuteUserInRoom,
        onKickUserFromRoom = onKickUserFromRoom,
        onDeleteRoomMessage = onDeleteRoomMessage,
        onBlockUserInRoom = onBlockUserInRoom,
        onReportRoom = onReportRoom,
        onAssignOrUpdateRoomRole = roomModeration.onAssignOrUpdateRoomRole,
        onRemoveRoomRole = roomModeration.onRemoveRoomRole,
        onBanUserInRoom = roomModeration.onBanUserInRoom,
        onUnbanUserInRoom = roomModeration.onUnbanUserInRoom,
        onClearRoomChat = {
            clearedMessageIds = clearedMessageIds + messages.map { it.id }
            onClearRoomChat()
        },
        onUpdateRoomAnnouncement = onUpdateRoomAnnouncement,
        onUpdateRoomSetting = onUpdateRoomSetting
    )

    // --- MODALS & SHEETS ---

    LiveRoomToolsAndPartyModals(
        room = room,
        currentUid = currentUid,
        isHost = isHost,
        isRoomStaffOrOwner = isRoomStaffOrOwner,
        cleanHostId = cleanHostId,
        decodedPartyTheme = decodedPartyTheme,
        seats = seats,
        activeViewers = activeViewers,
        hostSeat = hostSeat,
        mySeat = mySeat,
        messages = messages,
        friendsList = friendsList,
        zegoState = zegoState,
        isRecording = isRecording,
        elapsedSeconds = elapsedSeconds,
        cameraEnabled = cameraEnabled,
        onFlipCamera = {
            useFrontCamera = !useFrontCamera
            onZegoSwitchCamera(useFrontCamera)
        },
        onMinimizeRoom = {
            onMinimize(cameraEnabled, mySeat?.muted ?: hostSeat?.muted ?: false, useFrontCamera, elapsedSeconds)
        },
        showGuardianSheet = showGuardianSheet,
        showMicSheet = showMicSheet,
        showHostToolsSheet = showHostToolsSheet,
        showAudioStudioSheet = showAudioStudioSheet,
        showEmojiSheet = showEmojiSheet,
        showAudienceSheet = showAudienceSheet,
        showPartyToolsSheet = showPartyToolsSheet,
        showPartySeatModeSheet = showPartySeatModeSheet,
        showPartyBgSheet = showPartyBgSheet,
        showPartyInviteSheet = showPartyInviteSheet,
        showClosePartyConfirm = showClosePartyConfirm,
        onDismissGuardianSheet = { showGuardianSheet = false },
        onDismissMicSheet = { showMicSheet = false },
        onDismissHostToolsSheet = { showHostToolsSheet = false },
        onDismissAudioStudioSheet = { showAudioStudioSheet = false },
        onDismissEmojiSheet = { showEmojiSheet = false },
        onDismissAudienceSheet = { showAudienceSheet = false },
        onDismissPartyToolsSheet = { showPartyToolsSheet = false },
        onDismissPartySeatModeSheet = { showPartySeatModeSheet = false },
        onDismissPartyBgSheet = { showPartyBgSheet = false },
        onDismissPartyInviteSheet = { showPartyInviteSheet = false },
        onDismissClosePartyConfirm = { showClosePartyConfirm = false },
        onToggleRecording = { isRecording = !isRecording },
        onCameraEnabledChange = { cameraEnabled = it },
        onInspectUser = { inspectedUserProfile = it },
        onOpenRolesManager = { showRolesAndBansSheet = true },
        onOpenMusicStudio = { showMusicStudioSheet = true },
        onOpenPartySeatMode = { showPartySeatModeSheet = true },
        onOpenPartyBg = { showPartyBgSheet = true },
        onOpenAnnouncementDialog = { showAnnouncementDialog = true },
        onOpenPartyInvite = { showPartyInviteSheet = true },
        onOpenAudioStudio = { showAudioStudioSheet = true },
        onClearRoomChat = {
            clearedMessageIds = clearedMessageIds + messages.map { it.id }
            onClearRoomChat()
        },
        onActivateGuardian = onActivateGuardian,
        onApproveMicRequest = onApproveMicRequest,
        onRejectMicRequest = onRejectMicRequest,
        onRequestMic = onRequestMic,
        onAssignUserToSeat = onAssignUserToSeat,
        onInviteFriend = onInviteFriend,
        onSeatAction = onSeatAction,
        onZegoMicMute = onZegoMicMute,
        onZegoCameraToggle = onZegoCameraToggle,
        onUpdateRoomSetting = onUpdateRoomSetting,
        onResizeSeats = onResizeSeats,
        onToggleModerator = onToggleModerator,
        onOpenFeatureRoute = onOpenFeatureRoute,
        onMicVolumeChange = onMicVolumeChange,
        onRoomPlayVolumeChange = onRoomPlayVolumeChange,
        onSpeakerRouteToggle = onSpeakerRouteToggle,
        onAudioEnhancementsChange = onAudioEnhancementsChange,
        onVoiceReverbChange = onVoiceReverbChange,
        onVideoQualityChange = onVideoQualityChange,
        onAudioQualityChange = onAudioQualityChange,
        onSendSticker = onSendSticker,
        onRollDice = onRollDice,
        onUploadPartyBackground = onUploadPartyBackground,
        onEndOrLeave = onEndOrLeave
    )

    LiveRoomProfilePkAndExitModals(
        currentUid = currentUid,
        room = room,
        isHost = isHost,
        isPartyRoom = isPartyRoom,
        cleanHostId = cleanHostId,
        seats = seats,
        hostSeat = hostSeat,
        mySeat = mySeat,
        effectiveCoins = effectiveCoins,
        giftCatalog = giftCatalog,
        otherLiveRooms = otherLiveRooms,
        friendsList = friendsList,
        pkInvitations = pkInvitations,
        activeRandomPkSearchId = activeRandomPkSearchId,
        defaultPkDurationSeconds = defaultPkDurationSeconds,
        pkBattleHistory = pkBattleHistory,
        followedUids = followedUids,
        zegoState = zegoState,
        connectivityState = connectivityState,
        elapsedSeconds = elapsedSeconds,
        cameraEnabled = cameraEnabled,
        useFrontCamera = useFrontCamera,
        showPkSheet = showPkSheet,
        showBeautyStudioSheet = showBeautyStudioSheet,
        showTelemetrySheet = showTelemetrySheet,
        showExitOrMinimizeDialog = showExitOrMinimizeDialog,
        confirmEndLiveArmed = confirmEndLiveArmed,
        selectedSeat = selectedSeat,
        inspectedUserProfile = inspectedUserProfile,
        showGiftSheet = showGiftSheet,
        isSendingGift = isSendingGift,
        giftStatusBanner = giftStatusBanner,
        onDismissPkSheet = { showPkSheet = false },
        onDismissBeautySheet = { showBeautyStudioSheet = false },
        onDismissTelemetrySheet = { showTelemetrySheet = false },
        onDismissExitDialog = { showExitOrMinimizeDialog = false; confirmEndLiveArmed = false },
        onArmConfirmEndLive = { confirmEndLiveArmed = true },
        onDismissSelectedSeat = { selectedSeat = null },
        onDismissInspectedUser = { inspectedUserProfile = null },
        onInspectUser = { inspectedUserProfile = it },
        onOpenPartyInvite = { showPartyInviteSheet = true },
        onOpenGiftSheet = { showGiftSheet = true },
        onDismissGiftSheet = { showGiftSheet = false },
        onCameraEnabledChange = { cameraEnabled = it },
        onInitiateRandomPk = onInitiateRandomPk,
        onCancelRandomPk = onCancelRandomPk,
        onSendPkInvite = onSendPkInvite,
        onSendPkInviteById = onSendPkInviteById,
        onCancelPkInvite = onCancelPkInvite,
        onEndPkBattle = onEndPkBattle,
        onUpdateBeautySettings = onUpdateBeautySettings,
        onAutoStreamQualityChange = onAutoStreamQualityChange,
        onVideoQualityChange = onVideoQualityChange,
        onReconnectLiveNow = onReconnectLiveNow,
        onMinimize = onMinimize,
        onEndOrLeave = onEndOrLeave,
        onSeatAction = onSeatAction,
        onRequestMic = onRequestMic,
        onZegoMicMute = onZegoMicMute,
        onZegoCameraToggle = onZegoCameraToggle,
        onToggleFollowUser = onToggleFollowUser,
        onKickUserFromRoom = onKickUserFromRoom,
        onReportRoom = onReportRoom,
        onOpenDirectChatWithUser = onOpenDirectChatWithUser,
        onSendGiftToTarget = onSendGiftToTarget,
        onSendEconomyGift = onSendEconomyGift,
        onSendGift = onSendGift,
        onOpenFeatureRoute = onOpenFeatureRoute
    )
}

@Composable
private fun ColumnScope.LiveRoomChatAndBottomBar(
    room: LiveRoom,
    currentUid: String,
    isHost: Boolean,
    isPartyRoom: Boolean,
    isRoomStaffOrOwner: Boolean,
    cleanHostId: String,
    roomRoles: List<RoomRoleAssignment>,
    hostSeat: LiveRoomSeat?,
    mySeat: LiveRoomSeat?,
    seats: List<LiveRoomSeat>,
    friendsList: List<PublicProfile>,
    customBadgeUrls: Map<String, String>,
    activeBubblePreset: TextBubblePreset,
    filteredMessages: List<LiveRoomMessage>,
    chatFilter: String,
    showChatInputBar: Boolean,
    chatInput: String,
    unreadMessagesCount: Int,
    onChatFilterChange: (String) -> Unit,
    onToggleChatInputBar: () -> Unit,
    onChatInputChange: (String) -> Unit,
    onSendChat: (String) -> Unit,
    onSelectMessageForMod: (LiveRoomMessage) -> Unit,
    onInspectUser: (Tuple4User) -> Unit,
    onSeatAction: (LiveRoomSeat, String) -> Unit,
    onZegoMicMute: (Boolean) -> Unit,
    onZegoCameraToggle: (Boolean) -> Unit,
    onCameraEnabledChange: (Boolean) -> Unit,
    onOpenPartySeatMode: () -> Unit,
    onOpenMicSheet: () -> Unit,
    onOpenFeatureRoute: (String) -> Unit,
    onOpenPartyTools: () -> Unit,
    onOpenHostTools: () -> Unit,
    onOpenEmojiSheet: () -> Unit,
    onOpenGiftSheet: () -> Unit,
    onOpenPkOrBoost: () -> Unit
) {
    val chatListState = rememberLazyListState()
    LaunchedEffect(filteredMessages.size) {
        if (filteredMessages.isNotEmpty()) {
            chatListState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LazyColumn(
            state = chatListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(filteredMessages, key = { it.id }) { msg ->
                val msgBubble = remember(msg.bubbleStyle, activeBubblePreset) {
                    LalaCatalogs.textBubblePresets.firstOrNull { it.id == msg.bubbleStyle } ?: activeBubblePreset
                }
                val bgColor = when (msg.type) {
                    "system" -> Color(0x660B2942)
                    "gift" -> Color(0x885E2B07)
                    "megaphone" -> Color(0x884C1D95)
                    "sticker", "dice" -> Color(0x882E1065)
                    else -> Color(msgBubble.bgArgb)
                }
                val borderCol = when (msg.type) {
                    "gift" -> Color(0x99FBBF24)
                    "system" -> Color(0x5538BDF8)
                    else -> Color(msgBubble.borderArgb).copy(alpha = 0.4f)
                }
                val senderRole = RoomPermissionEngine.resolveRole(room, msg.senderUid, roomRoles)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    border = BorderStroke(0.6.dp, borderCol),
                    modifier = Modifier.clickable(enabled = msg.type != "system" && msg.senderUid.isNotBlank()) {
                        if (isRoomStaffOrOwner && msg.senderUid != currentUid) {
                            onSelectMessageForMod(msg)
                        } else {
                            val senderProfile = friendsList.firstOrNull { it.userId == msg.senderUid }
                            val senderSeat = seats.firstOrNull { it.occupantUid == msg.senderUid }
                            onInspectUser(
                                Tuple4User(
                                    uid = msg.senderUid,
                                    name = msg.senderName,
                                    numericId = senderProfile?.lalaId ?: if (msg.senderUid == room.hostUid) cleanHostId else "",
                                    avatarUri = msg.senderAvatarUri ?: senderProfile?.avatarUri,
                                    country = senderProfile?.countryName ?: if (msg.senderUid == room.hostUid) room.hostCountry else "Global",
                                    seat = senderSeat
                                )
                            )
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (msg.type != "system") {
                            val msgSenderProfile = remember(friendsList, msg.senderUid) {
                                friendsList.firstOrNull { it.userId == msg.senderUid }
                            }
                            val senderLvl = (msg.senderLevel ?: 1).coerceIn(1, 100)
                            val virtualCatalog = LocalVirtualItemsCatalog.current
                            val customStoreBadgeUrl = msgSenderProfile?.equippedBadgeUrl?.takeIf { it.isNotBlank() }
                                ?: msgSenderProfile?.equippedBadgeId?.takeIf { it.isNotBlank() }?.let { virtualCatalog[it]?.assetUrl }
                            FramedUserAvatar(
                                avatarUri = msg.senderAvatarUri ?: msgSenderProfile?.avatarUri,
                                displayName = msg.senderName,
                                frameId = msg.senderFrameId ?: msgSenderProfile?.equippedFrameId,
                                frameAssetUrl = msgSenderProfile?.equippedFrameUrl,
                                size = 20.dp,
                                userLevel = senderLvl,
                                vipTier = msg.senderVipTier
                            )
                            CompactLevelBadge(
                                level = senderLvl,
                                customArtworkUrl = customBadgeUrls[senderLvl.toString()]
                            )
                            if (!customStoreBadgeUrl.isNullOrBlank()) {
                                LalaAsyncImage(
                                    model = customStoreBadgeUrl,
                                    contentDescription = "Equipped badge",
                                    contentScale = ContentScale.Fit,
                                    allowRetryOnError = false,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (msg.senderVipTier > 0) {
                                CompactVipTierBadge(vipTier = msg.senderVipTier)
                            }
                            if (senderRole != RoomRole.REGULAR_USER) {
                                RoomRoleBadge(role = senderRole)
                            } else if (msg.senderIsModerator) {
                                RoomRoleBadge(role = RoomRole.MODERATOR)
                            }
                            if (!msg.senderAgencyBadge.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF7C3AED)
                                ) {
                                    Text(
                                        msg.senderAgencyBadge.take(10),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = when (msg.type) {
                                "system" -> msg.text
                                "join" -> "${msg.senderName} entered"
                                else -> "${msg.senderName}: ${msg.text}"
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = when (msg.type) {
                                "system" -> Color(0xFF7DD3FC)
                                "gift" -> Color(0xFFFDE68A)
                                else -> Color.White
                            }
                        )
                    }
                }
            }
        }

        // Compact All / Room / Chat filter strip positioned low right above the "Hi~" bottom bar
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 2.dp, bottom = 1.dp)
                .testTag("live_room_chat_filter_row")
        ) {
            listOf("All", "Room", "Chat").forEach { tab ->
                val active = chatFilter == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (active) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                            else Brush.horizontalGradient(listOf(Color(0x731C083D), Color(0x7314052E)))
                        )
                        .border(
                            width = 0.8.dp,
                            color = if (active) LalaLuxuryColors.GoldBright else Color(0x55C89CFF),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onChatFilterChange(tab) }
                        .padding(horizontal = 10.dp, vertical = 3.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) Color.White else Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    if (showChatInputBar) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = chatInput,
                onValueChange = { if (it.length <= 280) onChatInputChange(it) },
                placeholder = { Text(if (room.moderationLocked && !isHost) "Public chat locked" else "Say something...", fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f)) },
                enabled = !room.moderationLocked || isHost,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, color = Color.White),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = IndigoCta,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    focusedContainerColor = Color(0x88101220),
                    unfocusedContainerColor = Color(0x88101220)
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("live_room_chat_input")
            )
            FilledIconButton(
                onClick = {
                    if (chatInput.isNotBlank()) {
                        onSendChat(chatInput)
                    }
                },
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoCta),
                modifier = Modifier.testTag("live_room_send_chat")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send chat", tint = Color.White)
            }
        }
    }

    if (isPartyRoom) {
        val activeSeatForControl = mySeat ?: if (isHost) hostSeat else null
        val mySeatSupportsVideo = activeSeatForControl != null &&
            PartyRoomConfigCodec.seatSupportsVideo(room, activeSeatForControl.seatNumber)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0x48FFFFFF),
                border = BorderStroke(0.7.dp, Color(0x38FFFFFF)),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clickable(onClick = onToggleChatInputBar)
                    .testTag("live_bar_chat_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = "Chat", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                    Text("Hi~", fontSize = 13.sp, color = Color.White.copy(alpha = 0.88f), fontWeight = FontWeight.Medium)
                }
            }

            if (activeSeatForControl != null) {
                val isMuted = activeSeatForControl.muted
                PartyTranslucentBarButton(
                    icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDesc = if (isMuted) "Unmute microphone" else "Mute microphone",
                    tint = if (isMuted) Color(0xFFFCA5A5) else Color.White,
                    bg = if (isMuted) Color(0x66EF4444) else Color(0x48FFFFFF),
                    testTagName = "live_bar_party_mic_toggle",
                    onClick = {
                        onSeatAction(activeSeatForControl, "mute")
                        onZegoMicMute(!isMuted)
                    }
                )
            }

            if (mySeatSupportsVideo && activeSeatForControl != null) {
                val camOn = activeSeatForControl.videoEnabled
                PartyTranslucentBarButton(
                    icon = if (camOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                    contentDesc = if (camOn) "Turn camera off" else "Turn camera on",
                    tint = if (camOn) Color.White else Color(0xFFFCA5A5),
                    bg = if (camOn) Color(0x55A855F7) else Color(0x48FFFFFF),
                    testTagName = "live_bar_party_cam_toggle",
                    onClick = {
                        val nextCam = !camOn
                        onCameraEnabledChange(nextCam)
                        onZegoCameraToggle(nextCam)
                        onSeatAction(activeSeatForControl, "video")
                    }
                )
            }

            PartyTranslucentBarButton(
                icon = Icons.Default.EventSeat,
                contentDesc = "Seat mode & management",
                badgeCount = if (isHost) room.micRequests.size else 0,
                testTagName = "live_bar_mic_btn",
                onClick = { if (isHost) onOpenPartySeatMode() else onOpenMicSheet() }
            )

            if (isHost) {
                PartyTranslucentBarButton(
                    icon = Icons.Default.Bolt,
                    contentDesc = if (room.videoParty) "Video PK Battle" else "Audio PK Battle",
                    tint = if (room.pkActive) Color(0xFFFDE68A) else Color.White,
                    bg = if (room.pkActive) Color(0x88EC4899) else Color(0x48FFFFFF),
                    testTagName = "live_bar_party_pk_btn",
                    onClick = onOpenPkOrBoost
                )
            }

            PartyTranslucentBarButton(
                icon = Icons.Default.MailOutline,
                contentDesc = "Messages",
                badgeCount = unreadMessagesCount,
                testTagName = "live_bar_messages_btn",
                onClick = { onOpenFeatureRoute("messages") }
            )

            PartyTranslucentBarButton(
                icon = Icons.Default.Menu,
                contentDesc = "Party tools menu",
                testTagName = "live_room_party_controls_btn",
                onClick = onOpenPartyTools
            )

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFEC72F8), Color(0xFFA87BFF))))
                    .border(1.dp, Color(0x88FFFFFF), CircleShape)
                    .clickable(onClick = onOpenGiftSheet)
                    .testTag("live_room_gift_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = "Gift Box", tint = Color.White, modifier = Modifier.size(21.dp))
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0x55000000),
                border = BorderStroke(0.6.dp, Color(0x33FFFFFF)),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clickable(onClick = onToggleChatInputBar)
                    .testTag("live_bar_chat_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hi~",
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            PartyTranslucentBarButton(
                icon = Icons.Default.Link,
                contentDesc = "Guest Call Apply & Invite",
                tint = Color(0xFF38BDF8),
                bg = Color(0x55000000),
                badgeCount = if (isHost) room.micRequests.size else 0,
                testTagName = "live_bar_mic_btn",
                onClick = onOpenMicSheet
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (room.pkActive) Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFFEF4444)))
                        else Brush.linearGradient(listOf(Color(0x55000000), Color(0x55000000)))
                    )
                    .border(
                        width = if (room.pkActive) 1.dp else 0.7.dp,
                        color = if (room.pkActive) Color.White else Color(0x38FFFFFF),
                        shape = CircleShape
                    )
                    .clickable(onClick = onOpenPkOrBoost)
                    .testTag("live_room_pk_toggle"),
                contentAlignment = Alignment.Center
            ) {
                if (room.pkActive && isHost) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = "End PK", tint = Color.White, modifier = Modifier.size(19.dp))
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("P", fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = Color(0xFFEC4899))
                        Text("K", fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF38BDF8))
                    }
                }
            }

            PartyTranslucentBarButton(
                icon = Icons.Default.MailOutline,
                contentDesc = "Messages",
                bg = Color(0x55000000),
                badgeCount = unreadMessagesCount,
                testTagName = "live_bar_messages_btn",
                onClick = { onOpenFeatureRoute("messages") }
            )

            PartyTranslucentBarButton(
                icon = Icons.Default.Menu,
                contentDesc = "Live Tools & Settings",
                bg = Color(0x55000000),
                testTagName = "live_room_party_controls_btn",
                onClick = onOpenHostTools
            )

            PartyTranslucentBarButton(
                icon = Icons.Default.SportsEsports,
                contentDesc = "Games & Stickers",
                tint = Color(0xFFF472B6),
                bg = Color(0x55000000),
                testTagName = "live_bar_emoji_btn",
                onClick = onOpenEmojiSheet
            )

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFEC72F8), Color(0xFFA855F7), Color(0xFF6366F1))))
                    .border(1.dp, Color(0x88FFFFFF), CircleShape)
                    .clickable(onClick = onOpenGiftSheet)
                    .testTag("live_room_gift_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = "Gift Box", tint = Color.White, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
private fun LiveRoomToolsAndPartyModals(
    room: LiveRoom,
    currentUid: String,
    isHost: Boolean,
    isRoomStaffOrOwner: Boolean,
    cleanHostId: String,
    decodedPartyTheme: PartyRoomDecodedTheme,
    seats: List<LiveRoomSeat>,
    activeViewers: List<LiveRoomViewer> = emptyList(),
    hostSeat: LiveRoomSeat?,
    mySeat: LiveRoomSeat?,
    messages: List<LiveRoomMessage>,
    friendsList: List<PublicProfile>,
    zegoState: ZegoSessionUiState,
    isRecording: Boolean,
    elapsedSeconds: Int,
    cameraEnabled: Boolean = true,
    onFlipCamera: () -> Unit = {},
    onMinimizeRoom: () -> Unit = {},
    showGuardianSheet: Boolean,
    showMicSheet: Boolean,
    showHostToolsSheet: Boolean,
    showAudioStudioSheet: Boolean,
    showEmojiSheet: Boolean,
    showAudienceSheet: Boolean,
    showPartyToolsSheet: Boolean,
    showPartySeatModeSheet: Boolean,
    showPartyBgSheet: Boolean,
    showPartyInviteSheet: Boolean,
    showClosePartyConfirm: Boolean,
    onDismissGuardianSheet: () -> Unit,
    onDismissMicSheet: () -> Unit,
    onDismissHostToolsSheet: () -> Unit,
    onDismissAudioStudioSheet: () -> Unit,
    onDismissEmojiSheet: () -> Unit,
    onDismissAudienceSheet: () -> Unit,
    onDismissPartyToolsSheet: () -> Unit,
    onDismissPartySeatModeSheet: () -> Unit,
    onDismissPartyBgSheet: () -> Unit,
    onDismissPartyInviteSheet: () -> Unit,
    onDismissClosePartyConfirm: () -> Unit,
    onToggleRecording: () -> Unit,
    onCameraEnabledChange: (Boolean) -> Unit,
    onInspectUser: (Tuple4User) -> Unit,
    onOpenRolesManager: () -> Unit,
    onOpenMusicStudio: () -> Unit,
    onOpenPartySeatMode: () -> Unit,
    onOpenPartyBg: () -> Unit,
    onOpenAnnouncementDialog: () -> Unit,
    onOpenPartyInvite: () -> Unit,
    onOpenAudioStudio: () -> Unit,
    onClearRoomChat: () -> Unit,
    onActivateGuardian: (String) -> Unit,
    onApproveMicRequest: (String) -> Unit,
    onRejectMicRequest: (String) -> Unit,
    onRequestMic: () -> Unit,
    onAssignUserToSeat: (PublicProfile) -> Unit,
    onInviteFriend: (PublicProfile) -> Unit,
    onSeatAction: (LiveRoomSeat, String) -> Unit,
    onZegoMicMute: (Boolean) -> Unit,
    onZegoCameraToggle: (Boolean) -> Unit,
    onUpdateRoomSetting: (Map<String, Any?>, String) -> Unit,
    onResizeSeats: (Int) -> Unit,
    onToggleModerator: (String) -> Unit,
    onOpenFeatureRoute: (String) -> Unit,
    onMicVolumeChange: (Int) -> Unit,
    onRoomPlayVolumeChange: (Int) -> Unit,
    onSpeakerRouteToggle: (Boolean) -> Unit,
    onAudioEnhancementsChange: (Boolean, Boolean, Boolean) -> Unit,
    onVoiceReverbChange: (String) -> Unit,
    onVideoQualityChange: (String) -> Unit,
    onAudioQualityChange: (String) -> Unit,
    onSendSticker: (LiveStickerItem) -> Unit,
    onRollDice: () -> Unit,
    onUploadPartyBackground: (Uri, (String) -> Unit) -> Unit,
    onEndOrLeave: (Int) -> Unit
) {
    val context = LocalContext.current

    if (showGuardianSheet) {
        GuardianRulesSheet(
            room = room,
            onActivateGuardian = onActivateGuardian,
            onDismiss = onDismissGuardianSheet
        )
    }

    if (showMicSheet) {
        val activeViewerProfiles = remember(seats, messages, friendsList, room.hostUid) {
            val byUid = linkedMapOf<String, PublicProfile>()
            seats.forEach { seat ->
                val occUid = seat.occupantUid
                if (!occUid.isNullOrBlank() && occUid != room.hostUid) {
                    byUid[occUid] = friendsList.firstOrNull { it.userId == occUid }
                        ?: PublicProfile(
                            userId = occUid,
                            displayName = seat.occupantName?.ifBlank { "Guest" } ?: "Guest",
                            avatarUri = seat.avatarUri,
                            userLevel = seat.occupantLevel,
                            vipTier = seat.occupantVipTier
                        )
                }
            }
            messages.filter { it.type != "system" && it.senderUid.isNotBlank() && it.senderUid != room.hostUid }
                .forEach { msg ->
                    if (!byUid.containsKey(msg.senderUid)) {
                        byUid[msg.senderUid] = friendsList.firstOrNull { it.userId == msg.senderUid }
                            ?: PublicProfile(
                                userId = msg.senderUid,
                                displayName = msg.senderName.ifBlank { "Viewer" },
                                avatarUri = msg.senderAvatarUri,
                                userLevel = msg.senderLevel ?: 1,
                                vipTier = msg.senderVipTier
                            )
                    }
                }
            byUid.values.toList()
        }
        LiveGuestCallSheet(
            room = room,
            isHost = isHost,
            currentUid = currentUid,
            seats = seats,
            viewerProfiles = activeViewerProfiles,
            allFriendsProfiles = friendsList,
            onApproveRequest = onApproveMicRequest,
            onRejectRequest = onRejectMicRequest,
            onRequestCall = onRequestMic,
            onInviteToCall = { user ->
                if (isHost) onAssignUserToSeat(user) else onInviteFriend(user)
            },
            onSelectUserProfile = { user ->
                onInspectUser(
                    Tuple4User(
                        uid = user.userId,
                        name = user.displayName,
                        numericId = user.lalaId,
                        avatarUri = user.avatarUri,
                        country = user.countryName ?: "Global",
                        seat = seats.firstOrNull { it.occupantUid == user.userId }
                    )
                )
            },
            onUpdateMicSettings = { approvalReq, scope ->
                onUpdateRoomSetting(
                    mapOf("micApprovalRequired" to approvalReq, "micRequestScope" to scope),
                    "Live call settings saved"
                )
            },
            onDismiss = onDismissMicSheet
        )
    }

    if (showHostToolsSheet) {
        HostToolsGridSheet(
            room = room,
            isHost = isHost,
            isMicMuted = mySeat?.muted == true,
            isVideoEnabled = if (isHost) cameraEnabled else (mySeat?.videoEnabled == true),
            isRecording = isRecording,
            elapsedSeconds = elapsedSeconds,
            audienceProfiles = friendsList,
            onToggleMic = {
                val target = mySeat ?: hostSeat
                if (target != null) {
                    onSeatAction(target, "mute")
                    onZegoMicMute(!target.muted)
                }
            },
            onToggleVideo = {
                if (isHost) {
                    val nextVideo = !cameraEnabled
                    onCameraEnabledChange(nextVideo)
                    onZegoCameraToggle(nextVideo)
                    hostSeat?.let { onSeatAction(it, "video") }
                } else {
                    mySeat?.let {
                        val nextVid = !it.videoEnabled
                        onZegoCameraToggle(nextVid)
                        onSeatAction(it, "video")
                    }
                }
            },
            onToggleRecording = onToggleRecording,
            onSelectTheme = { themeName ->
                onUpdateRoomSetting(mapOf("roomTheme" to themeName), "Room theme: $themeName")
            },
            onSelectTextBubble = { styleId ->
                onUpdateRoomSetting(mapOf("textBubbleStyle" to styleId), "Text bubble updated")
            },
            onResizeSeats = onResizeSeats,
            onToggleModerator = onToggleModerator,
            onUpdateRoomSetting = onUpdateRoomSetting,
            onSetWishTarget = { target ->
                onUpdateRoomSetting(mapOf("wishTarget" to target), "Gift Wish target set to $target")
            },
            onShareRoom = {
                val firstFriend = friendsList.firstOrNull()
                if (firstFriend != null) onInviteFriend(firstFriend)
            },
            onOpenFeatureRoute = onOpenFeatureRoute,
            onOpenRolesManager = onOpenRolesManager,
            onFlipCamera = if (isHost || mySeat != null) onFlipCamera else null,
            onMinimize = onMinimizeRoom,
            onDismiss = onDismissHostToolsSheet
        )
    }

    if (showAudioStudioSheet) {
        val activeMicSeat = mySeat ?: if (isHost) hostSeat else null
        LiveAudioQualityStudioSheet(
            room = room,
            isHost = isHost,
            isMicMuted = activeMicSeat?.muted == true || zegoState.micMuted,
            zegoState = zegoState,
            onToggleMic = {
                if (activeMicSeat != null) {
                    val nextMuted = !activeMicSeat.muted
                    onSeatAction(activeMicSeat, "mute")
                    onZegoMicMute(nextMuted)
                } else {
                    onZegoMicMute(!zegoState.micMuted)
                }
            },
            onMicVolumeChange = onMicVolumeChange,
            onRoomPlayVolumeChange = onRoomPlayVolumeChange,
            onSpeakerRouteToggle = onSpeakerRouteToggle,
            onAudioEnhancementsChange = onAudioEnhancementsChange,
            onVoiceReverbChange = onVoiceReverbChange,
            onVideoQualityChange = onVideoQualityChange,
            onAudioQualityChange = onAudioQualityChange,
            onResizeSeats = onResizeSeats,
            onDismiss = onDismissAudioStudioSheet
        )
    }

    if (showEmojiSheet) {
        RoomEmojiStickerSheet(
            onPickSticker = onSendSticker,
            onRollDice = onRollDice,
            onDismiss = onDismissEmojiSheet
        )
    }

    if (showAudienceSheet) {
        LiveViewersOnlySheet(
            room = room,
            seats = seats,
            activeViewers = activeViewers,
            messages = messages,
            knownProfiles = friendsList,
            onSelectViewer = { viewer ->
                val seatMatch = seats.firstOrNull { it.occupantUid == viewer.userId }
                onInspectUser(
                    Tuple4User(
                        uid = viewer.userId,
                        name = viewer.displayName,
                        numericId = viewer.lalaId,
                        avatarUri = viewer.avatarUri,
                        country = viewer.countryName ?: "Global",
                        seat = seatMatch
                    )
                )
            },
            onInviteFriends = onOpenPartyInvite,
            onDismiss = onDismissAudienceSheet
        )
    }

    if (showPartyToolsSheet) {
        val activePartySeat = mySeat ?: if (isHost) hostSeat else null
        val canTogglePartyCam = activePartySeat != null && PartyRoomConfigCodec.seatSupportsVideo(room, activePartySeat.seatNumber)
        PartyMoreToolsSheet(
            isHost = isHost,
            canOpenRolesManager = isRoomStaffOrOwner,
            showCameraControls = canTogglePartyCam,
            isCameraEnabled = activePartySeat?.videoEnabled == true,
            onToggleCamera = activePartySeat?.let { seat ->
                {
                    val nextCam = !seat.videoEnabled
                    onCameraEnabledChange(nextCam)
                    onZegoCameraToggle(nextCam)
                    onSeatAction(seat, "video")
                }
            },
            onFlipCamera = if (canTogglePartyCam) onFlipCamera else null,
            onMinimize = onMinimizeRoom,
            onOpenRolesManager = onOpenRolesManager,
            onCleanChat = onClearRoomChat,
            onOpenMusic = onOpenMusicStudio,
            onOpenSeatMode = onOpenPartySeatMode,
            onOpenBackground = onOpenPartyBg,
            onOpenNotice = onOpenAnnouncementDialog,
            onInviteFriends = onOpenPartyInvite,
            onOpenAudioStudio = onOpenAudioStudio,
            onShareRoom = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "LALA LIVE")
                    putExtra(Intent.EXTRA_TEXT, "Join ${room.hostName}'s party room \"${room.title}\" (ID:$cleanHostId) on LALA LIVE!")
                }
                runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Party Room")) }
            },
            onDismiss = onDismissPartyToolsSheet
        )
    }

    if (showPartySeatModeSheet && isHost) {
        PartySeatModeSheet(
            currentMode = decodedPartyTheme.seatMode,
            currentSeatCount = room.seatCount.coerceIn(3, 25),
            currentVideoSeats = decodedPartyTheme.videoSeatCount,
            onConfirm = { mode, total, vidCount ->
                val newTheme = PartyRoomConfigCodec.encode(
                    backgroundKey = decodedPartyTheme.backgroundKey,
                    customBackgroundUrl = decodedPartyTheme.customBackgroundUrl,
                    seatMode = mode,
                    videoSeatCount = vidCount
                )
                onUpdateRoomSetting(
                    mapOf("roomTheme" to newTheme, "videoParty" to (mode != "voice")),
                    "Seat mode updated: $total seats"
                )
                onResizeSeats(total)
            },
            onDismiss = onDismissPartySeatModeSheet
        )
    }

    if (showPartyBgSheet && isHost) {
        SelectPartyBackgroundSheet(
            selectedBgKey = decodedPartyTheme.backgroundKey,
            customBackgroundUrl = decodedPartyTheme.customBackgroundUrl,
            onSelectPreset = { presetId ->
                val newTheme = PartyRoomConfigCodec.encode(
                    backgroundKey = presetId,
                    customBackgroundUrl = null,
                    seatMode = decodedPartyTheme.seatMode,
                    videoSeatCount = decodedPartyTheme.videoSeatCount
                )
                onUpdateRoomSetting(mapOf("roomTheme" to newTheme), "Party background updated")
            },
            onUploadCustomBackground = { uri ->
                onUploadPartyBackground(uri) { uploadedUrl ->
                    val newTheme = PartyRoomConfigCodec.encode(
                        backgroundKey = "custom",
                        customBackgroundUrl = uploadedUrl,
                        seatMode = decodedPartyTheme.seatMode,
                        videoSeatCount = decodedPartyTheme.videoSeatCount
                    )
                    onUpdateRoomSetting(mapOf("roomTheme" to newTheme), "Custom background applied")
                }
            },
            onDismiss = onDismissPartyBgSheet
        )
    }

    if (showPartyInviteSheet) {
        PartyInviteFriendsSheet(
            friends = friendsList,
            onInvite = onInviteFriend,
            onDismiss = onDismissPartyInviteSheet
        )
    }

    if (showClosePartyConfirm && isHost) {
        PartyCloseConfirmSheet(
            onCloseParty = {
                onDismissClosePartyConfirm()
                onEndOrLeave(elapsedSeconds)
            },
            onContinue = onDismissClosePartyConfirm
        )
    }
}

@Composable
private fun LiveRoomProfilePkAndExitModals(
    currentUid: String,
    room: LiveRoom,
    isHost: Boolean,
    isPartyRoom: Boolean,
    cleanHostId: String,
    seats: List<LiveRoomSeat>,
    hostSeat: LiveRoomSeat?,
    mySeat: LiveRoomSeat?,
    effectiveCoins: Long,
    giftCatalog: List<GiftCenterItem>,
    otherLiveRooms: List<LiveRoom>,
    friendsList: List<PublicProfile>,
    pkInvitations: List<PkInvitation>,
    activeRandomPkSearchId: String?,
    defaultPkDurationSeconds: Int = 300,
    pkBattleHistory: List<PkBattleDoc> = emptyList(),
    followedUids: Set<String>,
    zegoState: ZegoSessionUiState,
    connectivityState: ConnectivityUiState,
    elapsedSeconds: Int,
    cameraEnabled: Boolean,
    useFrontCamera: Boolean,
    showPkSheet: Boolean,
    showBeautyStudioSheet: Boolean,
    showTelemetrySheet: Boolean,
    showExitOrMinimizeDialog: Boolean,
    confirmEndLiveArmed: Boolean,
    selectedSeat: LiveRoomSeat?,
    inspectedUserProfile: Tuple4User?,
    showGiftSheet: Boolean,
    isSendingGift: Boolean = false,
    giftStatusBanner: String? = null,
    onDismissPkSheet: () -> Unit,
    onDismissBeautySheet: () -> Unit,
    onDismissTelemetrySheet: () -> Unit,
    onDismissExitDialog: () -> Unit,
    onArmConfirmEndLive: () -> Unit,
    onDismissSelectedSeat: () -> Unit,
    onDismissInspectedUser: () -> Unit,
    onInspectUser: (Tuple4User) -> Unit,
    onOpenPartyInvite: () -> Unit,
    onOpenGiftSheet: () -> Unit,
    onDismissGiftSheet: () -> Unit,
    onCameraEnabledChange: (Boolean) -> Unit,
    onInitiateRandomPk: (Int) -> Unit,
    onCancelRandomPk: () -> Unit,
    onSendPkInvite: (LiveRoom, String, Int) -> Unit,
    onSendPkInviteById: (String, String, Int) -> Unit = { _, _, _ -> },
    onCancelPkInvite: (String) -> Unit = {},
    onEndPkBattle: () -> Unit,
    onUpdateBeautySettings: (ZegoBeautySettings) -> Unit,
    onAutoStreamQualityChange: (Boolean) -> Unit,
    onVideoQualityChange: (String) -> Unit,
    onReconnectLiveNow: () -> Unit,
    onMinimize: (Boolean, Boolean, Boolean, Int) -> Unit,
    onEndOrLeave: (Int) -> Unit,
    onSeatAction: (LiveRoomSeat, String) -> Unit,
    onRequestMic: () -> Unit,
    onZegoMicMute: (Boolean) -> Unit,
    onZegoCameraToggle: (Boolean) -> Unit,
    onToggleFollowUser: (PublicProfile) -> Unit,
    onKickUserFromRoom: (String, String) -> Unit,
    onReportRoom: () -> Unit,
    onOpenDirectChatWithUser: (PublicProfile) -> Unit,
    onSendGiftToTarget: ((GiftCenterItem, Int, String, String) -> Unit)?,
    onSendEconomyGift: ((GiftCenterItem, Int) -> Unit)?,
    onSendGift: (GiftCatalogItem, Int) -> Unit,
    onOpenFeatureRoute: (String) -> Unit
) {
    if (showPkSheet) {
        LivePkMatchSheet(
            currentRoom = room,
            otherLiveRooms = otherLiveRooms,
            friendsProfiles = friendsList,
            pkInvitations = pkInvitations,
            activeRandomSearchId = activeRandomPkSearchId,
            onInitiateRandomPk = onInitiateRandomPk,
            onCancelRandomPk = onCancelRandomPk,
            onSendPkInvite = onSendPkInvite,
            onEndPk = onEndPkBattle,
            onInspectHost = { targetRoom ->
                val hostProf = friendsList.firstOrNull { it.userId == targetRoom.hostUid }
                onInspectUser(
                    Tuple4User(
                        uid = targetRoom.hostUid,
                        name = targetRoom.hostName,
                        numericId = targetRoom.hostLalaId.ifBlank { hostProf?.lalaId.orEmpty() },
                        avatarUri = targetRoom.coverUri ?: hostProf?.avatarUri,
                        country = targetRoom.hostCountry.ifBlank { hostProf?.countryName ?: "Global" },
                        seat = null
                    )
                )
            },
            onDismiss = onDismissPkSheet,
            defaultDurationSeconds = defaultPkDurationSeconds,
            pkBattleHistory = pkBattleHistory,
            onSendPkInviteById = onSendPkInviteById,
            onCancelPkInvite = onCancelPkInvite
        )
    }

    if (showBeautyStudioSheet) {
        ZegoBeautyStudioSheet(
            settings = zegoState.beautySettings,
            isZegoConfigured = zegoState.isConfigured,
            effectsEnvReady = zegoState.effectsEnvReady,
            onUpdateSettings = onUpdateBeautySettings,
            onDismiss = onDismissBeautySheet
        )
    }

    if (showTelemetrySheet) {
        LiveNetworkTelemetrySheet(
            connectivity = connectivityState,
            zegoState = zegoState,
            canAdjustVideoQuality = isHost || (mySeat != null && room.videoParty),
            onToggleAutoQuality = onAutoStreamQualityChange,
            onSelectVideoQuality = onVideoQualityChange,
            onReconnectNow = {
                onReconnectLiveNow()
                onDismissTelemetrySheet()
            },
            onDismiss = onDismissTelemetrySheet
        )
    }

    if (!isPartyRoom && showExitOrMinimizeDialog) {
        AlertDialog(
            onDismissRequest = onDismissExitDialog,
            title = {
                Text(if (isHost) "End Live Broadcast?" else "Leave Live Room?")
            },
            text = {
                Text(
                    if (isHost) {
                        "End \"${room.title}\" permanently for all ${room.viewerCount.coerceAtLeast(0)} viewer(s), or tap Minimize to keep your camera, mic, and stream active in the background."
                    } else {
                        "Leave this room now and disconnect audio/video, or tap Minimize to keep watching in the floating mini player."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissExitDialog()
                        onEndOrLeave(elapsedSeconds)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    modifier = Modifier.testTag("dialog_end_leave_live_btn")
                ) {
                    Text(
                        text = if (isHost) "End Live" else "Leave",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onDismissExitDialog) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            onDismissExitDialog()
                            onMinimize(cameraEnabled, mySeat?.muted ?: hostSeat?.muted ?: false, useFrontCamera, elapsedSeconds)
                        },
                        modifier = Modifier.testTag("dialog_minimize_live_btn")
                    ) {
                        Text("Minimize", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        )
    }

    selectedSeat?.let { seat ->
        val occupied = !seat.occupantUid.isNullOrBlank()
        if (isPartyRoom) {
            if (!occupied) {
                PartyEmptySeatActionSheet(
                    seat = seat,
                    isHost = isHost,
                    micApprovalRequired = room.micApprovalRequired,
                    onInviteFriends = onOpenPartyInvite,
                    onToggleLock = { onSeatAction(seat, "lock") },
                    onSitHere = {
                        if (!isHost && room.micApprovalRequired) {
                            onRequestMic()
                        } else {
                            onSeatAction(seat, "join")
                        }
                    },
                    onDismiss = onDismissSelectedSeat
                )
            } else {
                val occUid = seat.occupantUid!!
                val matchedProfile = friendsList.firstOrNull { it.userId == occUid }
                val numericId = if (occUid == room.hostUid) cleanHostId else matchedProfile?.lalaId.orEmpty()
                val resolvedTarget = matchedProfile ?: PublicProfile(
                    userId = occUid,
                    displayName = seat.occupantName ?: "Guest",
                    lalaId = numericId,
                    avatarUri = seat.avatarUri ?: if (seat.seatNumber == 1) room.coverUri else null,
                    countryName = if (occUid == room.hostUid) room.hostCountry else "Global"
                )
                LiveUserProfileCardSheet(
                    displayName = seat.occupantName ?: matchedProfile?.displayName ?: "Guest",
                    numericId = numericId,
                    avatarUri = seat.avatarUri ?: matchedProfile?.avatarUri ?: if (seat.seatNumber == 1) room.coverUri else null,
                    frameId = matchedProfile?.equippedFrameId,
                    frameAssetUrl = matchedProfile?.equippedFrameUrl,
                    targetUid = occUid,
                    countryCode = matchedProfile?.countryCode.orEmpty(),
                    countryLabel = if (occUid == room.hostUid) room.hostCountry else (matchedProfile?.countryName ?: "Global"),
                    wealthLevel = matchedProfile?.wealthLevel ?: seat.occupantLevel,
                    charmLevel = matchedProfile?.charmLevel ?: seat.occupantLevel,
                    wealthExp = matchedProfile?.totalGiftedCoins ?: 0L,
                    charmExp = (matchedProfile?.rewardPointsTotal ?: 0).toLong(),
                    giftCatalog = giftCatalog,
                    vipTier = matchedProfile?.vipTier ?: seat.occupantVipTier,
                    role = when {
                        matchedProfile?.bdBadge == true -> "admin"
                        matchedProfile?.agencyBadge == true -> "agent"
                        else -> "user"
                    },
                    agencyName = matchedProfile?.agencyName,
                    followersCount = matchedProfile?.followersCount ?: 0,
                    receivedGiftsCount = matchedProfile?.receivedGiftsCount ?: 0,
                    verified = matchedProfile?.hasActiveBlueTick() == true,
                    isSelf = occUid == currentUid,
                    isFollowing = occUid in followedUids,
                    isHostViewer = isHost,
                    seat = seat,
                    seatSupportsVideo = PartyRoomConfigCodec.seatSupportsVideo(room, seat.seatNumber),
                    onToggleFollow = { onToggleFollowUser(resolvedTarget) },
                    onToggleMic = {
                        onSeatAction(seat, "mute")
                        onZegoMicMute(!seat.muted)
                    },
                    onToggleCamera = {
                        val nextCam = !seat.videoEnabled
                        onCameraEnabledChange(nextCam)
                        onZegoCameraToggle(nextCam)
                        onSeatAction(seat, "video")
                    },
                    onLeaveSeat = { onSeatAction(seat, "leave") },
                    onHostMute = { onSeatAction(seat, "host_mute") },
                    onHostOffSeat = { onSeatAction(seat, "kick") },
                    onHostKick = { onKickUserFromRoom(occUid, seat.occupantName ?: "Guest") },
                    onReportUser = onReportRoom,
                    onSendGift = onOpenGiftSheet,
                    onOpenChat = { onOpenDirectChatWithUser(resolvedTarget) },
                    onDismiss = onDismissSelectedSeat
                )
            }
        } else {
            val mine = seat.occupantUid == currentUid
            val canModerate = isHost || currentUid in room.moderatorUids
            AlertDialog(
                onDismissRequest = onDismissSelectedSeat,
                title = { Text("Seat #${seat.seatNumber}") },
                text = {
                    Text(
                        if (occupied) "Occupied by ${seat.occupantName}"
                        else if (seat.locked) "Seat is locked by Host"
                        else "Open seat available"
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!occupied && !seat.locked) {
                            Button(onClick = { onSeatAction(seat, "join"); onDismissSelectedSeat() }) { Text("Take Seat") }
                        }
                        if (mine) {
                            Button(onClick = { onSeatAction(seat, "mute"); onDismissSelectedSeat() }) { Text(if (seat.muted) "Unmute" else "Mute") }
                            OutlinedButton(onClick = { onSeatAction(seat, "leave"); onDismissSelectedSeat() }) { Text("Leave") }
                        }
                        if (canModerate && occupied && !mine && seat.occupantUid != room.hostUid) {
                            OutlinedButton(onClick = { onSeatAction(seat, "kick"); onDismissSelectedSeat() }) { Text("Off Seat") }
                        }
                    }
                },
                dismissButton = { TextButton(onClick = onDismissSelectedSeat) { Text("Close") } }
            )
        }
    }

    inspectedUserProfile?.let { info ->
        val matched = friendsList.firstOrNull { it.userId == info.uid }
        val resolvedTarget = matched ?: PublicProfile(
            userId = info.uid,
            displayName = info.name,
            lalaId = info.numericId,
            avatarUri = info.avatarUri,
            countryName = info.country
        )
        LiveUserProfileCardSheet(
            displayName = info.name,
            numericId = info.numericId,
            avatarUri = info.avatarUri,
            frameId = matched?.equippedFrameId,
            frameAssetUrl = matched?.equippedFrameUrl,
            targetUid = info.uid,
            countryCode = matched?.countryCode.orEmpty(),
            countryLabel = info.country,
            wealthLevel = matched?.wealthLevel ?: 1,
            charmLevel = matched?.charmLevel ?: 1,
            wealthExp = matched?.totalGiftedCoins ?: 0L,
            charmExp = (matched?.rewardPointsTotal ?: 0).toLong(),
            giftCatalog = giftCatalog,
            vipTier = matched?.vipTier ?: 0,
            role = when {
                matched?.bdBadge == true -> "admin"
                matched?.agencyBadge == true -> "agent"
                else -> "user"
            },
            agencyName = matched?.agencyName,
            followersCount = matched?.followersCount ?: 0,
            receivedGiftsCount = matched?.receivedGiftsCount ?: 0,
            verified = matched?.hasActiveBlueTick() == true,
            isSelf = info.uid == currentUid,
            isFollowing = info.uid in followedUids,
            isHostViewer = isHost,
            seat = info.seat,
            seatSupportsVideo = info.seat?.let { PartyRoomConfigCodec.seatSupportsVideo(room, it.seatNumber) } == true,
            onToggleFollow = { onToggleFollowUser(resolvedTarget) },
            onToggleMic = info.seat?.let { s -> { onSeatAction(s, "mute"); onZegoMicMute(!s.muted) } },
            onToggleCamera = info.seat?.let { s -> { onZegoCameraToggle(!s.videoEnabled); onSeatAction(s, "video") } },
            onLeaveSeat = info.seat?.let { s -> { onSeatAction(s, "leave") } },
            onHostMute = info.seat?.let { s -> { onSeatAction(s, "host_mute") } },
            onHostOffSeat = info.seat?.let { s -> { onSeatAction(s, "kick") } },
            onHostKick = { onKickUserFromRoom(info.uid, info.name) },
            onReportUser = onReportRoom,
            onSendGift = onOpenGiftSheet,
            onOpenChat = { onOpenDirectChatWithUser(resolvedTarget) },
            onDismiss = onDismissInspectedUser
        )
    }

    if (showGiftSheet) {
        PartyGiftCenterSheet(
            room = room,
            seats = seats,
            effectiveCoins = effectiveCoins,
            giftCatalog = giftCatalog,
            currentUid = currentUid,
            isSendingGift = isSendingGift,
            giftStatusBanner = giftStatusBanner,
            onSendGift = { pickedGift, qty, targetUid, targetName ->
                if (onSendGiftToTarget != null) {
                    onSendGiftToTarget(pickedGift, qty, targetUid, targetName)
                } else if (onSendEconomyGift != null) {
                    onSendEconomyGift(pickedGift, qty)
                } else {
                    onSendGift(
                        GiftCatalogItem(pickedGift.id, pickedGift.name, pickedGift.category, pickedGift.coinCost, pickedGift.emoji),
                        qty
                    )
                }
            },
            onOpenRecharge = { onOpenFeatureRoute("coins_trading") },
            onDismiss = onDismissGiftSheet
        )
    }
}

private data class Tuple4User(
    val uid: String,
    val name: String,
    val numericId: String,
    val avatarUri: String?,
    val country: String,
    val seat: LiveRoomSeat?
)

@Composable
private fun PartyTranslucentBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    tint: Color = Color.White,
    bg: Color = Color(0x48FFFFFF),
    badgeCount: Int = 0,
    testTagName: String,
    onClick: () -> Unit
) {
    Box(contentAlignment = Alignment.TopEnd) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(bg)
                .border(0.7.dp, Color(0x38FFFFFF), CircleShape)
                .clickable(onClick = onClick)
                .testTag(testTagName),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = contentDesc, tint = tint, modifier = Modifier.size(19.dp))
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .border(1.dp, Color.White, CircleShape)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else "$badgeCount",
                    fontSize = 8.5.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun VideoSideControlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 2.dp)
            .testTag(testTagName)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (active) Color(0x44FFFFFF) else Color(0xCCEF4444)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Text(
            text = label,
            fontSize = 9.sp,
            color = Color.White.copy(alpha = 0.9f),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HudMiniChip(text: String, bg: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = bg,
        border = BorderStroke(0.75.dp, Color(0x66C89CFF)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
        )
    }
}

@Composable
private fun BottomActionCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    bg: Color = Color(0x8821084A),
    badgeCount: Int = 0,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    Box(contentAlignment = Alignment.TopEnd) {
        Box(
            modifier = Modifier
                .size(37.dp)
                .clip(CircleShape)
                .background(bg)
                .border(0.85.dp, Color(0x66D8B4FE), CircleShape)
                .clickable(onClick = onClick)
                .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = contentDesc, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        if (badgeCount > 0) {
            Surface(
                shape = CircleShape,
                color = LalaLuxuryColors.HotPink,
                border = BorderStroke(0.8.dp, Color.White),
                modifier = Modifier.size(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("$badgeCount", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// --- MODULE 13: LIVE IS OVER SUMMARY SCREEN (Matches 4e7961b3 Screenshot) ---

@Composable
fun LiveSummaryScreen(
    room: LiveRoom?,
    onOpenStreamerCenter: () -> Unit,
    onScheduleEvent: (title: String, category: String, whenLabel: String) -> Unit,
    onDone: () -> Unit
) {
    BackHandler(onBack = onDone)
    var showCreateEvent by remember { mutableStateOf(false) }

    val secs = room?.durationSeconds ?: 0
    val formattedDuration = "%02d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LalaLuxuryColors.StageAbyss)
    ) {
        LalaCosmicStageBackdrop(modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header ("Livestream has ended")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LalaGlassCircleIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Done",
                    onClick = onDone,
                    modifier = Modifier.testTag("live_summary_back_btn")
                )
                Text(
                    text = "Livestream has ended",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                TextButton(onClick = onOpenStreamerCenter, modifier = Modifier.testTag("summary_streamer_center_btn")) {
                    Text("Center", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = LalaLuxuryColors.GoldBright)
                }
            }

            // Center Stats Card with Overlapping Avatar
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xCC1B1038),
                        border = BorderStroke(1.dp, Color(0x55C89CFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 36.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 46.dp, bottom = 20.dp, start = 18.dp, end = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Text(
                                text = room?.hostName ?: "Lala Creator",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )

                            // 2x2 Metrics Grid (Duration, Gifts Earned, Viewers, New Followers)
                            Row(modifier = Modifier.fillMaxWidth()) {
                                SummaryMetricCell(formattedDuration, "Live Duration", Modifier.weight(1f))
                                SummaryMetricCell("${room?.pointsEarned ?: 0}", "Total Gifts Earned", Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth()) {
                                SummaryMetricCell("${(room?.viewerCount ?: 0).coerceAtLeast(0)}", "Viewers", Modifier.weight(1f))
                                SummaryMetricCell("${room?.newFollowers ?: 0}", "New Followers", Modifier.weight(1f))
                            }

                            Text(
                                text = "More Data >",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LalaLuxuryColors.GoldBright,
                                modifier = Modifier.clickable(onClick = onOpenStreamerCenter)
                            )
                        }
                    }

                    // Overlapping circular avatar
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(2.2.dp, Brush.linearGradient(listOf(Color(0xFFF472B6), Color(0xFF9B4DFF))), CircleShape)
                            .padding(2.dp)
                    ) {
                        ProfileThumbCircle(room?.coverUri, room?.hostName ?: "Host", 72.dp)
                    }
                }
            }

            // Bottom Prominent Done Button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Great broadcast! See you in the next live.",
                    fontSize = 13.sp,
                    color = Color(0xFFE9D5FF),
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFEC4899), Color(0xFF9B4DFF))))
                        .clickable(onClick = onDone)
                        .testTag("live_summary_done_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
            }
        }
    }

    if (showCreateEvent) {
        var evtTitle by remember { mutableStateOf("") }
        var evtTime by remember { mutableStateOf("Tomorrow 20:00") }
        AlertDialog(
            onDismissRequest = { showCreateEvent = false },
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
                        label = { Text("Schedule Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (evtTitle.isNotBlank()) {
                        onScheduleEvent(evtTitle.trim(), room?.category ?: "Party", evtTime.trim().ifEmpty { "Soon" })
                        showCreateEvent = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateEvent = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SummaryMetricCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, color = Color(0xFF9CA3AF), textAlign = TextAlign.Center)
    }
}

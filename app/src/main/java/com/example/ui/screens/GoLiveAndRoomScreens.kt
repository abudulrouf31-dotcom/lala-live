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
import androidx.compose.material.icons.filled.*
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
import com.example.data.live.GoLiveReadinessGate
import com.example.data.live.GoLiveReadinessResult
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.data.live.NetworkQualityLevel
import com.example.data.live.SeatInvitation
import com.example.live.music.LiveMusicTrack
import com.example.live.music.LiveMusicUiState
import com.example.live.network.ConnectivityUiState
import com.example.live.zego.ZegoBeautySettings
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
    onScheduleEvent: (title: String, category: String, whenLabel: String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    onOpenRanking: () -> Unit,
    onOpenFaceVerification: () -> Unit = {},
    onOpenEditProfile: () -> Unit = {},
    onLaunchConfigured: (LiveLaunchConfig) -> Unit
) {
    val handleSafeBack = {
        onStopZegoPreLivePreview(null)
        onBack()
    }
    BackHandler(onBack = handleSafeBack)
    val context = LocalContext.current

    var isPartyMode by remember { mutableStateOf(initialPartyMode) }
    var partySubMode by remember { mutableStateOf("voice") } // "video" | "voice"
    var seatCount by remember { mutableIntStateOf(6) }
    var streamQuality by remember(zegoState.telemetry.userTargetPreset) {
        mutableStateOf(zegoState.telemetry.userTargetPreset)
    }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Chatting") }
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
    var showMoreSheet by remember { mutableStateOf(false) }
    var showBeautyStudioSheet by remember { mutableStateOf(false) }
    var readinessWarning by remember { mutableStateOf<String?>(null) }

    val readiness = remember(profile, coverUri) {
        GoLiveReadinessGate.evaluate(profile = profile, selectedCoverUri = coverUri)
    }
    LaunchedEffect(readiness.canGoLive) {
        if (readiness.canGoLive) readinessWarning = null
    }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPerm = result[Manifest.permission.CAMERA] == true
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
                    uploadsUsed = (uploadsUsed + 1).coerceAtMost(5)
                }
            },
            onBack = { showCoverPolicyScreen = false }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(LalaLuxuryColors.StageAbyss)) {
        // Backdrop: Real ZEGOCLOUD GPU Beauty Camera Preview when configured, CameraX fallback if unconfigured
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xA6140533), Color(0x381D0845), Color(0xDE0C0420))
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
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar + Setup Card + Readiness Checklist + Income Ranking Banner
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LalaGlassCircleIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close Go Live",
                        onClick = handleSafeBack,
                        modifier = Modifier.testTag("go_live_close_button")
                    )
                    LalaCrownedLogoMark(showLiveRibbon = true, compact = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if ((!isPartyMode || partySubMode == "video") && !hasCameraPerm) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0x88240A54),
                                border = BorderStroke(1.dp, Color(0x88C89CFF)),
                                modifier = Modifier.clickable {
                                    permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = LalaLuxuryColors.GoldBright, modifier = Modifier.size(14.dp))
                                    Text("Camera", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                }
                            }
                        } else if (!isPartyMode || partySubMode == "video") {
                            LalaGlassCircleIconButton(
                                icon = Icons.Default.Cameraswitch,
                                contentDescription = "Flip Camera",
                                onClick = {
                                    val nextFront = !useFrontCamera
                                    useFrontCamera = nextFront
                                    if (zegoState.isConfigured) {
                                        onSwitchZegoCamera(nextFront)
                                    }
                                }
                            )
                        }
                        LalaGlassCircleIconButton(
                            icon = if (privateRoom) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle Private Room",
                            iconTint = if (privateRoom) LalaLuxuryColors.GoldBright else Color.White,
                            onClick = { privateRoom = !privateRoom }
                        )
                    }
                }

                // Luminous Neon-Violet Translucent Top Setup Card (Cover + Title + Categories + Hourly Task)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xBD1A083C),
                    border = BorderStroke(1.1.dp, Brush.linearGradient(listOf(Color(0x99E879F9), Color(0x667C3AED), Color(0x88FFC83D))))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Change Cover thumbnail (taps into LivePhotoPolicyScreen!)
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF2B1059))
                                    .border(1.4.dp, Brush.linearGradient(LalaLuxuryColors.GoldGradient), RoundedCornerShape(14.dp))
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
                                            .background(Color(0xFF3A124C)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.AddPhotoAlternate,
                                            contentDescription = "Add Required Live Cover",
                                            tint = LalaLuxuryColors.GoldBright,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(Color(0x881A063D), Color(0xDD14042E))))
                                        .padding(vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (decodedPreview != null) "Change\nCover" else "Add Cover\nRequired",
                                        fontSize = 8.5.sp,
                                        lineHeight = 9.5.sp,
                                        color = if (decodedPreview != null) LalaLuxuryColors.GoldBright else Color(0xFFFF9E9E),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Compact inline title input
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextField(
                                        value = title,
                                        onValueChange = { if (it.length <= 80) title = it },
                                        placeholder = {
                                            Text("Please enter the content", fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Medium)
                                        },
                                        singleLine = true,
                                        textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.SemiBold),
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = Color.Transparent,
                                            unfocusedContainerColor = Color.Transparent,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            cursorColor = LalaLuxuryColors.GoldBright
                                        ),
                                        trailingIcon = {
                                            Icon(Icons.Default.Edit, contentDescription = null, tint = LalaLuxuryColors.GoldBright.copy(alpha = 0.85f), modifier = Modifier.size(15.dp))
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("go_live_title_input")
                                    )
                                }

                                // Category pills
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf("Chatting", "Singing", "Dancing", "Make Friends", "Music", "Gaming")) { cat ->
                                        val selected = category == cat
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (selected) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                                    else Brush.horizontalGradient(listOf(Color(0x553B167A), Color(0x55220A4D)))
                                                )
                                                .border(
                                                    width = if (selected) 1.dp else 0.7.dp,
                                                    color = if (selected) LalaLuxuryColors.GoldBright else Color(0x66C89CFF),
                                                    shape = RoundedCornerShape(14.dp)
                                                )
                                                .clickable { category = cat }
                                                .padding(horizontal = 11.dp, vertical = 4.5.dp)
                                        ) {
                                            Text(
                                                text = cat,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0x33D8B4FE))

                        // Hourly Task Earning Strip (1,000/h • 150,000 points left to level up)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenRanking),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient))
                                    .border(1.dp, Color(0xFFFFF8D6), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF471C00))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("🪙 1,000/h", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LalaLuxuryColors.GoldBright)
                                    Text("150,000 points left to level up", fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    items(listOf("3,000/h", "5,000/h", "9,000/h", "12,000/h")) { tier ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0x553B167A),
                                            border = BorderStroke(0.8.dp, if (tier == "3,000/h") LalaLuxuryColors.GoldBright else Color(0x55C89CFF))
                                        ) {
                                            Text(
                                                text = "⚡ $tier",
                                                fontSize = 9.5.sp,
                                                color = if (tier == "3,000/h") LalaLuxuryColors.GoldBright else Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = LalaLuxuryColors.GoldBright, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Income Ranking Gold-Violet Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(LalaLuxuryColors.RoyalDeep, LalaLuxuryColors.NeonMagenta, LalaLuxuryColors.GoldRich)
                            )
                        )
                        .border(1.1.dp, Brush.horizontalGradient(LalaLuxuryColors.GoldGradient), RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenRanking)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Income Ranking", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = LalaLuxuryColors.GoldBright)
                            Text("TAKE #1 • TAKE 6,000,000 POINTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        LalaCrownArtwork(modifier = Modifier.size(30.dp))
                    }
                }

                // Mandatory Go Live Readiness Gate Card (Face Verification + Profile Photo + Live Cover Photo)
                GoLiveReadinessChecklistCard(
                    readiness = readiness,
                    warningMessage = readinessWarning,
                    onVerifyFace = onOpenFaceVerification,
                    onUploadProfilePhoto = onOpenEditProfile,
                    onUploadCoverPhoto = { showCoverPolicyScreen = true }
                )
            }

            // Bottom Controls: Video|Voice + Seat Layout Grid (Party) OR Beauty + Go Live + More + Live|Party Switcher
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isPartyMode) {
                    // Video | Voice segmented pill
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xAA1D0842),
                        border = BorderStroke(1.dp, Color(0x77C89CFF))
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            listOf("video" to "Video", "voice" to "Voice").forEach { (key, label) ->
                                val active = partySubMode == key
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (active) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        )
                                        .border(
                                            width = if (active) 0.8.dp else 0.dp,
                                            color = if (active) LalaLuxuryColors.GoldBright else Color.Transparent,
                                            shape = RoundedCornerShape(20.dp)
                                        )
                                        .clickable { partySubMode = key }
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }

                    // Visual 6 / 9 / 12 / 18 Seat Grid Selector Icons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(6, 9, 12, 18).forEach { count ->
                            SeatLayoutGridIcon(
                                seatCount = count,
                                selected = seatCount == count,
                                onClick = { seatCount = count }
                            )
                        }
                    }
                }

                // Quick Live Stream Quality Selector (SD 360p / HD 720p / Full HD 1080p)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0x88160635),
                        border = BorderStroke(0.7.dp, Color(0x66C89CFF))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("SD 360p", "HD 720p", "Full HD 1080p").forEach { q ->
                                val active = streamQuality == q
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (active) Brush.horizontalGradient(listOf(LalaLuxuryColors.RoyalPurple, LalaLuxuryColors.NeonMagenta)) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                                        .clickable { streamQuality = q }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("go_live_quality_${q.replace(" ", "_")}")
                                ) {
                                    Text(
                                        text = q,
                                        fontSize = 10.sp,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (active) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Primary Action Row: (Beauty button in Video Live) + Royal Gradient CTA Pill + Circular "..." More button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isPartyMode || partySubMode == "video") {
                        val beautyActive = beautySettings.toEffectiveParams().active
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(if (beautyActive) Color(0xCC4C1D95) else Color(0x99240A54))
                                .border(
                                    1.2.dp,
                                    if (beautyActive) LalaLuxuryColors.GoldBright else Color(0x88C89CFF),
                                    CircleShape
                                )
                                .clickable { showBeautyStudioSheet = true }
                                .testTag("go_live_beauty_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.FaceRetouchingNatural,
                                    contentDescription = "Open Zego Beauty Studio",
                                    tint = if (beautyActive) LalaLuxuryColors.GoldBright else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (beautyActive) "Beauty" else "Off",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.size(50.dp))
                    }

                    val remainingSteps = 3 - readiness.completedCount
                    LalaRoyalGradientPillButton(
                        text = if (!readiness.canGoLive) {
                            "Complete $remainingSteps Step${if (remainingSteps == 1) "" else "s"} to Go Live"
                        } else if (isPartyMode) {
                            "Hold A Party"
                        } else {
                            "Go Live"
                        },
                        onClick = {
                            if (!readiness.canGoLive) {
                                readinessWarning = readiness.blockingMessage
                                when {
                                    !readiness.hasFaceVerification -> onOpenFaceVerification()
                                    !readiness.hasProfilePhoto -> onOpenEditProfile()
                                    !readiness.hasCoverPhoto -> showCoverPolicyScreen = true
                                }
                                return@LalaRoyalGradientPillButton
                            }
                            val finalTitle = title.trim().ifEmpty {
                                if (isPartyMode) "$category Party Lounge" else "$category Live Stage"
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
                        },
                        height = 52.dp,
                        fontSize = if (readiness.canGoLive) 16.sp else 13.5.sp,
                        borderColor = if (readiness.canGoLive) LalaLuxuryColors.GoldBright else Color(0xFFFF7A7A),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("go_live_start_button")
                    )

                    // Circular "..." More button with glowing red notification dot
                    Box(contentAlignment = Alignment.TopEnd) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x99240A54))
                                .border(1.dp, Color(0x88C89CFF), CircleShape)
                                .clickable { showMoreSheet = true }
                                .testTag("go_live_more_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MoreHoriz, contentDescription = "More live options", tint = Color.White)
                        }
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp, end = 4.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(LalaLuxuryColors.HotPink)
                        )
                    }
                }

                // Bottom Live | Party mode switcher with glowing gold indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(false to "Live", true to "Party").forEach { (partyFlag, label) ->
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
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (active) LalaLuxuryColors.GoldBright else Color.White.copy(alpha = 0.62f)
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(if (active) LalaLuxuryColors.GoldChampion else Color.Transparent)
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
                Text(
                    text = "Face Verified • Profile Photo • Live Cover Ready",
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
                        text = "${readiness.completedCount}/3 Done",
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

            GoLiveRequirementRow(
                title = "Face Verification",
                subtitle = if (readiness.hasFaceVerification) "Blue Tick verified" else "Verify your face to unlock live",
                completed = readiness.hasFaceVerification,
                actionLabel = "Verify",
                actionTag = "go_live_req_face_btn",
                onAction = onVerifyFace
            )
            GoLiveRequirementRow(
                title = "Profile Photo",
                subtitle = if (readiness.hasProfilePhoto) "Profile avatar uploaded" else "Upload a clear profile photo",
                completed = readiness.hasProfilePhoto,
                actionLabel = "Add Photo",
                actionTag = "go_live_req_avatar_btn",
                onAction = onUploadProfilePhoto
            )
            GoLiveRequirementRow(
                title = "Live Cover Photo",
                subtitle = if (readiness.hasCoverPhoto) "Live cover photo set" else "Upload your live cover photo",
                completed = readiness.hasCoverPhoto,
                actionLabel = "Add Cover",
                actionTag = "go_live_req_cover_btn",
                onAction = onUploadCoverPhoto
            )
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
    effectiveCoins: Long,
    otherLiveRooms: List<LiveRoom> = emptyList(),
    giftCatalog: List<GiftCenterItem> = SocialEconomyCatalogs.defaultGiftCatalog,
    latestGiftEffect: GiftAnimationEvent? = null,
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
    onReportRoom: () -> Unit,
    onEndOrLeave: (durationSeconds: Int) -> Unit
) {
    val brand = LocalLalaBrand.current
    val context = LocalContext.current
    val isHost = room.hostUid == currentUid
    val isPartyRoom = room.roomType == "voice_party"
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var pkRemainingSeconds by remember(room.pkActive, room.pkDurationSeconds) {
        mutableIntStateOf(room.pkDurationSeconds.coerceAtLeast(60))
    }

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

    // Trigger synchronized Live Room Entry Effect when any VIP/framed/effect participant joins
    LaunchedEffect(messages.size) {
        val latestJoin = messages.lastOrNull { it.type == "join" }
        if (latestJoin != null && latestJoin.id != lastEntryEffectMsgId) {
            lastEntryEffectMsgId = latestJoin.id
            if (!latestJoin.entryEffectId.isNullOrBlank() || latestJoin.senderVipTier > 0 || !latestJoin.senderFrameId.isNullOrBlank()) {
                activeEntryEffect = LiveRoomEntryEffectEvent(
                    id = latestJoin.id,
                    userName = latestJoin.senderName,
                    userAvatarUri = latestJoin.senderAvatarUri,
                    userLevel = (latestJoin.senderLevel ?: 1).coerceIn(1, 100),
                    vipTier = latestJoin.senderVipTier,
                    frameId = latestJoin.senderFrameId,
                    entryEffectId = latestJoin.entryEffectId,
                    userId = latestJoin.senderUid
                )
            }
        }
    }

    // Real-time ROOM_ENDED broadcast detection for viewers
    val hasRoomEndedSignal = !isHost && (
        room.status == "ended" ||
            messages.any { it.stickerCode == LiveRoomLifecycleEngine.ROOM_ENDED_EVENT_PREFIX }
        )
    LaunchedEffect(hasRoomEndedSignal) {
        if (hasRoomEndedSignal && !roomEndedNotified) {
            roomEndedNotified = true
            delay(1800L)
            onEndOrLeave(elapsedSeconds)
        }
    }

    // Real-time Kick Out detection for viewers
    val isKickedOut = !isHost && currentUid in room.kickedUids
    LaunchedEffect(isKickedOut) {
        if (isKickedOut && !roomEndedNotified) {
            roomEndedNotified = true
            onEndOrLeave(elapsedSeconds)
        }
    }

    // Modal sheets
    var showGiftSheet by remember { mutableStateOf(false) }
    var showEmojiSheet by remember { mutableStateOf(false) }
    var showHostToolsSheet by remember { mutableStateOf(false) }
    var showAudioStudioSheet by remember { mutableStateOf(false) }
    var showMicSheet by remember { mutableStateOf(false) }
    var showGuardianSheet by remember { mutableStateOf(false) }
    var showAudienceSheet by remember { mutableStateOf(false) }
    var showPkSheet by remember { mutableStateOf(false) }
    var selectedSeat by remember { mutableStateOf<LiveRoomSeat?>(null) }

    // Password lock check for Key rooms
    val needsPassword = !isHost && !room.roomPassword.isNullOrBlank()
    var passwordUnlocked by remember(room.id) { mutableStateOf(!needsPassword) }
    var enteredPassword by remember(room.id) { mutableStateOf("") }
    var passwordError by remember(room.id) { mutableStateOf(false) }

    val avPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { /* ZegoExpressEngine reads granted hardware permissions dynamically */ }

    LaunchedEffect(room.id, isHost, isPartyRoom) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if ((isHost || room.videoParty) &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isNotEmpty()) {
            avPermissionLauncher.launch(needed.toTypedArray())
        }
        while (true) {
            delay(1000L)
            elapsedSeconds++
        }
    }

    LaunchedEffect(room.pkActive, room.id) {
        if (room.pkActive) {
            while (pkRemainingSeconds > 0) {
                delay(1000L)
                pkRemainingSeconds--
            }
        }
    }

    BackHandler { showExitOrMinimizeDialog = true }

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
    val activeBubblePreset = remember(room.textBubbleStyle) {
        LalaCatalogs.textBubblePresets.firstOrNull { it.id == room.textBubbleStyle } ?: LalaCatalogs.textBubblePresets.first()
    }
    val filteredMessages = remember(messages, chatFilter) {
        when (chatFilter) {
            "Room" -> messages.filter { it.type in listOf("system", "join", "gift", "megaphone") }
            "Chat" -> messages.filter { it.type in listOf("chat", "sticker", "dice") }
            else -> messages
        }
    }
    val cleanHostId = remember(room.hostLalaId) {
        room.hostLalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(roomBackdropColors))
    ) {
        // Cosmic concert stage spotlights & sparkles behind party rooms or PK stages
        if (isPartyRoom || room.pkActive) {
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
                    .background(Brush.verticalGradient(listOf(Color(0x88080915), Color(0x22080915), Color(0xCC080915))))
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
            // --- TOP HUD ROW 1: Host Pill + Heart + Guardian Crown + Audience Stack + Close ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0x8821084A),
                        border = BorderStroke(0.9.dp, LalaLuxuryColors.GoldBright.copy(alpha = 0.55f)),
                        modifier = Modifier.clickable { showAudienceSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 3.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(1.3.dp, Brush.linearGradient(LalaLuxuryColors.GoldGradient), CircleShape)
                                    .padding(1.dp)
                            ) {
                                ProfileThumbCircle(room.coverUri, room.hostName, 30.dp)
                            }
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = room.hostName,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 86.dp)
                                )
                                Text(
                                    text = "❤️ ${room.pointsEarned}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LalaLuxuryColors.GoldBright
                                )
                            }
                        }
                    }

                    // Guardian Shield/Crown badge (opens Guardian Rules Sheet)
                    Box(
                        modifier = Modifier
                            .size(29.dp)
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

                // Audience Count Chip + Share + Minimize + Close
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x8821084A),
                        border = BorderStroke(0.8.dp, Color(0x88C89CFF)),
                        modifier = Modifier
                            .clickable { showAudienceSheet = true }
                            .testTag("live_audience_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (friendsList.isNotEmpty()) {
                                ProfileThumbCircle(friendsList.first().avatarUri, friendsList.first().displayName, 18.dp)
                            }
                            Text(
                                text = "${room.viewerCount}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Native Share Live Room
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x8821084A))
                            .border(0.8.dp, Color(0x77C89CFF), CircleShape)
                            .clickable {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "LALA LIVE")
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join ${room.hostName}'s live room \"${room.title}\" (ID:$cleanHostId) on LALA LIVE!"
                                    )
                                }
                                runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Live Room")) }
                            }
                            .testTag("live_room_share_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share Live Room", tint = Color.White, modifier = Modifier.size(15.dp))
                    }

                    // Minimize Live Without Ending
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(LalaLuxuryColors.MagentaVioletGradient))
                            .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            .clickable {
                                onMinimize(cameraEnabled, mySeat?.muted ?: hostSeat?.muted ?: false, useFrontCamera, elapsedSeconds)
                            }
                            .testTag("live_room_minimize_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Minimize Live", tint = Color.White, modifier = Modifier.size(15.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x8821084A))
                            .border(0.8.dp, Color(0x77C89CFF), CircleShape)
                            .clickable { showExitOrMinimizeDialog = true }
                            .testTag("live_room_exit_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "End or Leave Live", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                }
            }

            // --- TOP HUD ROW 2 (UNIFIED TOP STATUS BAR): Hour • Smart Quality/Ping • Zego ON • Timer • Wish • ID ---
            val mins = elapsedSeconds / 60
            val secs = elapsedSeconds % 60
            val pct = ((mins * 100) / 60).coerceIn(0, 100)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudMiniChip(text = "🪙 Hour", bg = Color(0x73000000)) { onOpenFeatureRoute("ranking") }
                LiveNetworkTelemetryChip(
                    connectivity = connectivityState,
                    zegoState = zegoState,
                    networkQuality = networkQuality,
                    onClick = { showTelemetrySheet = true }
                )
                ZegoRtcStatusChip(zegoState = zegoState)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x73111827),
                    border = BorderStroke(0.7.dp, Color(0x66FBBF24))
                ) {
                    Text(
                        text = "⏱ %02d:%02d • %d%%".format(mins, secs, pct),
                        fontSize = 10.sp,
                        color = Color(0xFFFDE68A),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x73312E81),
                    border = BorderStroke(0.7.dp, Color(0x66818CF8)),
                    modifier = Modifier
                        .clickable { showHostToolsSheet = true }
                        .testTag("live_wish_chip")
                ) {
                    Text(
                        text = "⭐ Wish ${room.wishProgress}/${room.wishTarget}",
                        fontSize = 10.sp,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                HudMiniChip(text = "ID:$cleanHostId", bg = Color(0x66000000)) { showAudienceSheet = true }
                HudMiniChip(text = "✨ Fest", bg = Color(0x99EC4899)) { onOpenFeatureRoute("ranking") }
                if (isPartyRoom) {
                    HudMiniChip(text = "📜 Rule", bg = Color(0x66000000)) { showGuardianSheet = true }
                }
                if (isRecording) {
                    HudMiniChip(text = "● REC", bg = Color(0xCCDC2626)) { isRecording = false }
                }
            }

            // Adaptive network optimization / recovery notice chip (auto-appears on weak link or recovery)
            zegoState.telemetry.adaptiveNotice?.takeIf { it.isNotBlank() }?.let { notice ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xB3161B33),
                    border = BorderStroke(0.8.dp, Color(0x8838BDF8)),
                    modifier = Modifier
                        .clickable { showTelemetrySheet = true }
                        .testTag("live_adaptive_network_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Default.AutoGraph, contentDescription = null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(13.dp))
                        Text(
                            text = notice,
                            fontSize = 10.sp,
                            color = Color(0xFFE0F2FE),
                            maxLines = 1,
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
                    onToggleOpponentAudio = { opponentAudioMuted = !opponentAudioMuted },
                    onBoostFlower = onBoostPkFlower,
                    onOpenGiftSheet = { showGiftSheet = true },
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
                    zegoState = zegoState,
                    onBindZegoLocal = onBindZegoLocal,
                    onUnbindZegoLocal = onUnbindZegoLocal,
                    onBindZegoRemote = onBindZegoRemote,
                    onUnbindZegoRemote = onUnbindZegoRemote
                )
            } else {
                // Video Live keeps center stage clear for camera preview + neat right-side host control rail
                Box(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxWidth()
                ) {
                    if (isHost) {
                        val hostMuted = hostSeat?.muted == true
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color(0x660B1024),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VideoSideControlIcon(
                                    icon = if (cameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                    label = if (cameraEnabled) "Cam" else "Off",
                                    active = cameraEnabled,
                                    testTagName = "video_host_cam_toggle",
                                    onClick = {
                                        cameraEnabled = !cameraEnabled
                                        onZegoCameraToggle(cameraEnabled)
                                    }
                                )
                                VideoSideControlIcon(
                                    icon = Icons.Default.Cameraswitch,
                                    label = "Flip",
                                    active = true,
                                    testTagName = "video_host_flip_cam",
                                    onClick = {
                                        useFrontCamera = !useFrontCamera
                                        onZegoSwitchCamera(useFrontCamera)
                                    }
                                )
                                VideoSideControlIcon(
                                    icon = if (hostMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    label = if (hostMuted) "Muted" else "Mic",
                                    active = !hostMuted,
                                    testTagName = "video_host_mic_toggle",
                                    onClick = {
                                        val nextMuted = !hostMuted
                                        hostSeat?.let { onSeatAction(it, "mute") }
                                        onZegoMicMute(nextMuted)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Pinned Room Announcement Banner (Host editable)
            if (!room.announcementText.isNullOrBlank() || isHost) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0x99250A54),
                    border = BorderStroke(0.9.dp, Brush.horizontalGradient(listOf(LalaLuxuryColors.GoldBright, Color(0xAAC89CFF)))),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = isHost) { showAnnouncementDialog = true }
                        .testTag("live_room_announcement_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Announcement",
                            tint = LalaLuxuryColors.GoldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = room.announcementText?.takeIf { it.isNotBlank() }
                                ?: "Tap to pin a room announcement...",
                            color = Color.White.copy(alpha = if (room.announcementText.isNullOrBlank()) 0.72f else 0.96f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isHost) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = LalaLuxuryColors.GoldBright.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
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

            // --- LEFT VERTICAL FILTER TABS (All | Room | Chat) + LIVE MESSAGE STREAM ---
            val chatListState = rememberLazyListState()
            LaunchedEffect(filteredMessages.size) {
                if (filteredMessages.isNotEmpty()) {
                    chatListState.animateScrollToItem(filteredMessages.lastIndex)
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Vertical pill tabs matching Poppo screenshots
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    listOf("All", "Room", "Chat").forEach { tab ->
                        val active = chatFilter == tab
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                    else Brush.horizontalGradient(listOf(Color(0x731C083D), Color(0x7314052E)))
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (active) LalaLuxuryColors.GoldBright else Color(0x55C89CFF),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { chatFilter = tab }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Auto-scrolling Live Chat Stream with Framed Avatar, Level 1–100, VIP, Agency & Mod Badges
                LazyColumn(
                    state = chatListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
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
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(0.6.dp, borderCol),
                            modifier = Modifier.clickable(enabled = msg.type != "system") {
                                selectedMessageForMod = msg
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (msg.type != "system") {
                                    val senderLvl = (msg.senderLevel ?: 1).coerceIn(1, 100)
                                    FramedUserAvatar(
                                        avatarUri = msg.senderAvatarUri,
                                        displayName = msg.senderName,
                                        frameId = msg.senderFrameId,
                                        size = 20.dp,
                                        userLevel = senderLvl,
                                        vipTier = msg.senderVipTier
                                    )
                                    CompactLevelBadge(
                                        level = senderLvl,
                                        customArtworkUrl = customBadgeUrls[senderLvl.toString()]
                                    )
                                    if (msg.senderVipTier > 0) {
                                        CompactVipTierBadge(vipTier = msg.senderVipTier)
                                    }
                                    if (msg.senderIsModerator) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFF0EA5E9)
                                        ) {
                                            Text(
                                                "MOD",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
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
            }

            // Optional expandable inline chat input bar
            if (showChatInputBar) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { if (it.length <= 280) chatInput = it },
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
                                chatInput = ""
                                showChatInputBar = false
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoCta),
                        modifier = Modifier.testTag("live_room_send_chat")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send chat", tint = Color.White)
                    }
                }
            }

            // --- BOTTOM POPPO ACTION BAR: Balanced & Properly Aligned Icons ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BottomActionCircle(
                        icon = Icons.Default.ChatBubbleOutline,
                        contentDesc = "Chat input",
                        testTagName = "live_bar_chat_btn",
                        onClick = { showChatInputBar = !showChatInputBar }
                    )
                    BottomActionCircle(
                        icon = Icons.Default.EmojiEmotions,
                        contentDesc = "Stickers and Dice",
                        testTagName = "live_bar_emoji_btn",
                        onClick = { showEmojiSheet = true }
                    )
                    BottomActionCircle(
                        icon = Icons.Default.GridView,
                        contentDesc = "Host Tools & Features",
                        testTagName = "live_room_party_controls_btn",
                        onClick = { showHostToolsSheet = true }
                    )
                    if (isPartyRoom) {
                        val activeSeatForMic = mySeat ?: if (isHost) hostSeat else null
                        if (activeSeatForMic != null) {
                            val isMuted = activeSeatForMic.muted
                            BottomActionCircle(
                                icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDesc = if (isMuted) "Unmute microphone" else "Mute microphone",
                                bg = if (isMuted) Color(0xCCEF4444) else Color(0xAA10B981),
                                testTagName = "live_bar_party_mic_toggle",
                                onClick = {
                                    onSeatAction(activeSeatForMic, "mute")
                                    onZegoMicMute(!isMuted)
                                }
                            )
                        }
                        BottomActionCircle(
                            icon = Icons.Default.Chair,
                            contentDesc = "Mic & Seat Management",
                            badgeCount = if (isHost) room.micRequests.size else 0,
                            testTagName = "live_bar_mic_btn",
                            onClick = { showMicSheet = true }
                        )
                    } else if (isHost && room.micRequests.isNotEmpty()) {
                        BottomActionCircle(
                            icon = Icons.Default.Chair,
                            contentDesc = "Mic Requests",
                            badgeCount = room.micRequests.size,
                            testTagName = "live_bar_mic_btn",
                            onClick = { showMicSheet = true }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // PK Pill Button
                    Box(
                        modifier = Modifier
                            .size(37.dp)
                            .clip(CircleShape)
                            .background(
                                if (room.pkActive) Brush.linearGradient(listOf(LalaLuxuryColors.HotPink, LalaLuxuryColors.GoldRich))
                                else Brush.linearGradient(listOf(Color(0xBB4B10A8), Color(0xBB23084F)))
                            )
                            .border(1.1.dp, if (room.pkActive) LalaLuxuryColors.GoldBright else Color(0xAAEA58FF), CircleShape)
                            .clickable {
                                if (isHost) showPkSheet = true else onBoostPkFlower()
                            }
                            .testTag("live_room_pk_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("PK", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }

                    // Real ZEGOCLOUD GPU Beauty Studio Button (Video Host & Seated Video Co-Host)
                    if ((isHost || mySeat != null) && (!isPartyRoom || room.videoParty)) {
                        val beautyActive = zegoState.beautySettings.toEffectiveParams().active
                        BottomActionCircle(
                            icon = Icons.Default.FaceRetouchingNatural,
                            contentDesc = "Zego Beauty Filters",
                            bg = if (beautyActive) Color(0xCCBE185D) else Color(0x8821084A),
                            testTagName = "live_bar_beauty_btn",
                            onClick = { showBeautyStudioSheet = true }
                        )
                    }

                    // Mic, Audio & Quality Studio Button
                    BottomActionCircle(
                        icon = Icons.Default.Tune,
                        contentDesc = "Mic, Audio & Live Quality Studio",
                        bg = Color(0xAA3B1278),
                        testTagName = "live_bar_audio_studio_btn",
                        onClick = { showAudioStudioSheet = true }
                    )

                    // Music Studio Button
                    BottomActionCircle(
                        icon = Icons.Rounded.LibraryMusic,
                        contentDesc = "Live Room Music Studio",
                        bg = if (musicState.isPlaying) Color(0xCC9333EA) else Color(0x8821084A),
                        testTagName = "live_bar_music_btn",
                        onClick = { showMusicStudioSheet = true }
                    )

                    // Floating Heart Reaction Button
                    BottomActionCircle(
                        icon = Icons.Rounded.Favorite,
                        contentDesc = "Send Floating Heart",
                        bg = Color(0xBBDB2777),
                        testTagName = "live_bar_heart_btn",
                        onClick = { heartBurstCounter++ }
                    )

                    // Gift Box Button
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(LalaLuxuryColors.HotPink, LalaLuxuryColors.NeonMagenta, LalaLuxuryColors.GoldChampion)))
                            .border(1.3.dp, LalaLuxuryColors.GoldBright, CircleShape)
                            .clickable { showGiftSheet = true }
                            .testTag("live_room_gift_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CardGiftcard, contentDescription = "Gift Box", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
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

    // --- CHAT MESSAGE MODERATION SHEET ---
    selectedMessageForMod?.let { targetMsg ->
        val canModerate = isHost || currentUid in room.moderatorUids
        val targetMuted = targetMsg.senderUid in room.mutedUserUids
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForMod = null },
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
                        Text(targetMsg.senderName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        Text(targetMsg.text, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 2)
                    }
                }
                if (canModerate && targetMsg.senderUid != room.hostUid) {
                    if (isHost) {
                        Button(
                            onClick = {
                                val targetProfile = friendsList.firstOrNull { it.userId == targetMsg.senderUid }
                                    ?: PublicProfile(
                                        userId = targetMsg.senderUid,
                                        displayName = targetMsg.senderName,
                                        avatarUri = targetMsg.senderAvatarUri
                                    )
                                onAssignUserToSeat(targetProfile)
                                selectedMessageForMod = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier.fillMaxWidth().testTag("chat_mod_invite_call_btn")
                        ) {
                            Text("Take on Call / Seat")
                        }
                    }
                    Button(
                        onClick = {
                            onMuteUserInRoom(targetMsg.senderUid, targetMsg.senderName, !targetMuted)
                            selectedMessageForMod = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (targetMuted) "Unmute User in Room" else "Mute User in Room")
                    }
                    Button(
                        onClick = {
                            onKickUserFromRoom(targetMsg.senderUid, targetMsg.senderName)
                            selectedMessageForMod = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.fillMaxWidth().testTag("chat_mod_kick_room_btn")
                    ) {
                        Text("Kick Out from Room")
                    }
                    OutlinedButton(
                        onClick = {
                            onDeleteRoomMessage(targetMsg.id)
                            selectedMessageForMod = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete Message", color = Color(0xFFFCA5A5))
                    }
                }
                if (targetMsg.senderUid != currentUid) {
                    OutlinedButton(
                        onClick = {
                            onBlockUserInRoom(targetMsg.senderUid, targetMsg.senderName)
                            selectedMessageForMod = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Block ${targetMsg.senderName}", color = Color.White)
                    }
                    TextButton(
                        onClick = {
                            onReportRoom()
                            selectedMessageForMod = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Report User / Message", color = Color(0xFFFCA5A5))
                    }
                }
            }
        }
    }

    // --- MODALS & SHEETS ---

    if (showGuardianSheet) {
        GuardianRulesSheet(
            room = room,
            onActivateGuardian = onActivateGuardian,
            onDismiss = { showGuardianSheet = false }
        )
    }

    if (showMicSheet) {
        MicManagementSheet(
            room = room,
            isHost = isHost,
            audienceProfiles = friendsList,
            onApproveRequest = onApproveMicRequest,
            onRejectRequest = onRejectMicRequest,
            onRequestMic = onRequestMic,
            onInviteToSeat = { user ->
                if (isHost) onAssignUserToSeat(user) else onInviteFriend(user)
            },
            onUpdateMicSettings = { approvalReq, scope ->
                onUpdateRoomSetting(
                    mapOf("micApprovalRequired" to approvalReq, "micRequestScope" to scope),
                    "Live mic settings saved"
                )
            },
            onDismiss = { showMicSheet = false }
        )
    }

    if (showHostToolsSheet) {
        HostToolsGridSheet(
            room = room,
            isHost = isHost,
            isMicMuted = mySeat?.muted == true,
            isVideoEnabled = room.videoParty || hostSeat?.videoEnabled == true,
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
                    val nextVideo = !room.videoParty
                    cameraEnabled = nextVideo
                    onZegoCameraToggle(nextVideo)
                    onUpdateRoomSetting(mapOf("videoParty" to nextVideo), if (nextVideo) "Video ON" else "Video OFF")
                    hostSeat?.let { onSeatAction(it, "video") }
                } else {
                    mySeat?.let {
                        val nextVid = !it.videoEnabled
                        onZegoCameraToggle(nextVid)
                        onSeatAction(it, "video")
                    }
                }
            },
            onToggleRecording = { isRecording = !isRecording },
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
            onDismiss = { showHostToolsSheet = false }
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
            onDismiss = { showAudioStudioSheet = false }
        )
    }

    if (showEmojiSheet) {
        RoomEmojiStickerSheet(
            onPickSticker = onSendSticker,
            onRollDice = onRollDice,
            onDismiss = { showEmojiSheet = false }
        )
    }

    if (showAudienceSheet) {
        AudienceAndContributionSheet(
            room = room,
            audienceProfiles = friendsList,
            messages = messages,
            onInviteUser = onInviteFriend,
            onDismiss = { showAudienceSheet = false }
        )
    }

    if (showPkSheet) {
        PkMatchSelectorSheet(
            currentRoom = room,
            otherLiveRooms = otherLiveRooms,
            otherProfiles = friendsList,
            onStartPk = onStartPkBattle,
            onEndPk = onEndPkBattle,
            onDismiss = { showPkSheet = false }
        )
    }

    if (showBeautyStudioSheet) {
        ZegoBeautyStudioSheet(
            settings = zegoState.beautySettings,
            isZegoConfigured = zegoState.isConfigured,
            effectsEnvReady = zegoState.effectsEnvReady,
            onUpdateSettings = onUpdateBeautySettings,
            onDismiss = { showBeautyStudioSheet = false }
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
                showTelemetrySheet = false
            },
            onDismiss = { showTelemetrySheet = false }
        )
    }

    // Minimize vs End/Leave Confirmation Dialog (with accidental live termination protection for hosts)
    if (showExitOrMinimizeDialog) {
        val requireTwoStepConfirm = isHost && (elapsedSeconds >= 15 || room.pkActive)
        AlertDialog(
            onDismissRequest = {
                showExitOrMinimizeDialog = false
                confirmEndLiveArmed = false
            },
            title = {
                Text(
                    when {
                        isHost && confirmEndLiveArmed -> "Confirm End Broadcast?"
                        isHost -> "Minimize or End Live?"
                        else -> "Minimize or Leave Room?"
                    }
                )
            },
            text = {
                Text(
                    when {
                        isHost && confirmEndLiveArmed ->
                            "Are you sure you want to end \"${room.title}\" for all ${room.viewerCount.coerceAtLeast(1)} viewer(s)? Tap Minimize instead if you want to keep streaming in the background."
                        isHost ->
                            "Minimize to keep your broadcast, beauty, mic, and foreground service active while you browse or switch apps — or end the live session."
                        else ->
                            "Minimize to stay in the room and keep your active seat in the floating mini player, or leave the room now."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExitOrMinimizeDialog = false
                        confirmEndLiveArmed = false
                        onMinimize(cameraEnabled, mySeat?.muted ?: hostSeat?.muted ?: false, useFrontCamera, elapsedSeconds)
                    },
                    modifier = Modifier.testTag("dialog_minimize_live_btn")
                ) {
                    Text("Minimize")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        showExitOrMinimizeDialog = false
                        confirmEndLiveArmed = false
                    }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            if (requireTwoStepConfirm && !confirmEndLiveArmed) {
                                confirmEndLiveArmed = true
                            } else {
                                showExitOrMinimizeDialog = false
                                confirmEndLiveArmed = false
                                onEndOrLeave(elapsedSeconds)
                            }
                        },
                        modifier = Modifier.testTag("dialog_end_leave_live_btn")
                    ) {
                        Text(
                            text = when {
                                isHost && confirmEndLiveArmed -> "Confirm End"
                                isHost -> "End Live"
                                else -> "Leave"
                            },
                            color = Color(0xFFEF4444),
                            fontWeight = if (confirmEndLiveArmed) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                    }
                }
            }
        )
    }

    // Seat Interaction Dialog
    selectedSeat?.let { seat ->
        val mine = seat.occupantUid == currentUid
        val occupied = !seat.occupantUid.isNullOrBlank()
        val canModerate = isHost || currentUid in room.moderatorUids
        AlertDialog(
            onDismissRequest = { selectedSeat = null },
            title = { Text("Seat #${seat.seatNumber}") },
            text = {
                Text(
                    if (occupied) {
                        buildString {
                            append("Occupied by ${seat.occupantName}")
                            if (seat.hostMuted) append(" (Muted by Host)")
                            else if (seat.muted) append(" (Muted)")
                        }
                    } else if (seat.locked) {
                        "Seat is locked by Host"
                    } else if (!isHost && room.micApprovalRequired) {
                        "Open seat • Request Host approval to join on call"
                    } else {
                        "Open seat available (atomic 1-seat exclusivity enforced)"
                    }
                )
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!occupied && !seat.locked) {
                            if (!isHost && room.micApprovalRequired) {
                                Button(
                                    onClick = { onRequestMic(); selectedSeat = null },
                                    modifier = Modifier.testTag("seat_dialog_request_call_btn")
                                ) { Text("Request Call") }
                            } else {
                                Button(
                                    onClick = { onSeatAction(seat, "join"); selectedSeat = null },
                                    modifier = Modifier.testTag("seat_dialog_take_seat_btn")
                                ) { Text("Take Seat") }
                            }
                        }
                        if (mine) {
                            Button(onClick = { onSeatAction(seat, "mute"); selectedSeat = null }) { Text(if (seat.muted) "Unmute" else "Mute") }
                            OutlinedButton(onClick = { onSeatAction(seat, "leave"); selectedSeat = null }) { Text("Leave Seat") }
                        }
                    }
                    if (isHost && !occupied) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    selectedSeat = null
                                    showMicSheet = true
                                },
                                modifier = Modifier.testTag("seat_dialog_take_guest_call_btn")
                            ) { Text("Take Guest on Call") }
                            OutlinedButton(onClick = { onSeatAction(seat, "lock"); selectedSeat = null }) {
                                Text(if (seat.locked) "Unlock" else "Lock")
                            }
                        }
                    }
                    if (canModerate && occupied && !mine && seat.occupantUid != room.hostUid) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isHost) {
                                OutlinedButton(onClick = { onSeatAction(seat, "host_mute"); selectedSeat = null }) {
                                    Text(if (seat.muted) "Unmute" else "Mute")
                                }
                                OutlinedButton(
                                    onClick = { onSeatAction(seat, "kick"); selectedSeat = null },
                                    modifier = Modifier.testTag("seat_dialog_remove_seat_btn")
                                ) { Text("Off Seat") }
                            }
                        }
                        Button(
                            onClick = {
                                val targetUid = seat.occupantUid ?: return@Button
                                onKickUserFromRoom(targetUid, seat.occupantName ?: "Guest")
                                selectedSeat = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier.fillMaxWidth().testTag("seat_dialog_kick_room_btn")
                        ) {
                            Text("Kick Out from Room")
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { selectedSeat = null }) { Text("Close") } }
        )
    }

    // 12-Category Gift Center Bottom Sheet
    if (showGiftSheet) {
        val enabledGifts = remember(giftCatalog) { giftCatalog.filter { it.enabled }.ifEmpty { SocialEconomyCatalogs.defaultGiftCatalog } }
        var giftTab by remember { mutableStateOf(SocialEconomyCatalogs.giftCategories.first()) }
        var qty by remember { mutableIntStateOf(1) }
        var pickedGift by remember { mutableStateOf(enabledGifts.first()) }

        ModalBottomSheet(onDismissRequest = { showGiftSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Gift Center", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Supports Host Wish & PK Score", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("🪙 $effectiveCoins", style = MaterialTheme.typography.titleSmall, color = brand.gold, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SocialEconomyCatalogs.giftCategories) { cat ->
                        FilterChip(selected = giftTab == cat, onClick = { giftTab = cat }, label = { Text(cat) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                val tabGifts = enabledGifts.filter { it.category == giftTab }.ifEmpty { enabledGifts }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabGifts, key = { it.id }) { gift ->
                        val sel = pickedGift.id == gift.id
                        LalaCard(
                            onClick = { pickedGift = gift },
                            borderColor = if (sel) brand.gold else MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.width(104.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(gift.emoji, style = MaterialTheme.typography.headlineSmall)
                                Text(gift.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${gift.coinCost} 🪙", style = MaterialTheme.typography.labelSmall, color = brand.gold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 10, 50).forEach { q ->
                            FilterChip(selected = qty == q, onClick = { qty = q }, label = { Text("x$q") })
                        }
                    }
                    Button(
                        onClick = {
                            if (onSendEconomyGift != null) {
                                onSendEconomyGift(pickedGift, qty)
                            } else {
                                onSendGift(
                                    GiftCatalogItem(pickedGift.id, pickedGift.name, pickedGift.category, pickedGift.coinCost, pickedGift.emoji),
                                    qty
                                )
                            }
                            showGiftSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoCta),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Text("Send (${pickedGift.coinCost * qty})", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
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
            // Top Header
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
                    text = "Live is over.",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                TextButton(onClick = onOpenStreamerCenter, modifier = Modifier.testTag("summary_streamer_center_btn")) {
                    Text("Streamer Center", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = LalaLuxuryColors.GoldBright)
                }
            }

            // Center Stats Card with Overlapping Avatar + LIVE Event Card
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
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xCC1E0A44),
                        border = BorderStroke(1.1.dp, Brush.linearGradient(listOf(LalaLuxuryColors.GoldBright, Color(0x99C89CFF)))),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 34.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 42.dp, bottom = 18.dp, start = 16.dp, end = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = room?.hostName ?: "Lala Creator",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )

                            // 2x2 Metrics Grid
                            Row(modifier = Modifier.fillMaxWidth()) {
                                SummaryMetricCell(formattedDuration, "Hours of Live Streaming", Modifier.weight(1f))
                                SummaryMetricCell("${room?.pointsEarned ?: 0}", "Points Earned", Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth()) {
                                SummaryMetricCell("${room?.newFollowers ?: 0}", "New Followers", Modifier.weight(1f))
                                SummaryMetricCell("${room?.viewerCount ?: 0}", "Viewers", Modifier.weight(1f))
                            }

                            Text(
                                text = "More Data >",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LalaLuxuryColors.GoldBright,
                                modifier = Modifier.clickable(onClick = onOpenStreamerCenter)
                            )
                        }
                    }

                    // Overlapping circular avatar with gold halo
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(2.2.dp, Brush.linearGradient(LalaLuxuryColors.GoldGradient), CircleShape)
                            .padding(2.dp)
                    ) {
                        ProfileThumbCircle(room?.coverUri, room?.hostName ?: "Host", 68.dp)
                    }
                }

                // LIVE Event card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xCC1E0A44),
                    border = BorderStroke(1.dp, Color(0x77C89CFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("LIVE Event", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("No events yet. Create one!", fontSize = 12.sp, color = Color(0xFFD8B4FE))
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient))
                                .border(0.9.dp, LalaLuxuryColors.GoldBright, RoundedCornerShape(20.dp))
                                .clickable { showCreateEvent = true }
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                                .testTag("summary_create_event_btn")
                        ) {
                            Text("Create", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            // Bottom Celebration Mascot & Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(LalaLuxuryColors.NeonMagenta, LalaLuxuryColors.RoyalPurple, Color(0xFF1A073E))))
                        .border(1.5.dp, Brush.linearGradient(LalaLuxuryColors.GoldGradient), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("👍", fontSize = 30.sp)
                }
                Text(
                    text = "Awesome stream! Can't wait for the next one!",
                    fontSize = 13.sp,
                    color = Color(0xFFE9D5FF),
                    textAlign = TextAlign.Center
                )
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

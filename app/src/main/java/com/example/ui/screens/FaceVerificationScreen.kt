package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import java.util.Date
import kotlinx.coroutines.launch
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.UserProfile
import com.example.data.faceverification.FaceBiometricCryptoEngine
import com.example.data.faceverification.FaceFrameQualityAnalyzer
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationPolicy
import com.example.data.faceverification.FaceVerificationRequest
import com.example.data.faceverification.FaceVerificationStatus
import com.example.data.faceverification.LivenessChallenge
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.FaceVerificationPalette
import com.example.ui.components.FaceVerificationStatusChip
import com.example.viewmodel.FaceVerificationUiState
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

private val ScannerBgTop = Color(0xFF070C18)
private val ScannerBgBottom = Color(0xFF0E172A)
private val ScannerCard = Color(0xFF131F38)
private val ScannerBorder = Color(0xFF24375C)
private val ScannerCyan = Color(0xFF38BDF8)
private val ScannerBlue = Color(0xFF1D9BF0)
private val ScannerGold = Color(0xFFD4AF37)

private enum class FaceVerifyStep {
    OVERVIEW,
    LIVE_SCAN,
    RESULT
}

/**
 * Camera-Only AI Face Verification & Anti-Spoof Liveness Screen.
 * - Step 1: Consent & Policy Overview (NO gallery upload allowed to prevent spoofing).
 * - Step 2: Live front-camera CameraX scan with real-time lighting/sharpness/glare ring +
 *           2-frame active liveness challenge (Neutral + Blink & Slight Head Turn).
 * - Step 3: Dual-model AI anti-spoof + two-threshold duplicate detection + device cap enforcement.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaceVerificationScreen(
    profile: UserProfile?,
    uiState: FaceVerificationUiState,
    myRequests: List<FaceVerificationRequest>,
    facePolicy: FaceVerificationPolicy = FaceVerificationPolicy(),
    roleContext: String = "account",
    mandatoryNotice: String? = null,
    onSubmitVerification: (
        profile: UserProfile,
        profilePhotoUri: Uri?,
        profilePhotoBitmap: Bitmap?,
        liveNeutralBitmap: Bitmap,
        liveChallengeBitmap: Bitmap,
        challenge: LivenessChallenge,
        isReplacementIntent: Boolean,
        appealReason: String,
        policy: FaceVerificationPolicy,
        roleContext: String
    ) -> Unit,
    onSubmitDuplicateAppeal: (requestId: String, appealReason: String) -> Unit,
    onResetUiState: () -> Unit,
    onCancelVerification: () -> Unit = onResetUiState,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val currentStatus = FaceVerificationStatus.fromCode(profile?.faceVerificationStatus)
    val hasVerifiedRecord = remember(myRequests) {
        myRequests.any { it.status.equals("verified", ignoreCase = true) }
    }
    val isCurrentlyVerified = profile?.hasActiveBlueTick() == true ||
        currentStatus == FaceVerificationStatus.VERIFIED ||
        hasVerifiedRecord

    val localVerifiedFaceFile = remember(profile?.userId, uiState) {
        val uid = profile?.userId?.takeIf { it.isNotBlank() }
        if (uid != null) java.io.File(context.filesDir, "verified_face_$uid.jpg").takeIf { it.exists() }
        else null
    }

    var step by remember { mutableStateOf(FaceVerifyStep.OVERVIEW) }
    var biometricConsentAccepted by remember { mutableStateOf(false) }
    var isReplacementMode by remember { mutableStateOf(false) }
    var replacementReason by remember { mutableStateOf("") }
    var appealReason by remember { mutableStateOf("") }

    val challenge = remember { LivenessChallenge.BLINK_AND_TURN }
    var liveNeutralBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var liveChallengeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scanStage by remember { mutableIntStateOf(0) } // 0 = neutral frame, 1 = blink & head-turn liveness frame
    var capturingFrame by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            cameraError = "Camera permission is required for live face verification and anti-spoof liveness detection."
        } else {
            cameraError = null
        }
    }

    val activeStep = if (
        uiState is FaceVerificationUiState.Processing ||
        uiState is FaceVerificationUiState.VerifiedSuccess ||
        uiState is FaceVerificationUiState.DuplicateDetected ||
        uiState is FaceVerificationUiState.CeoReviewPending ||
        uiState is FaceVerificationUiState.RetryNeeded ||
        uiState is FaceVerificationUiState.Error
    ) {
        FaceVerifyStep.RESULT
    } else {
        step
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ScannerBgTop, ScannerBgBottom)))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    ),
                    modifier = Modifier.statusBarsPadding(),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (activeStep == FaceVerifyStep.OVERVIEW) {
                                    onBack()
                                } else {
                                    onResetUiState()
                                    step = FaceVerifyStep.OVERVIEW
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("face_verify_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "AI Face Verification",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "One Face – One Account Identity Protection",
                                fontSize = 11.sp,
                                color = ScannerCyan,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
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
                        .widthIn(max = 640.dp)
                        .testTag("face_verification_screen"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Optional Mandatory Gate Notice (Account-Wide / Host / Agent / Live)
                    if (!mandatoryNotice.isNullOrBlank() && !isCurrentlyVerified) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ScannerGold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ScannerGold.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Security,
                                        contentDescription = null,
                                        tint = ScannerGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = mandatoryNotice,
                                        color = Color(0xFFFDE68A),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // When already verified and on OVERVIEW, display clean "Verified • Done" card with user's face photo + checkmark (no scanner!)
                    if (isCurrentlyVerified && activeStep == FaceVerifyStep.OVERVIEW) {
                        item {
                            val verifiedPhotoModel: Any? = localVerifiedFaceFile
                                ?: myRequests.firstOrNull { it.status.equals("verified", ignoreCase = true) }
                                    ?.profilePhotoUrl?.takeIf { it.isNotBlank() }
                                ?: profile?.avatarUri?.takeIf { it.isNotBlank() }
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color(0xFF0E1D28),
                                border = BorderStroke(1.3.dp, Color(0xFF22C55E).copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("face_verified_done_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        Box(
                                            modifier = Modifier
                                                .size(124.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1E293B))
                                                .border(3.dp, Color(0xFF22C55E), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (verifiedPhotoModel != null) {
                                                coil.compose.AsyncImage(
                                                    model = verifiedPhotoModel,
                                                    contentDescription = "Verified Face Photo",
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.FaceRetouchingNatural,
                                                    contentDescription = "Verified Face",
                                                    tint = Color(0xFF22C55E),
                                                    modifier = Modifier.size(56.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFF22C55E),
                                            border = BorderStroke(2.5.dp, Color(0xFF0E1D28)),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Verified",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFF22C55E).copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "VERIFIED • DONE",
                                            color = Color(0xFF4ADE80),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                        )
                                    }

                                    Text(
                                        text = "Face Verification Completed",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Your real-person identity is verified and locked to ${profile?.displayName?.ifBlank { "your account" } ?: "your account"} (ID: ${profile?.lalaId ?: "—"}). No further scan is needed.",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 19.sp
                                    )

                                    Button(
                                        onClick = onBack,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("face_verified_done_back_btn")
                                    ) {
                                        Text("Done", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    }
                                }
                            }
                        }

                        if (myRequests.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Verification Record",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(myRequests, key = { it.id.ifBlank { it.requestId } }) { req ->
                                UserVerificationRequestHistoryCard(request = req)
                            }
                        }
                    } else {
                        // Identity Status Header Card
                        item {
                            IdentityStatusHeaderCard(
                                profile = profile,
                                currentStatus = currentStatus,
                                isVerified = isCurrentlyVerified
                            )
                        }

                        // Step Progress Indicator
                        item {
                            VerificationStepProgressBar(activeStep = activeStep)
                        }

                        when (activeStep) {
                            FaceVerifyStep.OVERVIEW -> {
                                item {
                                    OverviewConsentCard(
                                        profile = profile,
                                        isCurrentlyVerified = isCurrentlyVerified,
                                        currentStatus = currentStatus,
                                        consentAccepted = biometricConsentAccepted,
                                        onConsentChanged = { biometricConsentAccepted = it },
                                        replacementReason = replacementReason,
                                        onReplacementReasonChanged = { replacementReason = it },
                                        onStartFirstRegistration = {
                                            isReplacementMode = false
                                            liveNeutralBitmap = null
                                            liveChallengeBitmap = null
                                            scanStage = 0
                                            cameraError = null
                                            onResetUiState()
                                            if (!hasCameraPermission) {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                            step = FaceVerifyStep.LIVE_SCAN
                                        },
                                        onStartReplacementRequest = {
                                            isReplacementMode = true
                                            liveNeutralBitmap = null
                                            liveChallengeBitmap = null
                                            scanStage = 0
                                            cameraError = null
                                            onResetUiState()
                                            if (!hasCameraPermission) {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                            step = FaceVerifyStep.LIVE_SCAN
                                        }
                                    )
                                }

                                if (myRequests.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = "My Verification History",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                    items(myRequests, key = { it.id.ifBlank { it.requestId } }) { req ->
                                        UserVerificationRequestHistoryCard(request = req)
                                    }
                                }
                            }

                        FaceVerifyStep.LIVE_SCAN -> {
                            item {
                                LiveFaceScanStepCard(
                                    hasCameraPermission = hasCameraPermission,
                                    cameraError = cameraError,
                                    scanStage = scanStage,
                                    challenge = challenge,
                                    minQuality = facePolicy.minQuality,
                                    capturingFrame = capturingFrame,
                                    liveNeutralBitmap = liveNeutralBitmap,
                                    liveChallengeBitmap = liveChallengeBitmap,
                                    onRequestPermission = {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    onCapturingChanged = { capturingFrame = it },
                                    onCameraError = { cameraError = it },
                                    onCapturedNeutral = { bmp ->
                                        liveNeutralBitmap = bmp
                                        scanStage = 1
                                        capturingFrame = false
                                    },
                                    onCapturedChallenge = { bmp ->
                                        liveChallengeBitmap = bmp
                                        capturingFrame = false
                                        val me = profile
                                        val neutralBmp = liveNeutralBitmap
                                        if (me != null && neutralBmp != null) {
                                            runCatching {
                                                val outFile = java.io.File(context.filesDir, "verified_face_${me.userId}.jpg")
                                                java.io.FileOutputStream(outFile).use { fos ->
                                                    neutralBmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                                                }
                                            }
                                            onSubmitVerification(
                                                me,
                                                null,
                                                null,
                                                neutralBmp,
                                                bmp,
                                                challenge,
                                                isReplacementMode,
                                                replacementReason,
                                                facePolicy,
                                                roleContext
                                            )
                                        } else {
                                            cameraError = "First scan frame missing. Please retake the scan."
                                        }
                                    },
                                    onRetake = {
                                        liveNeutralBitmap = null
                                        liveChallengeBitmap = null
                                        scanStage = 0
                                        cameraError = null
                                    },
                                    onBackToOverview = { step = FaceVerifyStep.OVERVIEW }
                                )
                            }
                        }

                        FaceVerifyStep.RESULT -> {
                            item {
                                VerificationResultCard(
                                    uiState = uiState,
                                    appealReason = appealReason,
                                    onAppealReasonChange = { appealReason = it },
                                    onSubmitDuplicateAppeal = { reqId ->
                                        onSubmitDuplicateAppeal(reqId, appealReason)
                                    },
                                    onCancelProcessing = {
                                        onCancelVerification()
                                        liveNeutralBitmap = null
                                        liveChallengeBitmap = null
                                        scanStage = 0
                                        step = FaceVerifyStep.LIVE_SCAN
                                    },
                                    onRetryScan = {
                                        onResetUiState()
                                        liveNeutralBitmap = null
                                        liveChallengeBitmap = null
                                        scanStage = 0
                                        step = FaceVerifyStep.LIVE_SCAN
                                    },
                                    onDone = {
                                        onResetUiState()
                                        onBack()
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
}

@Composable
private fun IdentityStatusHeaderCard(
    profile: UserProfile?,
    currentStatus: FaceVerificationStatus,
    isVerified: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ScannerCard,
        border = BorderStroke(1.dp, if (isVerified) ScannerBlue.copy(alpha = 0.65f) else ScannerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (isVerified) listOf(ScannerBlue, ScannerCyan)
                            else listOf(Color(0xFF1E3A5F), Color(0xFF0F2544))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVerified) Icons.Default.Verified else Icons.Default.FaceRetouchingNatural,
                    contentDescription = "Face Verification Badge",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile?.displayName?.ifBlank { "Lala User" } ?: "Lala User",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    BlueTickBadge(
                        blueTickVerified = profile?.blueTickVerified == true,
                        faceVerificationStatus = profile?.faceVerificationStatus,
                        size = 18.dp
                    )
                }
                Text(
                    text = "ID: ${profile?.lalaId?.ifBlank { "---" } ?: "---"} • Role: ${(profile?.role ?: "user").uppercase()}",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
                FaceVerificationStatusChip(
                    statusCode = currentStatus.code,
                    blueTickVerified = profile?.blueTickVerified == true,
                    darkSurface = true
                )
            }
        }
    }
}

@Composable
private fun VerificationStepProgressBar(activeStep: FaceVerifyStep) {
    val steps = listOf(
        FaceVerifyStep.OVERVIEW to "1. Consent",
        FaceVerifyStep.LIVE_SCAN to "2. Live Liveness",
        FaceVerifyStep.RESULT to "3. Verified"
    )
    val currentIdx = steps.indexOfFirst { it.first == activeStep }.coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEachIndexed { idx, (_, label) ->
            val done = idx <= currentIdx
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (done) ScannerCyan else ScannerBorder)
                )
                Text(
                    text = label,
                    color = if (done) ScannerCyan else Color(0xFF64748B),
                    fontSize = 10.sp,
                    fontWeight = if (done) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun OverviewConsentCard(
    profile: UserProfile?,
    isCurrentlyVerified: Boolean,
    currentStatus: FaceVerificationStatus,
    consentAccepted: Boolean,
    onConsentChanged: (Boolean) -> Unit,
    replacementReason: String,
    onReplacementReasonChanged: (String) -> Unit,
    onStartFirstRegistration: () -> Unit,
    onStartReplacementRequest: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ScannerCard,
        border = BorderStroke(1.dp, ScannerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isCurrentlyVerified) {
                    "Your Face Identity Is Verified"
                } else {
                    "Complete AI Face Verification"
                },
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )

            if (isCurrentlyVerified) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ScannerBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ScannerBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = "Blue Tick Active",
                            tint = ScannerBlue,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Face Verified & Blue Tick Active",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Your verified badge is displayed automatically next to your profile name and ID across the app.",
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Security Policy Highlights
            SecurityRuleRow(
                icon = Icons.Default.CameraAlt,
                title = "1. Live Front Camera Only (No Gallery Uploads)",
                desc = "Real-time lighting, sharpness, blink & head-turn checks block screenshots, printed photos, and video replays."
            )
            SecurityRuleRow(
                icon = Icons.Default.Lock,
                title = "2. Strict One Face – One Account Policy",
                desc = "Each person's face is verified against global duplicate & device caps across LALA LIVE."
            )
            SecurityRuleRow(
                icon = Icons.Default.Security,
                title = "3. Encrypted Biometrics & CEO Control",
                desc = "Facial templates are AES-256-GCM encrypted. Any face replacement or duplicate exception requires authorized CEO approval."
            )

            if (profile?.faceRegistrationBlocked == true || currentStatus == FaceVerificationStatus.REJECTED) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FaceVerificationPalette.DangerRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, FaceVerificationPalette.DangerRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = FaceVerificationPalette.DangerRed)
                        Text(
                            text = "Face registration on this account was rejected by the CEO. Any new submission will be sent directly to the CEO Admin Panel for manual review.",
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (isCurrentlyVerified || profile?.faceRegistrationBlocked == true) {
                OutlinedTextField(
                    value = replacementReason,
                    onValueChange = onReplacementReasonChanged,
                    label = {
                        Text(
                            if (isCurrentlyVerified) "Reason for Face Replacement (Sent to CEO)"
                            else "Reason for CEO Exception Review",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    },
                    placeholder = { Text("Explain why you need CEO approval...", color = Color(0xFF64748B)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = ScannerGold,
                        unfocusedBorderColor = ScannerBorder
                    ),
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("face_replacement_reason_input")
                )
            }

            // Mandatory Biometric Privacy Consent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0B1324))
                    .clickable { onConsentChanged(!consentAccepted) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = consentAccepted,
                    onCheckedChange = onConsentChanged,
                    colors = CheckboxDefaults.colors(
                        checkedColor = ScannerCyan,
                        uncheckedColor = Color(0xFF64748B),
                        checkmarkColor = ScannerBgTop
                    ),
                    modifier = Modifier.testTag("face_consent_checkbox")
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "I consent to encrypted AI facial liveness verification and the global One Face – One Account identity protection policy.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }

            if (isCurrentlyVerified) {
                Button(
                    onClick = onStartReplacementRequest,
                    enabled = consentAccepted && replacementReason.trim().length >= 5,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerGold,
                        contentColor = Color(0xFF141008)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("face_request_replacement_btn")
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Request Face Replacement (CEO Approval)", fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = {
                        if (profile?.faceRegistrationBlocked == true) {
                            onStartReplacementRequest()
                        } else {
                            onStartFirstRegistration()
                        }
                    },
                    enabled = consentAccepted && (profile?.faceRegistrationBlocked != true || replacementReason.trim().length >= 5),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("face_start_verification_btn")
                ) {
                    Icon(Icons.Default.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (profile?.faceRegistrationBlocked == true) {
                            "Submit CEO Appeal Scan"
                        } else {
                            "Start Face Verification"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SecurityRuleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ScannerCyan.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = ScannerCyan, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = desc, color = Color(0xFF94A3B8), fontSize = 11.5.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun LiveFaceScanStepCard(
    hasCameraPermission: Boolean,
    cameraError: String?,
    scanStage: Int,
    challenge: LivenessChallenge,
    minQuality: Double,
    capturingFrame: Boolean,
    liveNeutralBitmap: Bitmap?,
    liveChallengeBitmap: Bitmap?,
    onRequestPermission: () -> Unit,
    onCapturingChanged: (Boolean) -> Unit,
    onCameraError: (String?) -> Unit,
    onCapturedNeutral: (Bitmap) -> Unit,
    onCapturedChallenge: (Bitmap) -> Unit,
    onRetake: () -> Unit,
    onBackToOverview: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var liveQualityReport by remember { mutableStateOf<FaceFrameQualityAnalyzer.FrameQualityReport?>(null) }

    val scanAnim = rememberInfiniteTransition(label = "biometric_scan_line")
    val scanLineY by scanAnim.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.84f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line_y"
    )

    val hudColor = when {
        liveQualityReport == null -> if (scanStage == 0) ScannerCyan else ScannerGold
        liveQualityReport?.isAcceptable == true -> FaceVerificationPalette.EmeraldOk
        liveQualityReport?.outcomeCode == "too_dark" -> FaceVerificationPalette.DangerRed
        else -> FaceVerificationPalette.WarningAmber
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ScannerCard,
        border = BorderStroke(1.dp, ScannerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (scanStage == 0) "Live Scan 1 of 2 — Neutral Face" else "Live Scan 2 of 2 — Active Liveness",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (scanStage == 0) ScannerCyan.copy(alpha = 0.14f) else ScannerGold.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, if (scanStage == 0) ScannerCyan.copy(alpha = 0.5f) else ScannerGold.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (scanStage == 0) {
                        "Center your real face inside the oval, look straight ahead in good lighting, and tap Capture."
                    } else {
                        "Active Liveness Challenge: ${challenge.instruction}, then tap Complete Verification."
                    },
                    color = if (scanStage == 0) Color(0xFFBAE6FD) else Color(0xFFFDE68A),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            if (!hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.85f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF091120))
                        .border(1.dp, ScannerBorder, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = ScannerCyan, modifier = Modifier.size(44.dp))
                        Text(
                            text = "Front Camera Access Required",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Grant camera access so LALA LIVE can verify your live face and block fake photos or videos.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = ScannerBlue),
                            modifier = Modifier.testTag("face_grant_camera_btn")
                        ) {
                            Text("Allow Camera Access", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // Live CameraX Preview + Real-Time Quality ImageAnalysis + Biometric Oval Reticle
                val previewView = remember(context) {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                DisposableEffect(lifecycleOwner, previewView, minQuality) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    var boundProvider: ProcessCameraProvider? = null
                    val mainExecutor = ContextCompat.getMainExecutor(context)
                    val analysisExecutor = Executors.newSingleThreadExecutor()
                    val lastAnalyzedMs = AtomicLong(0L)

                    cameraProviderFuture.addListener({
                        runCatching {
                            val provider = cameraProviderFuture.get()
                            boundProvider = provider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val resolutionSelector = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    androidx.camera.core.resolutionselector.ResolutionStrategy(
                                        android.util.Size(960, 1280),
                                        androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .setResolutionSelector(resolutionSelector)
                                .setJpegQuality(85)
                                .build()
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build().also { analyzer ->
                                    analyzer.setAnalyzer(analysisExecutor) { image ->
                                        try {
                                            val now = System.currentTimeMillis()
                                            if (now - lastAnalyzedMs.get() >= 350L) {
                                                lastAnalyzedMs.set(now)
                                                val yPlane = image.planes.firstOrNull()
                                                if (yPlane != null) {
                                                    val report = FaceFrameQualityAnalyzer.analyzeYPlane(
                                                        yBuffer = yPlane.buffer,
                                                        rowStride = yPlane.rowStride,
                                                        pixelStride = yPlane.pixelStride,
                                                        width = image.width,
                                                        height = image.height,
                                                        minQuality = minQuality
                                                    )
                                                    mainExecutor.execute {
                                                        liveQualityReport = report
                                                    }
                                                }
                                            }
                                        } catch (_: Throwable) {
                                        } finally {
                                            runCatching { image.close() }
                                        }
                                    }
                                }
                            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                            imageCapture = capture
                            onCameraError(null)
                        }.onFailure { err ->
                            Log.e("FaceScanCamera", "CameraX bind failed", err)
                            onCameraError("Could not start live camera: ${err.message}")
                        }
                    }, mainExecutor)

                    onDispose {
                        runCatching { boundProvider?.unbindAll() }
                        runCatching { analysisExecutor.shutdown() }
                        imageCapture = null
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.82f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .border(2.5.dp, hudColor, RoundedCornerShape(20.dp))
                        .testTag("face_live_camera_viewport")
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Biometric Face Oval & Animated Scan Beam Overlay
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ovalW = size.width * 0.66f
                        val ovalH = size.height * 0.68f
                        val left = (size.width - ovalW) / 2f
                        val top = (size.height - ovalH) / 2f

                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.24f),
                            size = size,
                            cornerRadius = CornerRadius(20f, 20f)
                        )
                        drawOval(
                            color = hudColor,
                            topLeft = Offset(left, top),
                            size = Size(ovalW, ovalH),
                            style = Stroke(width = 4.dp.toPx())
                        )
                        val beamY = top + (ovalH * scanLineY)
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, hudColor, Color.White, hudColor, Color.Transparent),
                                startX = left,
                                endX = left + ovalW
                            ),
                            start = Offset(left + 12f, beamY),
                            end = Offset(left + ovalW - 12f, beamY),
                            strokeWidth = 3.dp.toPx()
                        )
                    }

                    // Top live stage indicator pill
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = if (scanStage == 0) "● NEUTRAL FRAME" else "● BLINK & HEAD-TURN CHECK",
                            color = if (scanStage == 0) ScannerCyan else ScannerGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // Bottom real-time on-device quality guidance pill
                    liveQualityReport?.let { report ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, hudColor.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp, start = 12.dp, end = 12.dp)
                        ) {
                            Text(
                                text = "${if (report.isAcceptable) "✓" else "!"} ${report.guidance} (${(report.qualityScore * 100).roundToInt()}%)",
                                color = if (report.isAcceptable) FaceVerificationPalette.EmeraldOk else Color(0xFFFDE68A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (capturingFrame) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ScannerCyan)
                        }
                    }
                }
            }

            // Thumbnails of captured frames
            if (liveNeutralBitmap != null || liveChallengeBitmap != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    liveNeutralBitmap?.let { bmp ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Neutral Live Capture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.5.dp, ScannerCyan, RoundedCornerShape(10.dp))
                            )
                            Text("Frame 1 ✓", color = ScannerCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    liveChallengeBitmap?.let { bmp ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Liveness Capture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.5.dp, ScannerGold, RoundedCornerShape(10.dp))
                            )
                            Text("Frame 2 ✓", color = ScannerGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!cameraError.isNullOrBlank()) {
                Text(
                    text = cameraError,
                    color = FaceVerificationPalette.DangerRed,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            // Capture Button
            Button(
                onClick = {
                    val cap = imageCapture
                    if (cap == null) {
                        onCameraError("Camera is initializing. Please wait a moment and try again.")
                        return@Button
                    }
                    onCapturingChanged(true)
                    onCameraError(null)
                    val mainExecutor = ContextCompat.getMainExecutor(context)
                    val bgExecutor = Executors.newSingleThreadExecutor()
                    cap.takePicture(
                        bgExecutor,
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bmp = try {
                                    com.example.core.SafeBitmapLoader.imageProxyToSafeDownscaledBitmap(
                                        image = image,
                                        maxEdgePx = 640
                                    )
                                } finally {
                                    runCatching { image.close() }
                                    runCatching { bgExecutor.shutdown() }
                                }
                                mainExecutor.execute {
                                    if (bmp == null) {
                                        onCapturingChanged(false)
                                        onCameraError("Could not process camera frame. Please try again.")
                                        return@execute
                                    }
                                    if (scanStage == 0) {
                                        onCapturedNeutral(bmp)
                                    } else {
                                        onCapturedChallenge(bmp)
                                    }
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                runCatching { bgExecutor.shutdown() }
                                mainExecutor.execute {
                                    onCapturingChanged(false)
                                    onCameraError("Capture failed: ${exception.message}")
                                }
                            }
                        }
                    )
                },
                enabled = hasCameraPermission && !capturingFrame && imageCapture != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (scanStage == 0) ScannerBlue else ScannerGold,
                    contentColor = if (scanStage == 0) Color.White else Color(0xFF141008)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("face_capture_frame_btn")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (scanStage == 0) "Capture Live Face (1/2)" else "Complete Liveness & Verify (2/2)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToOverview,
                    border = BorderStroke(1.dp, ScannerBorder),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text("Back", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onRetake,
                    border = BorderStroke(1.dp, ScannerBorder),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = ScannerCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset Scan", color = ScannerCyan, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun VerificationResultCard(
    uiState: FaceVerificationUiState,
    appealReason: String,
    onAppealReasonChange: (String) -> Unit,
    onSubmitDuplicateAppeal: (String) -> Unit,
    onCancelProcessing: () -> Unit,
    onRetryScan: () -> Unit,
    onDone: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ScannerCard,
        border = BorderStroke(1.dp, ScannerBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("face_verification_result_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (uiState) {
                is FaceVerificationUiState.Processing -> {
                    var elapsedSeconds by remember(uiState.startedAtMillis) { mutableIntStateOf(0) }
                    LaunchedEffect(uiState.startedAtMillis) {
                        while (true) {
                            elapsedSeconds = ((System.currentTimeMillis() - uiState.startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
                            kotlinx.coroutines.delay(1000L)
                        }
                    }
                    CircularProgressIndicator(
                        color = ScannerCyan,
                        strokeWidth = 4.dp,
                        modifier = Modifier.size(56.dp)
                    )
                    FaceVerificationStatusChip(
                        statusCode = FaceVerificationStatus.PROCESSING.code,
                        darkSurface = true
                    )
                    val fraction = (uiState.stepIndex.toFloat() / uiState.totalSteps.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = ScannerCyan,
                        trackColor = Color(0xFF1E293B),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = uiState.stepLabel,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Elapsed: ${elapsedSeconds}s • Auto-timeout guard active",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    OutlinedButton(
                        onClick = onCancelProcessing,
                        border = BorderStroke(1.dp, FaceVerificationPalette.DangerRed.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("face_cancel_processing_btn")
                    ) {
                        Text("Cancel & Retake Scan", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold)
                    }
                }

                is FaceVerificationUiState.VerifiedSuccess -> {
                    val verifiedTimeStr = remember(uiState.verifiedAtMillis) {
                        SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date(uiState.verifiedAtMillis))
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(ScannerBlue.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Face Verified Blue Tick",
                            tint = ScannerBlue,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                    Text(
                        text = "Verified",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("face_verified_final_title")
                    )
                    BlueTickBadge(
                        blueTickVerified = true,
                        faceVerificationStatus = FaceVerificationStatus.VERIFIED.code,
                        showLabel = true,
                        size = 18.dp
                    )
                    Text(
                        text = "Your Face Identification is now unlocked and your Blue Tick badge is active on your account.",
                        color = Color(0xFFBAE6FD),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    if (uiState.verificationId.isNotBlank()) {
                        Text(
                            text = "Verification ID: ${uiState.verificationId} • $verifiedTimeStr",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricMiniBox(
                            label = "Identity Match",
                            value = "${(uiState.matchScore * 100).roundToInt()}%",
                            accent = ScannerCyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniBox(
                            label = "Liveness Score",
                            value = "${(uiState.livenessScore * 100).roundToInt()}%",
                            accent = FaceVerificationPalette.EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = onDone,
                        colors = ButtonDefaults.buttonColors(containerColor = ScannerBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("face_verified_done_btn")
                    ) {
                        Text("Back to Profile", fontWeight = FontWeight.ExtraBold)
                    }
                }

                is FaceVerificationUiState.DuplicateDetected -> {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(FaceVerificationPalette.DangerRed.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Duplicate Face Detected",
                            tint = FaceVerificationPalette.DangerRed,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    FaceVerificationStatusChip(
                        statusCode = FaceVerificationStatus.DUPLICATE_DETECTED.code,
                        darkSurface = true
                    )
                    // Exact mandatory error message from specification
                    Text(
                        text = FaceBiometricCryptoEngine.EXACT_DUPLICATE_REJECTION_MESSAGE,
                        color = Color(0xFFFCA5A5),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("duplicate_face_exact_message")
                    )
                    Text(
                        text = "One Face – One Account Policy: Your biometric geometry matched an existing verified identity (${(uiState.similarityScore * 100).roundToInt()}% match). Creating multiple accounts with the same face is not permitted.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    OutlinedTextField(
                        value = appealReason,
                        onValueChange = onAppealReasonChange,
                        label = { Text("Request CEO Exception / Manual Review", color = Color(0xFF94A3B8), fontSize = 12.sp) },
                        placeholder = { Text("Explain why you need CEO approval...", color = Color(0xFF64748B)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = ScannerGold,
                            unfocusedBorderColor = ScannerBorder
                        ),
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("duplicate_appeal_reason_input")
                    )
                    Button(
                        onClick = { onSubmitDuplicateAppeal(uiState.requestId) },
                        enabled = appealReason.trim().length >= 5,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ScannerGold,
                            contentColor = Color(0xFF141008)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_ceo_appeal_btn")
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send Appeal to CEO Admin Panel", fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedButton(
                        onClick = onDone,
                        border = BorderStroke(1.dp, ScannerBorder),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Close", color = Color(0xFFCBD5E1))
                    }
                }

                is FaceVerificationUiState.CeoReviewPending -> {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(ScannerGold.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "CEO Approval Required",
                            tint = ScannerGold,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    FaceVerificationStatusChip(
                        statusCode = FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                        darkSurface = true
                    )
                    Text(
                        text = uiState.requestType.displayLabel,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = uiState.message,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onDone,
                        colors = ButtonDefaults.buttonColors(containerColor = ScannerGold, contentColor = Color(0xFF141008)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Return to Profile", fontWeight = FontWeight.ExtraBold)
                    }
                }

                is FaceVerificationUiState.RetryNeeded -> {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Verification Retry Needed",
                        tint = FaceVerificationPalette.WarningAmber,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        text = "Verification Did Not Pass",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = uiState.reason,
                        color = Color(0xFFFDE68A),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRetryScan,
                        colors = ButtonDefaults.buttonColors(containerColor = ScannerBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("face_retry_live_scan_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Retake Live Scan", fontWeight = FontWeight.Bold)
                    }
                }

                is FaceVerificationUiState.Error -> {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Verification Error",
                        tint = FaceVerificationPalette.DangerRed,
                        modifier = Modifier.size(50.dp)
                    )
                    Text(
                        text = "Verification Interrupted",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = uiState.message,
                        color = Color(0xFFFCA5A5),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRetryScan,
                        colors = ButtonDefaults.buttonColors(containerColor = ScannerBlue),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Try Again", fontWeight = FontWeight.Bold)
                    }
                }

                FaceVerificationUiState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun MetricMiniBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0A1222),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(text = label, color = Color(0xFF94A3B8), fontSize = 11.sp)
        }
    }
}

@Composable
private fun UserVerificationRequestHistoryCard(request: FaceVerificationRequest) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US) }
    val dateLabel = request.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now"
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ScannerCard,
        border = BorderStroke(1.dp, ScannerBorder),
        modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = FaceRequestType.fromCode(request.requestType).displayLabel,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                FaceVerificationStatusChip(
                    statusCode = request.status,
                    blueTickVerified = request.status == FaceVerificationStatus.VERIFIED.code,
                    darkSurface = true
                )
            }
            Text(
                text = "$dateLabel • Match ${(request.matchScore * 100).roundToInt()}% • Liveness ${(request.livenessScore * 100).roundToInt()}%",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
            if (!request.ceoDecisionNote.isNullOrBlank()) {
                Text(
                    text = "CEO Note: ${request.ceoDecisionNote}",
                    color = ScannerGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            } else if (request.reason.isNotBlank()) {
                Text(
                    text = request.reason,
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.5.sp
                )
            }
        }
    }
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? =
    com.example.core.SafeBitmapLoader.decodeSoftwareBitmapFromUri(context, uri, maxEdgePx = 960)

private fun imageProxyToUprightBitmap(image: ImageProxy): Bitmap? =
    com.example.core.SafeBitmapLoader.imageProxyToSafeDownscaledBitmap(image, maxEdgePx = 960)

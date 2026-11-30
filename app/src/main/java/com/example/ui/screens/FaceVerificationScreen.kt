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
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationRequest
import com.example.data.faceverification.FaceVerificationStatus
import com.example.data.faceverification.LivenessChallenge
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.FaceVerificationPalette
import com.example.ui.components.FaceVerificationStatusChip
import com.example.viewmodel.FaceVerificationUiState
import java.text.SimpleDateFormat
import java.util.Locale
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
    UPLOAD_PHOTO,
    LIVE_SCAN,
    RESULT
}

/**
 * Advanced AI-Based Face Verification & Identity Protection Screen.
 * - Step 1: Upload a real profile photograph via zero-permission Android Photo Picker.
 * - Step 2: Live front-camera CameraX scan with biometric HUD reticle & 2-frame liveness challenge.
 * - Step 3: Real-time AI comparison (Firebase AI Logic `gemini-3.8-flash`) + global One Face – One Account check.
 * - Automatically activates `Face Verified` status & Blue Tick badge on clean first-time verification.
 * - Routes face replacements, blocked accounts, and duplicate appeals directly to the CEO Admin Panel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaceVerificationScreen(
    profile: UserProfile?,
    uiState: FaceVerificationUiState,
    myRequests: List<FaceVerificationRequest>,
    onSubmitVerification: (
        profile: UserProfile,
        profilePhotoUri: Uri?,
        profilePhotoBitmap: Bitmap,
        liveNeutralBitmap: Bitmap,
        liveChallengeBitmap: Bitmap,
        challenge: LivenessChallenge,
        isReplacementIntent: Boolean,
        appealReason: String
    ) -> Unit,
    onSubmitDuplicateAppeal: (requestId: String, appealReason: String) -> Unit,
    onResetUiState: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentStatus = FaceVerificationStatus.fromCode(profile?.faceVerificationStatus)
    val isCurrentlyVerified = profile?.hasActiveBlueTick() == true

    var step by remember { mutableStateOf(FaceVerifyStep.OVERVIEW) }
    var biometricConsentAccepted by remember { mutableStateOf(false) }
    var isReplacementMode by remember { mutableStateOf(false) }
    var replacementReason by remember { mutableStateOf("") }
    var appealReason by remember { mutableStateOf("") }

    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pickedPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoDecodeError by remember { mutableStateOf<String?>(null) }
    var decodingPickedPhoto by remember { mutableStateOf(false) }

    val challenge = remember { LivenessChallenge.entries.random() }
    var liveNeutralBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var liveChallengeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scanStage by remember { mutableIntStateOf(0) } // 0 = neutral frame, 1 = challenge frame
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
            cameraError = "Camera permission is required for live face verification and liveness detection."
        } else {
            cameraError = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            photoDecodeError = null
            decodingPickedPhoto = true
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val decoded = com.example.core.SafeBitmapLoader.decodeSoftwareBitmapFromUri(
                    context = context,
                    uri = uri,
                    maxEdgePx = 960
                )
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    decodingPickedPhoto = false
                    if (decoded != null) {
                        pickedPhotoBitmap = decoded
                        photoDecodeError = null
                    } else {
                        photoDecodeError = "Could not load selected photograph. Please pick a clear JPG or PNG photo."
                    }
                }
            }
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
                                        onResetUiState()
                                        step = FaceVerifyStep.UPLOAD_PHOTO
                                    },
                                    onStartReplacementRequest = {
                                        isReplacementMode = true
                                        onResetUiState()
                                        step = FaceVerifyStep.UPLOAD_PHOTO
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

                        FaceVerifyStep.UPLOAD_PHOTO -> {
                            item {
                                UploadProfilePhotoStepCard(
                                    pickedPhotoBitmap = pickedPhotoBitmap,
                                    photoDecodeError = photoDecodeError,
                                    isReplacementMode = isReplacementMode,
                                    onPickPhoto = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onProceedToLiveScan = {
                                        liveNeutralBitmap = null
                                        liveChallengeBitmap = null
                                        scanStage = 0
                                        cameraError = null
                                        if (!hasCameraPermission) {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                        step = FaceVerifyStep.LIVE_SCAN
                                    },
                                    onBackStep = { step = FaceVerifyStep.OVERVIEW }
                                )
                            }
                        }

                        FaceVerifyStep.LIVE_SCAN -> {
                            item {
                                LiveFaceScanStepCard(
                                    hasCameraPermission = hasCameraPermission,
                                    cameraError = cameraError,
                                    scanStage = scanStage,
                                    challenge = challenge,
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
                                        val profBmp = pickedPhotoBitmap
                                        val neutralBmp = liveNeutralBitmap
                                        if (me != null && profBmp != null && neutralBmp != null) {
                                            onSubmitVerification(
                                                me,
                                                pickedPhotoUri,
                                                profBmp,
                                                neutralBmp,
                                                bmp,
                                                challenge,
                                                isReplacementMode,
                                                replacementReason
                                            )
                                        }
                                    },
                                    onRetake = {
                                        liveNeutralBitmap = null
                                        liveChallengeBitmap = null
                                        scanStage = 0
                                        cameraError = null
                                    },
                                    onBackToPhoto = { step = FaceVerifyStep.UPLOAD_PHOTO }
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
                                    onRetryScan = {
                                        onResetUiState()
                                        liveNeutralBitmap = null
                                        liveChallengeBitmap = null
                                        scanStage = 0
                                        step = FaceVerifyStep.LIVE_SCAN
                                    },
                                    onChangePhoto = {
                                        onResetUiState()
                                        step = FaceVerifyStep.UPLOAD_PHOTO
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
        FaceVerifyStep.OVERVIEW to "1. Policy",
        FaceVerifyStep.UPLOAD_PHOTO to "2. Real Photo",
        FaceVerifyStep.LIVE_SCAN to "3. Live Scan",
        FaceVerifyStep.RESULT to "4. Verified"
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
                icon = Icons.Default.PhotoLibrary,
                title = "1. Real Profile Photo + Live Camera Scan",
                desc = "AI compares your uploaded real photograph with a real-time liveness scan to block fake photos or video replays."
            )
            SecurityRuleRow(
                icon = Icons.Default.Lock,
                title = "2. Strict One Face – One Account Policy",
                desc = "Each person's face can only be registered with one account globally across LALA LIVE, regardless of Gmail or phone."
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
private fun UploadProfilePhotoStepCard(
    pickedPhotoBitmap: Bitmap?,
    photoDecodeError: String?,
    isReplacementMode: Boolean,
    onPickPhoto: () -> Unit,
    onProceedToLiveScan: () -> Unit,
    onBackStep: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ScannerCard,
        border = BorderStroke(1.dp, ScannerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isReplacementMode) "Step 1: Upload New Real Photo" else "Step 1: Upload Your Real Profile Photo",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Upload a clear, unedited front-facing photo of your real face. Avoid heavy filters, sunglasses, or group photos.",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )

            Box(
                modifier = Modifier
                    .size(176.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A1222))
                    .border(
                        width = 2.5.dp,
                        brush = Brush.linearGradient(listOf(ScannerCyan, ScannerBlue)),
                        shape = CircleShape
                    )
                    .clickable(onClick = onPickPhoto)
                    .testTag("face_upload_photo_preview"),
                contentAlignment = Alignment.Center
            ) {
                if (pickedPhotoBitmap != null) {
                    Image(
                        bitmap = pickedPhotoBitmap.asImageBitmap(),
                        contentDescription = "Selected Profile Photograph",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Select Real Profile Photo",
                            tint = ScannerCyan,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Tap to Upload Photo",
                            color = ScannerCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!photoDecodeError.isNullOrBlank()) {
                Text(
                    text = photoDecodeError,
                    color = FaceVerificationPalette.DangerRed,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = onPickPhoto,
                border = BorderStroke(1.dp, ScannerCyan.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("face_choose_photo_btn")
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = ScannerCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (pickedPhotoBitmap != null) "Change Profile Photo" else "Select Real Profile Photo",
                    color = ScannerCyan,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackStep,
                    border = BorderStroke(1.dp, ScannerBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.4f)
                        .height(50.dp)
                ) {
                    Text("Back", color = Color(0xFFCBD5E1))
                }
                Button(
                    onClick = onProceedToLiveScan,
                    enabled = pickedPhotoBitmap != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.6f)
                        .height(50.dp)
                        .testTag("face_continue_to_live_scan_btn")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Next: Live Scan", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun LiveFaceScanStepCard(
    hasCameraPermission: Boolean,
    cameraError: String?,
    scanStage: Int,
    challenge: LivenessChallenge,
    capturingFrame: Boolean,
    liveNeutralBitmap: Bitmap?,
    liveChallengeBitmap: Bitmap?,
    onRequestPermission: () -> Unit,
    onCapturingChanged: (Boolean) -> Unit,
    onCameraError: (String?) -> Unit,
    onCapturedNeutral: (Bitmap) -> Unit,
    onCapturedChallenge: (Bitmap) -> Unit,
    onRetake: () -> Unit,
    onBackToPhoto: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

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
                text = if (scanStage == 0) "Live Scan 1 of 2 — Neutral Face" else "Live Scan 2 of 2 — Liveness Challenge",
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
                        "Liveness Challenge: ${challenge.instruction}, then tap Complete Verification."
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
                // Live CameraX Preview with Biometric Oval Reticle & Animated Scan Beam
                val previewView = remember(context) {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                DisposableEffect(lifecycleOwner, previewView) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    var boundProvider: ProcessCameraProvider? = null
                    val executor = ContextCompat.getMainExecutor(context)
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
                                .setJpegQuality(82)
                                .build()
                            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                            imageCapture = capture
                            onCameraError(null)
                        }.onFailure { err ->
                            Log.e("FaceScanCamera", "CameraX bind failed", err)
                            onCameraError("Could not start live camera: ${err.message}")
                        }
                    }, executor)

                    onDispose {
                        runCatching { boundProvider?.unbindAll() }
                        imageCapture = null
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.82f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .border(2.dp, if (scanStage == 0) ScannerCyan else ScannerGold, RoundedCornerShape(20.dp))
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
                        val hudColor = if (scanStage == 0) ScannerCyan else ScannerGold

                        // Subtle dark vignette frame
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.25f),
                            size = size,
                            cornerRadius = CornerRadius(20f, 20f)
                        )
                        // Oval face guide
                        drawOval(
                            color = hudColor,
                            topLeft = Offset(left, top),
                            size = Size(ovalW, ovalH),
                            style = Stroke(width = 4.dp.toPx())
                        )
                        // Animated horizontal biometric laser scan line inside the oval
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

                    // Live stage indicator pill at top
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = if (scanStage == 0) "● NEUTRAL FRAME" else "● LIVENESS CHECK",
                            color = if (scanStage == 0) ScannerCyan else ScannerGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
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
                    val bgExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
                    cap.takePicture(
                        bgExecutor,
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bmp = try {
                                    com.example.core.SafeBitmapLoader.imageProxyToSafeDownscaledBitmap(
                                        image = image,
                                        maxEdgePx = 960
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
                    onClick = onBackToPhoto,
                    border = BorderStroke(1.dp, ScannerBorder),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text("Change Photo", color = Color(0xFFCBD5E1), fontSize = 12.sp)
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
    onRetryScan: () -> Unit,
    onChangePhoto: () -> Unit,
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
                    CircularProgressIndicator(
                        color = ScannerCyan,
                        strokeWidth = 4.dp,
                        modifier = Modifier.size(56.dp)
                    )
                    FaceVerificationStatusChip(
                        statusCode = FaceVerificationStatus.PROCESSING.code,
                        darkSurface = true
                    )
                    Text(
                        text = uiState.stepLabel,
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }

                is FaceVerificationUiState.VerifiedSuccess -> {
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
                        text = "Face Verified!",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    BlueTickBadge(
                        blueTickVerified = true,
                        faceVerificationStatus = FaceVerificationStatus.VERIFIED.code,
                        showLabel = true,
                        size = 18.dp
                    )
                    Text(
                        text = "Your Blue Tick verification badge is now active on your profile and User ID.",
                        color = Color(0xFFBAE6FD),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onChangePhoto,
                            border = BorderStroke(1.dp, ScannerBorder),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Change Photo", color = Color(0xFFCBD5E1))
                        }
                        Button(
                            onClick = onRetryScan,
                            colors = ButtonDefaults.buttonColors(containerColor = ScannerBlue),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Retake Live Scan", fontWeight = FontWeight.Bold)
                        }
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

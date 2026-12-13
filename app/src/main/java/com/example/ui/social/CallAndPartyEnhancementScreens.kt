package com.example.ui.social

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.view.TextureView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.CallSession
import com.example.live.zego.ZegoSessionUiState
import com.example.ui.components.ZegoLocalPreviewSurface
import com.example.ui.components.ZegoRemoteVideoSurface
import com.example.ui.components.ZegoRtcStatusChip
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun IncomingCallOverlay(
    call: CallSession,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    DisposableEffect(call.id) {
        com.example.calling.CallRingtoneController.startRinging(context, call.id) {
            onReject()
        }
        onDispose {
            com.example.calling.CallRingtoneController.stopRinging()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF14101D),
        border = BorderStroke(1.2.dp, Color(0xFFF5C451).copy(alpha = 0.65f)),
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .statusBarsPadding()
            .testTag("incoming_call_overlay")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFF5C451), Color(0xFFB45309)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (call.callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                    contentDescription = "Incoming call",
                    tint = Color(0xFF141008),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Incoming ${if (call.callType == "video") "Video" else "Audio"} Call",
                    color = Color(0xFFF5C451),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(call.callerName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (call.coinsPerMinute > 0) {
                    val unit = if (call.billingMode == "per_call") "call" else "min"
                    val earnTag = if (call.receiverRewardPercent > 0) " • Earn ${call.receiverRewardPercent}%" else ""
                    Text(
                        "${call.coinsPerMinute} Coins/$unit$earnTag",
                        color = Color(0xFFA7F3D0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            IconButton(
                onClick = {
                    com.example.calling.CallRingtoneController.stopRinging()
                    onReject()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .testTag("reject_call_btn")
            ) {
                Icon(Icons.Default.CallEnd, contentDescription = "Reject Call", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    com.example.calling.CallRingtoneController.stopRinging()
                    onAccept()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981))
                    .testTag("accept_call_btn")
            ) {
                Icon(Icons.Default.Call, contentDescription = "Accept Call", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun ActiveCallScreen(
    call: CallSession,
    myUid: String,
    onEndCall: (Int) -> Unit,
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    onJoinZegoCall: (callId: String, isVideo: Boolean, cameraEnabled: Boolean, micMuted: Boolean) -> Unit = { _, _, _, _ -> },
    onLeaveZegoCall: (callId: String) -> Unit = {},
    onBindLocalVideo: (TextureView) -> Unit = {},
    onUnbindLocalVideo: (TextureView) -> Unit = {},
    onBindRemoteVideo: (String, TextureView) -> Unit = { _, _ -> },
    onUnbindRemoteVideo: (String, TextureView) -> Unit = { _, _ -> },
    onSetMicMuted: (Boolean) -> Unit = {},
    onSetSpeakerRoute: (Boolean) -> Unit = {},
    onSetCameraEnabled: (Boolean) -> Unit = {},
    onSwitchCamera: (Boolean) -> Unit = {},
    onChargeCallInterval: (CallSession, Int) -> Unit = { _, _ -> },
    myCoinsBalance: Long = 0L,
    onOpenInCallGift: (peerUid: String, peerName: String) -> Unit = { _, _ -> },
    onQuickTopUpCoins: () -> Unit = {}
) {
    BackHandler { /* require End Call button to prevent accidental hangup */ }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isVideo = call.callType == "video"
    val peerName = if (call.callerUid == myUid) call.calleeName else call.callerName

    var micMuted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(isVideo) }
    var cameraEnabled by remember { mutableStateOf(isVideo) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var networkLabel by remember { mutableStateOf(readNetworkQuality(context)) }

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

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { map ->
        hasAudioPerm = map[Manifest.permission.RECORD_AUDIO] ?: hasAudioPerm
        hasCameraPerm = map[Manifest.permission.CAMERA] ?: hasCameraPerm
    }

    // Ensure ringtone is always stopped when ActiveCallScreen opens, manage AudioManager routing & ZegoCloud cleanup
    DisposableEffect(call.id) {
        com.example.calling.CallRingtoneController.stopRinging()
        val audioManager = runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager }.getOrNull()
        runCatching {
            audioManager?.mode = android.media.AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = speakerOn
        }
        onDispose {
            onLeaveZegoCall(call.id)
            runCatching {
                audioManager?.isMicrophoneMute = false
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = false
                audioManager?.mode = android.media.AudioManager.MODE_NORMAL
            }
        }
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasAudioPerm) needed.add(Manifest.permission.RECORD_AUDIO)
        if (isVideo && !hasCameraPerm) needed.add(Manifest.permission.CAMERA)
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    // Connect 1-on-1 call to ZegoCloud Express RTC room once microphone permission is granted
    LaunchedEffect(call.id, hasAudioPerm, hasCameraPerm) {
        if (hasAudioPerm) {
            onJoinZegoCall(call.id, isVideo, isVideo && cameraEnabled && hasCameraPerm, micMuted)
            onSetSpeakerRoute(speakerOn)
        }
    }

    LaunchedEffect(micMuted, speakerOn) {
        onSetMicMuted(micMuted)
        onSetSpeakerRoute(speakerOn)
        val audioManager = runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager }.getOrNull()
        runCatching {
            audioManager?.isMicrophoneMute = micMuted
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = speakerOn
        }
    }

    LaunchedEffect(cameraEnabled, hasCameraPerm) {
        if (isVideo) {
            onSetCameraEnabled(cameraEnabled && hasCameraPerm)
        }
    }

    LaunchedEffect(useFrontCamera) {
        if (isVideo) {
            onSwitchCamera(useFrontCamera)
        }
    }

    var lastBilledMin by remember(call.id) { mutableIntStateOf(call.billedMinutes) }
    LaunchedEffect(call.billedMinutes) {
        if (call.billedMinutes > lastBilledMin) {
            lastBilledMin = call.billedMinutes
        }
    }

    LaunchedEffect(call.id, call.status) {
        if (call.status == "ringing" && call.callerUid == myUid) {
            delay(45_000L)
            onEndCall(0)
        }
    }

    // Timer ONLY ticks once the call is actually accepted & active (fixes timer ticking during ringing)
    LaunchedEffect(call.id, call.status) {
        if (call.status != "active") {
            elapsedSeconds = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(1000L)
            elapsedSeconds += 1
            if (elapsedSeconds % 5 == 0) {
                networkLabel = readNetworkQuality(context)
            }
        }
    }

    // Atomic Coin Billing & Max Duration Security Enforcement (caller side)
    LaunchedEffect(call.id, call.status, elapsedSeconds) {
        if (call.status == "active" && call.callerUid == myUid) {
            if (call.maxDurationMinutes > 0 && elapsedSeconds >= call.maxDurationMinutes * 60) {
                onEndCall(elapsedSeconds)
                return@LaunchedEffect
            }
            val targetMin = if (call.billingMode == "per_call") 1 else (elapsedSeconds / 60) + 1
            if (targetMin > lastBilledMin) {
                lastBilledMin = targetMin
                onChargeCallInterval(call, targetMin)
            }
        }
    }

    val durationText = remember(elapsedSeconds) {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        String.format("%02d:%02d", mins, secs)
    }

    val remoteStream = zegoState.primaryRemoteVideoStream
    val showingLocalVideo = isVideo && hasCameraPerm && cameraEnabled
    val showingRemoteVideo = isVideo && zegoState.isConfigured && remoteStream != null
    val showingVideoFeed = showingLocalVideo || showingRemoteVideo
    val callPrimaryInk = if (showingVideoFeed) Color.White else Color(0xFF161922)
    val callSecondaryInk = if (showingVideoFeed) Color.White.copy(alpha = 0.88f) else Color(0xFF5D6BE6)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFEAF1FF),
                        Color(0xFFFCEEF5),
                        Color(0xFFFFFFFF)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Real ZegoCloud Express RTC Video (Remote Full-Screen + Local PiP) with CameraX local preview fallback when unconfigured
        if (isVideo) {
            if (zegoState.isConfigured) {
                if (remoteStream != null) {
                    ZegoRemoteVideoSurface(
                        streamId = remoteStream.streamId,
                        onBindRemoteView = onBindRemoteVideo,
                        onUnbindRemoteView = onUnbindRemoteVideo,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (showingLocalVideo) {
                    ZegoLocalPreviewSurface(
                        onBindView = onBindLocalVideo,
                        onUnbindView = onUnbindLocalVideo,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (showingLocalVideo) {
                key(useFrontCamera) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                runCatching {
                                    val provider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                                    provider.unbindAll()
                                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (showingVideoFeed) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF1E1B3A).copy(alpha = 0.22f))
                )
            }
            // Picture-in-Picture Local Self-View when remote peer video is full-screen
            if (showingRemoteVideo && showingLocalVideo) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 86.dp, end = 14.dp)
                        .size(width = 104.dp, height = 148.dp)
                ) {
                    ZegoLocalPreviewSurface(
                        onBindView = onBindLocalVideo,
                        onUnbindView = onUnbindLocalVideo,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Top Call Info & Network + ZegoCloud RTC Status
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 28.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color(0xFFE4E8F5)),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Wifi,
                            contentDescription = "Connection status",
                            tint = if (networkLabel.startsWith("Offline")) Color(0xFFF4435C) else Color(0xFF159A57),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(networkLabel, color = Color(0xFF161922), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                ZegoRtcStatusChip(zegoState = zegoState)
            }

            if (!showingVideoFeed) {
                Spacer(Modifier.height(34.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 8.dp,
                    border = BorderStroke(3.dp, Color(0xFFEDEFFF)),
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF5D6BE6), Color(0xFFEC4899)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(peerName.take(1).uppercase(), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(peerName, color = callPrimaryInk, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(
                when (call.status) {
                    "ringing" -> "Ringing…"
                    else -> "${if (isVideo) "HD Video Call" else "HD Audio Call"} • $durationText"
                },
                color = callSecondaryInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            // Live Coin Billing / Reward Pill (controlled by Admin Panel Calling Security)
            val isCaller = call.callerUid == myUid
            val rateUnit = if (call.billingMode == "per_call") "call" else "min"
            val billingLabel = when {
                call.coinsPerMinute <= 0 -> "Free Call"
                isCaller -> "${call.coinsPerMinute} Coins/$rateUnit • Charged: ${call.totalCoinsCharged}"
                else -> "${call.coinsPerMinute} Coins/$rateUnit • Earned: +${call.receiverDiamondsAwarded} 💎"
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (showingVideoFeed) Color(0x9914101D) else Color(0xFFFFF7E6),
                border = BorderStroke(
                    1.dp,
                    if (call.coinsPerMinute > 0) Color(0xFFF59E0B).copy(alpha = 0.55f) else Color(0xFF10B981).copy(alpha = 0.45f)
                ),
                modifier = Modifier.testTag("active_call_billing_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MonetizationOn,
                        contentDescription = "Call rate",
                        tint = if (call.coinsPerMinute > 0) Color(0xFFF59E0B) else Color(0xFF10B981),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = billingLabel,
                        color = if (showingVideoFeed) Color.White else Color(0xFF92400E),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            // Low-balance warning banner (Chamet-style caller safeguard when < 2 minutes left)
            if (isCaller && call.status == "active" && call.coinsPerMinute > 0 && myCoinsBalance < call.coinsPerMinute * 2L) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xD97F1D1D),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("active_call_low_balance_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = "Low balance",
                            tint = Color(0xFFFDE68A),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Low balance ($myCoinsBalance coins left)",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = onQuickTopUpCoins,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("active_call_topup_btn")
                        ) {
                            Text("Top Up", color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                        }
                    }
                }
            }
            if (!hasAudioPerm || (isVideo && !hasCameraPerm)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xCC1E1B3A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (!hasAudioPerm && isVideo && !hasCameraPerm) {
                                "Camera & microphone permission needed"
                            } else if (!hasAudioPerm) {
                                "Microphone permission needed for audio"
                            } else {
                                "Camera permission needed for video"
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        TextButton(
                            onClick = {
                                val missing = buildList {
                                    if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
                                    if (isVideo && !hasCameraPerm) add(Manifest.permission.CAMERA)
                                }
                                if (missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray())
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("call_grant_av_perm_btn")
                        ) {
                            Text("Allow", color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Bottom Light Frosted Call Controls Dock
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, Color(0xFFE7EBF6)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 18.dp, vertical = 18.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlCircle(
                    icon = if (micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    label = if (micMuted) "Unmute" else "Mute",
                    active = micMuted,
                    onClick = { micMuted = !micMuted }
                )
                CallControlCircle(
                    icon = if (speakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    label = if (speakerOn) "Speaker" else "Earpiece",
                    active = speakerOn,
                    onClick = { speakerOn = !speakerOn }
                )
                if (isVideo) {
                    CallControlCircle(
                        icon = if (cameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        label = if (cameraEnabled) "Cam On" else "Cam Off",
                        active = !cameraEnabled,
                        onClick = { cameraEnabled = !cameraEnabled }
                    )
                    CallControlCircle(
                        icon = Icons.Default.Cameraswitch,
                        label = "Flip",
                        active = false,
                        onClick = { useFrontCamera = !useFrontCamera }
                    )
                }
                val peerUid = if (call.callerUid == myUid) call.calleeUid else call.callerUid
                CallControlCircle(
                    icon = Icons.Default.CardGiftcard,
                    label = "Gift",
                    active = false,
                    onClick = { onOpenInCallGift(peerUid, peerName) }
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { onEndCall(elapsedSeconds) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF4435C))
                            .testTag("end_active_call_btn")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text("End", color = Color(0xFFF4435C), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (active) Color(0xFF5D6BE6) else Color(0xFFF1F4FB))
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) Color.White else Color(0xFF232735),
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(label, color = Color(0xFF6B7280), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}

private fun readNetworkQuality(context: Context): String {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return "Offline • Reconnecting"
        val caps = cm.getNetworkCapabilities(net) ?: return "Offline • Reconnecting"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi • HD Connection"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data • Stable"
            else -> "Connected • Good"
        }
    }.getOrDefault("Connected")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallHistoryScreen(
    myUid: String,
    calls: List<CallSession>,
    onBack: () -> Unit,
    onCallback: (peerUid: String, peerName: String, callType: String) -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Call History", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${calls.size} recent audio & video calls", color = OnDarkMuted, fontSize = 12.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("call_history_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OnDarkPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepVioletSurface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (calls.isEmpty()) {
                item {
                    EmptySocialCard("No Call History", "Place an audio or video call from Messages or Friends to see your call logs here.")
                }
            } else {
                items(calls, key = { it.id }) { call ->
                    val outgoing = call.callerUid == myUid
                    val peerUid = if (outgoing) call.calleeUid else call.callerUid
                    val peerName = if (outgoing) call.calleeName else call.callerName
                    val statusColor = when (call.status) {
                        "missed", "rejected" -> RoseSpark
                        "active" -> EmeraldLive
                        else -> SkyCyan
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = VelvetCardDark,
                        border = BorderStroke(1.dp, VelvetOutlineDark)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (call.callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = call.callType,
                                tint = statusColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(peerName, color = OnDarkPrimary, fontWeight = FontWeight.Bold)
                                Text(
                                    "${if (outgoing) "Outgoing" else "Incoming"} ${call.callType} • ${call.status.uppercase()} • ${call.durationSeconds}s",
                                    color = statusColor,
                                    fontSize = 12.sp
                                )
                            }
                            IconButton(onClick = { onCallback(peerUid, peerName, "audio") }) {
                                Icon(Icons.Default.Call, contentDescription = "Audio callback", tint = EmeraldLive)
                            }
                            IconButton(onClick = { onCallback(peerUid, peerName, "video") }) {
                                Icon(Icons.Default.Videocam, contentDescription = "Video callback", tint = NeonOrchid)
                            }
                        }
                    }
                }
            }
        }
    }
}

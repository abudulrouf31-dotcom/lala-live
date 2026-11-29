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
import androidx.compose.material.icons.filled.*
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.CallSession
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun IncomingCallOverlay(
    call: CallSession,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE6EAF5)),
        shadowElevation = 10.dp,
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
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF5D6BE6), Color(0xFF9C6ADE)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (call.callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                    contentDescription = "Incoming call",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Incoming ${if (call.callType == "video") "Video" else "Audio"} Call",
                    color = Color(0xFF159A57),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(call.callerName, color = Color(0xFF161922), fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
            IconButton(
                onClick = onReject,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF4435C))
                    .testTag("reject_call_btn")
            ) {
                Icon(Icons.Default.CallEnd, contentDescription = "Reject Call", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onAccept,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16A34A))
                    .testTag("accept_call_btn")
            ) {
                Icon(Icons.Default.Call, contentDescription = "Accept Call", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun ActiveCallScreen(
    call: CallSession,
    myUid: String,
    onEndCall: (Int) -> Unit
) {
    BackHandler { /* require End Call button to prevent accidental hangup */ }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isVideo = call.callType == "video"
    val peerName = if (call.callerUid == myUid) call.calleeName else call.callerName

    var micMuted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(isVideo) }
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

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasAudioPerm) needed.add(Manifest.permission.RECORD_AUDIO)
        if (isVideo && !hasCameraPerm) needed.add(Manifest.permission.CAMERA)
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    LaunchedEffect(call.id) {
        while (true) {
            delay(1000L)
            elapsedSeconds += 1
            if (elapsedSeconds % 5 == 0) {
                networkLabel = readNetworkQuality(context)
            }
        }
    }

    val durationText = remember(elapsedSeconds) {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        String.format("%02d:%02d", mins, secs)
    }

    val showingVideoFeed = isVideo && hasCameraPerm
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
        // Real CameraX video preview when Video Call & permission granted
        if (showingVideoFeed) {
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1E1B3A).copy(alpha = 0.22f))
            )
        }

        // Top Call Info & Network Status
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 28.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    "ringing" -> "Calling… • $durationText"
                    else -> "${if (isVideo) "HD Video Call" else "HD Audio Call"} • $durationText"
                },
                color = callSecondaryInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (!hasAudioPerm) {
                Text("Microphone permission required — tap prompt to enable audio.", color = Color(0xFFD97706), fontSize = 11.5.sp)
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
                    .padding(horizontal = 12.dp, vertical = 12.dp),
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
                        icon = Icons.Default.Cameraswitch,
                        label = "Flip Cam",
                        active = false,
                        onClick = { useFrontCamera = !useFrontCamera }
                    )
                }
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

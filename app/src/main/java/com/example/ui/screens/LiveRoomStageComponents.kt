package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.TextureView
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.LiveRoom
import com.example.data.LiveRoomMessage
import com.example.data.LiveRoomSeat
import com.example.live.zego.ZegoSessionUiState
import com.example.ui.components.LalaAvatarBadge
import com.example.ui.components.LalaCrownArtwork
import com.example.ui.components.LalaLuxuryColors
import com.example.ui.components.ZegoLocalPreviewSurface
import com.example.ui.components.ZegoRemoteVideoSurface
import com.example.ui.components.resolveLalaImageModel

// --- LIVE TICKER RIBBONS ("پٹیاں") FOR GIFTS, MEGAPHONES & USER JOINS ---

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveTickerRibbons(
    room: LiveRoom,
    messages: List<LiveRoomMessage>,
    modifier: Modifier = Modifier
) {
    if (!room.effectsEnabled) return

    val latestHighlight = remember(messages) {
        messages.lastOrNull { it.type in listOf("gift", "megaphone", "dice") }
    }
    val latestJoin = remember(messages) {
        messages.lastOrNull { it.type == "join" }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (latestHighlight != null) {
            val ribbonGradient = when (latestHighlight.type) {
                "gift" -> listOf(Color(0xE67C3AED), Color(0xE6EC4899), Color(0xE6F59E0B))
                "dice" -> listOf(Color(0xE60284C7), Color(0xE64F46E5))
                else -> listOf(Color(0xE62563EB), Color(0xE67C3AED))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(ribbonGradient))
                    .border(1.dp, Color(0x66FDE68A), RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = when (latestHighlight.type) {
                            "gift" -> "🎁"
                            "dice" -> "🎲"
                            else -> "📣"
                        },
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${latestHighlight.senderName} ${latestHighlight.text}   •   Lala Live Stage Spotlight",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }
        }

        if (latestJoin != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xD9D946EF), Color(0xCCF59E0B))
                        )
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0x55000000)
                    ) {
                        Text(
                            text = "★${latestJoin.senderLevel ?: 1}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDE68A),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = "${latestJoin.senderName} Joined",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// --- INLINE CAMERAX LIVE TILE (USED FOR VIDEO LIVE, SEAT 1 VIDEO PARTY, AND PK HOST PANEL) ---

@Composable
fun LiveCameraSurface(
    useFrontCamera: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasPerm = remember(context) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    if (!hasPerm) return

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        },
        update = { previewView ->
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                runCatching {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    )
}

// --- ADAPTIVE PARTY MULTI-SEAT STAGE (4 / 6 / 9 / 12 / 16 / 18 SEATS + LIVE VOICE PUMP WAVE) ---

@Composable
fun PartyMultiSeatStage(
    room: LiveRoom,
    seats: List<LiveRoomSeat>,
    currentUid: String,
    useFrontCamera: Boolean,
    onSeatClick: (LiveRoomSeat) -> Unit,
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    onBindZegoLocal: (TextureView) -> Unit = {},
    onUnbindZegoLocal: (TextureView) -> Unit = {},
    onBindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    onUnbindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val orderedSeats = remember(seats, room.id, room.seatCount, room.hostUid, room.hostName, room.coverUri, room.videoParty) {
        if (seats.isNotEmpty()) {
            seats.sortedBy { it.seatNumber }
        } else {
            val targetCount = room.seatCount.coerceIn(4, 18)
            (1..targetCount).map { num ->
                LiveRoomSeat(
                    id = "seat_$num",
                    roomId = room.id,
                    seatNumber = num,
                    occupantUid = if (num == 1) room.hostUid else null,
                    occupantName = if (num == 1) room.hostName else null,
                    avatarUri = if (num == 1) room.coverUri else null,
                    videoEnabled = num == 1 && room.videoParty
                )
            }
        }
    }
    val count = orderedSeats.size

    // Compute live speaking intensity per seat (real Zego sound level, or active unmuted live pulse when RTC previewing)
    fun seatSoundIntensity(seat: LiveRoomSeat): Float {
        val occUid = seat.occupantUid
        if (occUid.isNullOrBlank() || seat.muted || seat.hostMuted) return 0f
        val rtcLevel = zegoState.soundLevelForUser(occUid)
        if (rtcLevel > 0.04f) return rtcLevel.coerceIn(0.2f, 1f)
        // When seat is occupied with live unmuted mic (e.g. local preview before RTC token or host actively live), show gentle live voice pulse
        val isActiveLocal = occUid == currentUid && !zegoState.micMuted
        val isActiveRemote = zegoState.remoteStreamForUser(occUid)?.playing == true
        return when {
            isActiveLocal || isActiveRemote -> 0.52f
            !zegoState.isConfigured && !seat.muted -> 0.45f
            else -> 0f
        }
    }

    val activeSpeakers = orderedSeats.filter { seatSoundIntensity(it) > 0.08f }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Active Speaking Seat Banner so everyone instantly knows WHICH seat is speaking
        if (activeSpeakers.isNotEmpty()) {
            val topSpeaker = activeSpeakers.maxByOrNull { seatSoundIntensity(it) } ?: activeSpeakers.first()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0x9912062B),
                border = BorderStroke(0.9.dp, Color(0xAA34D399)),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveVoiceEqualizerBars(active = true, barColor = Color(0xFF34D399))
                    Text(
                        text = "Seat #${topSpeaker.seatNumber} • ${topSpeaker.occupantName ?: "Speaker"} speaking",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFA7F3D0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeSpeakers.size > 1) {
                        Text(
                            text = "+${activeSpeakers.size - 1}",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LalaLuxuryColors.GoldBright
                        )
                    }
                }
            }
        }

        if (count >= 13) {
            // 16-Seat & 18-Seat Royal Circular Glowing Concert Stage Layout
            SixteenSeatCircularStage(
                room = room,
                seats = orderedSeats,
                currentUid = currentUid,
                useFrontCamera = useFrontCamera,
                onSeatClick = onSeatClick,
                zegoState = zegoState,
                soundIntensityProvider = ::seatSoundIntensity,
                onBindZegoLocal = onBindZegoLocal,
                onUnbindZegoLocal = onUnbindZegoLocal,
                onBindZegoRemote = onBindZegoRemote,
                onUnbindZegoRemote = onUnbindZegoRemote,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            // 4 (2x2), 6 (3x2), 8/9 (3x3), 12 (4x3) Glass Seat Grid
            val columns = when {
                count <= 4 -> 2
                count <= 9 -> 3
                else -> 4
            }
            val tileHeight = when {
                count <= 4 -> 144.dp
                count <= 6 -> 114.dp
                count <= 9 -> 96.dp
                else -> 82.dp
            }
            val rows = orderedSeats.chunked(columns)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rows.forEach { rowSeats ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowSeats.forEach { seat ->
                            val isMySeat = seat.occupantUid == currentUid
                            val wantsVideo = room.videoParty || seat.videoEnabled
                            val remoteVideoStream = if (!isMySeat && wantsVideo && zegoState.isConfigured) {
                                zegoState.remoteStreamForUser(seat.occupantUid)
                            } else {
                                null
                            }
                            PartySquareSeatTile(
                                room = room,
                                seat = seat,
                                isHostSeat = seat.seatNumber == 1,
                                isVipCrownSeat = seat.seatNumber in 2..if (count <= 4) 2 else 4,
                                speakingIntensity = seatSoundIntensity(seat),
                                showLiveCamera = isMySeat && wantsVideo,
                                remoteVideoStreamId = remoteVideoStream?.streamId,
                                useZegoLocalVideo = zegoState.isConfigured,
                                useFrontCamera = useFrontCamera,
                                onBindZegoLocal = onBindZegoLocal,
                                onUnbindZegoLocal = onUnbindZegoLocal,
                                onBindZegoRemote = onBindZegoRemote,
                                onUnbindZegoRemote = onUnbindZegoRemote,
                                tileHeight = tileHeight,
                                onClick = { onSeatClick(seat) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowSeats.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Animated concentric expanding soundwave rings ("pump") around a seated speaker's avatar
 * so viewers can immediately spot which seat is speaking.
 */
@Composable
fun SpeakingVoicePumpHalo(
    speakingIntensity: Float,
    avatarSize: Dp,
    accentColor: Color = Color(0xFF34D399),
    content: @Composable BoxScope.() -> Unit
) {
    val isSpeaking = speakingIntensity > 0.08f
    val haloBoxSize = avatarSize + 18.dp
    Box(
        modifier = Modifier.size(haloBoxSize),
        contentAlignment = Alignment.Center
    ) {
        if (isSpeaking) {
            val infinite = rememberInfiniteTransition(label = "voice_pump_ring")
            val wave1 by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1050, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "wave1"
            )
            val wave2 = (wave1 + 0.5f) % 1f
            val boost = speakingIntensity.coerceIn(0.3f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.minDimension <= 1f) return@Canvas
                val baseR = (avatarSize.toPx() / 2f).coerceAtLeast(1f)
                val maxExpand = (size.minDimension / 2f - baseR).coerceAtLeast(2f)
                listOf(wave1, wave2).forEach { phase ->
                    val radius = baseR + maxExpand * phase * (0.65f + 0.35f * boost)
                    val alpha = ((1f - phase) * 0.85f * boost).coerceIn(0f, 0.9f)
                    drawCircle(
                        color = accentColor.copy(alpha = alpha),
                        radius = radius,
                        style = Stroke(width = (2.6f - 1.4f * phase).coerceAtLeast(1f))
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun LiveVoiceEqualizerBars(
    active: Boolean,
    barColor: Color = Color(0xFF34D399)
) {
    val infinite = rememberInfiniteTransition(label = "eq_bars")
    val p1 by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "eq1"
    )
    val p2 by infinite.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq2"
    )
    val p3 by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(290), RepeatMode.Reverse),
        label = "eq3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(10.dp)
    ) {
        listOf(if (active) p1 else 0.2f, if (active) p2 else 0.2f, if (active) p3 else 0.2f).forEach { h ->
            Box(
                modifier = Modifier
                    .width(2.2.dp)
                    .height((10f * h).dp.coerceAtLeast(2.dp))
                    .clip(RoundedCornerShape(1.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun PartySquareSeatTile(
    room: LiveRoom,
    seat: LiveRoomSeat,
    isHostSeat: Boolean,
    isVipCrownSeat: Boolean,
    speakingIntensity: Float,
    showLiveCamera: Boolean,
    remoteVideoStreamId: String?,
    useZegoLocalVideo: Boolean,
    useFrontCamera: Boolean,
    onBindZegoLocal: (TextureView) -> Unit,
    onUnbindZegoLocal: (TextureView) -> Unit,
    onBindZegoRemote: (String, TextureView) -> Unit,
    onUnbindZegoRemote: (String, TextureView) -> Unit,
    tileHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val occupied = !seat.occupantUid.isNullOrBlank()
    val isSpeaking = occupied && speakingIntensity > 0.08f
    val hasActiveVideoSurface = showLiveCamera || !remoteVideoStreamId.isNullOrBlank()
    val tileGradient = when {
        seat.locked -> listOf(Color(0x664A1228), Color(0x551B0719))
        isVipCrownSeat -> listOf(Color(0x80693C0B), Color(0x73321452), Color(0x8019073A))
        isHostSeat -> listOf(Color(0x994A169E), Color(0x801E0846))
        occupied -> listOf(Color(0x883A1078), Color(0x7319063D))
        else -> listOf(Color(0x662B0C5E), Color(0x5513052E))
    }
    val borderBrush = when {
        seat.locked -> Brush.linearGradient(listOf(Color(0xCCFB7185), Color(0x88BE123C)))
        isSpeaking -> Brush.linearGradient(listOf(Color(0xFF34D399), LalaLuxuryColors.GoldBright, Color(0xFF34D399)))
        isVipCrownSeat -> Brush.linearGradient(listOf(LalaLuxuryColors.GoldBright, LalaLuxuryColors.GoldRich, LalaLuxuryColors.GoldBright))
        isHostSeat -> Brush.linearGradient(listOf(LalaLuxuryColors.GoldBright, LalaLuxuryColors.NeonMagenta, Color(0xFFB388FF)))
        occupied -> Brush.linearGradient(listOf(Color(0xAAEA58FF), Color(0x888B5CF6)))
        else -> Brush.linearGradient(listOf(Color(0x66C084FC), Color(0x337C3AED)))
    }

    Box(
        modifier = modifier
            .height(tileHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(tileGradient))
            .border(if (isSpeaking || isVipCrownSeat || isHostSeat) 1.6.dp else 1.dp, borderBrush, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("live_seat_${seat.seatNumber}")
    ) {
        if (showLiveCamera) {
            if (useZegoLocalVideo) {
                ZegoLocalPreviewSurface(
                    onBindView = onBindZegoLocal,
                    onUnbindView = onUnbindZegoLocal,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LiveCameraSurface(useFrontCamera = useFrontCamera, modifier = Modifier.fillMaxSize())
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0x88000000))))
            )
        } else if (!remoteVideoStreamId.isNullOrBlank()) {
            ZegoRemoteVideoSurface(
                streamId = remoteVideoStreamId,
                onBindRemoteView = onBindZegoRemote,
                onUnbindRemoteView = onUnbindZegoRemote,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Color(0x88000000))))
            )
        }

        // Top-left Seat badge (Host crown/house for Seat 1, Golden VIP badge for VIP seats, number for others)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isVipCrownSeat) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.horizontalGradient(LalaLuxuryColors.GoldGradient))
                        .border(0.6.dp, Color(0xFFFFF8D6), RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 1.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        LalaCrownArtwork(modifier = Modifier.size(10.dp))
                        Text(
                            text = "VIP",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF471C00)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(
                            if (isHostSeat) {
                                Brush.linearGradient(listOf(LalaLuxuryColors.GoldChampion, LalaLuxuryColors.NeonMagenta))
                            } else {
                                Brush.linearGradient(listOf(Color(0x885D13E8), Color(0x88240854)))
                            }
                        )
                        .border(0.6.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isHostSeat) {
                        Icon(Icons.Default.Home, contentDescription = "Host seat", tint = Color.White, modifier = Modifier.size(10.dp))
                    } else {
                        Text("${seat.seatNumber}", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (occupied && !showLiveCamera) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0x73180736),
                    border = BorderStroke(0.5.dp, LalaLuxuryColors.GoldBright.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "🎁 ${seat.giftTotal}",
                        fontSize = 8.sp,
                        color = LalaLuxuryColors.GoldBright,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        // Floating seat emoji reaction top-right
        if (!seat.seatReaction.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xBB19063B),
                border = BorderStroke(0.6.dp, LalaLuxuryColors.GoldBright.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Text(
                    text = seat.seatReaction,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // Center Avatar / Styled Sofa Seat Slot with Live Voice Pump Halo
        if (occupied && !hasActiveVideoSurface) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val avatarSize = if (tileHeight >= 112.dp) 50.dp else if (tileHeight >= 94.dp) 40.dp else 32.dp
                SpeakingVoicePumpHalo(
                    speakingIntensity = speakingIntensity,
                    avatarSize = avatarSize,
                    accentColor = if (isHostSeat || isVipCrownSeat) LalaLuxuryColors.GoldBright else Color(0xFF34D399)
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        val img = seat.avatarUri ?: if (isHostSeat) room.coverUri else null
                        val decodedImg = remember(img) { resolveLalaImageModel(img) }
                        val ringBrush = when {
                            isSpeaking -> Brush.linearGradient(listOf(Color(0xFF34D399), LalaLuxuryColors.GoldBright))
                            isHostSeat || isVipCrownSeat -> Brush.linearGradient(LalaLuxuryColors.GoldGradient)
                            else -> Brush.linearGradient(LalaLuxuryColors.MagentaVioletGradient)
                        }
                        if (decodedImg != null) {
                            AsyncImage(
                                model = decodedImg,
                                contentDescription = seat.occupantName,
                                modifier = Modifier
                                    .size(avatarSize)
                                    .clip(CircleShape)
                                    .border(2.dp, ringBrush, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            LalaAvatarBadge(
                                name = seat.occupantName ?: "Guest",
                                size = avatarSize,
                                highlightGold = isHostSeat || isVipCrownSeat
                            )
                        }
                        if (seat.muted || seat.hostMuted) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .border(1.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MicOff, contentDescription = "Muted", tint = Color.White, modifier = Modifier.size(10.dp))
                            }
                        } else if (isSpeaking) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                                    .border(1.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = "Speaking", tint = Color.White, modifier = Modifier.size(10.dp))
                            }
                        }
                    }
                }
            }
        } else if (!occupied) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (tileHeight >= 110.dp) 42.dp else 34.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                seat.locked -> Brush.radialGradient(listOf(Color(0x55FB7185), Color(0x224C0519)))
                                isVipCrownSeat -> Brush.radialGradient(listOf(Color(0x66FFC83D), Color(0x3378350F)))
                                else -> Brush.radialGradient(listOf(Color(0x66A855F7), Color(0x332E1065)))
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                seat.locked -> Color(0xAAFB7185)
                                isVipCrownSeat -> LalaLuxuryColors.GoldBright
                                else -> Color(0x88D8B4FE)
                            },
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (seat.locked) Icons.Default.Lock else Icons.Default.Chair,
                        contentDescription = "Seat ${seat.seatNumber}",
                        tint = when {
                            seat.locked -> Color(0xFFFB7185)
                            isVipCrownSeat -> LalaLuxuryColors.GoldBright
                            else -> Color(0xFFF3E8FF)
                        },
                        modifier = Modifier.size(if (tileHeight >= 110.dp) 20.dp else 16.dp)
                    )
                }
                Text(
                    text = if (seat.locked) "Locked" else if (isVipCrownSeat) "VIP ${seat.seatNumber}" else "Seat ${seat.seatNumber}",
                    fontSize = 9.5.sp,
                    fontWeight = if (isVipCrownSeat) FontWeight.Bold else FontWeight.Medium,
                    color = if (isVipCrownSeat) LalaLuxuryColors.GoldBright else Color.White.copy(alpha = 0.82f),
                    maxLines = 1
                )
            }
        }

        // Bottom Nameplate + Mic / Speaking Equalizer indicator
        if (occupied) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            if (isSpeaking) listOf(Color(0xCC064E3B), Color(0xDD047857), Color(0xCC064E3B))
                            else listOf(Color(0xAA170536), Color(0xCC2C0B63), Color(0xAA170536))
                        )
                    )
                    .padding(horizontal = 5.dp, vertical = 2.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isSpeaking) {
                    LiveVoiceEqualizerBars(active = true, barColor = LalaLuxuryColors.GoldBright)
                } else {
                    Icon(
                        imageVector = if (seat.muted || seat.hostMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        tint = if (seat.muted || seat.hostMuted) Color(0xFFFB7185) else Color(0xFF34D399),
                        modifier = Modifier.size(10.dp)
                    )
                }
                Spacer(Modifier.width(3.dp))
                Text(
                    text = seat.occupantName ?: "Guest",
                    fontSize = 9.5.sp,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SixteenSeatCircularStage(
    room: LiveRoom,
    seats: List<LiveRoomSeat>,
    currentUid: String,
    useFrontCamera: Boolean,
    onSeatClick: (LiveRoomSeat) -> Unit,
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    soundIntensityProvider: (LiveRoomSeat) -> Float = { 0f },
    onBindZegoLocal: (TextureView) -> Unit = {},
    onUnbindZegoLocal: (TextureView) -> Unit = {},
    onBindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    onUnbindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val hostSeat = seats.firstOrNull { it.seatNumber == 1 } ?: seats.first()
    val seat2 = seats.firstOrNull { it.seatNumber == 2 }
    val seat3 = seats.firstOrNull { it.seatNumber == 3 }
    val is18Seat = seats.size >= 17
    val tier2 = if (is18Seat) seats.filter { it.seatNumber in 4..8 } else seats.filter { it.seatNumber in 4..6 }
    val tier3 = if (is18Seat) seats.filter { it.seatNumber in 9..13 } else seats.filter { it.seatNumber in 7..11 }
    val tier4 = if (is18Seat) seats.filter { it.seatNumber in 14..18 } else seats.filter { it.seatNumber in 12..16 }
    val hostSpeakingIntensity = soundIntensityProvider(hostSeat)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (is18Seat) 6.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Tier 1: VIP Seat 2 | Center Glowing Host Stage (Seat 1) | VIP Seat 3
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            seat2?.let {
                CircularPartySeatNode(
                    seat = it,
                    isVip = true,
                    size = 44.dp,
                    speakingIntensity = soundIntensityProvider(it),
                    onClick = { onSeatClick(it) }
                )
            }
            // Center Glowing Stage Host with Voice Pump Halo
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable { onSeatClick(hostSeat) }
                    .testTag("live_seat_1")
            ) {
                SpeakingVoicePumpHalo(
                    speakingIntensity = hostSpeakingIntensity,
                    avatarSize = 68.dp,
                    accentColor = LalaLuxuryColors.GoldBright
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(listOf(LalaLuxuryColors.NeonMagenta, LalaLuxuryColors.RoyalPurple, Color(0x5519063B)))
                            )
                            .border(
                                if (hostSpeakingIntensity > 0.08f) 2.6.dp else 2.dp,
                                if (hostSpeakingIntensity > 0.08f) Brush.linearGradient(listOf(Color(0xFF34D399), LalaLuxuryColors.GoldBright))
                                else Brush.linearGradient(LalaLuxuryColors.GoldGradient),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val hostRemoteStream = if (hostSeat.occupantUid != currentUid && (room.videoParty || hostSeat.videoEnabled) && zegoState.isConfigured) {
                            zegoState.remoteStreamForUser(hostSeat.occupantUid)
                        } else {
                            null
                        }
                        if (hostSeat.occupantUid == currentUid && (room.videoParty || hostSeat.videoEnabled)) {
                            if (zegoState.isConfigured) {
                                ZegoLocalPreviewSurface(
                                    onBindView = onBindZegoLocal,
                                    onUnbindView = onUnbindZegoLocal,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else {
                                LiveCameraSurface(useFrontCamera = useFrontCamera, modifier = Modifier.fillMaxSize().clip(CircleShape))
                            }
                        } else if (hostRemoteStream != null) {
                            ZegoRemoteVideoSurface(
                                streamId = hostRemoteStream.streamId,
                                onBindRemoteView = onBindZegoRemote,
                                onUnbindRemoteView = onUnbindZegoRemote,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else if (!hostSeat.avatarUri.isNullOrBlank() || !room.coverUri.isNullOrBlank()) {
                            val hostImg = remember(hostSeat.avatarUri, room.coverUri) {
                                resolveLalaImageModel(hostSeat.avatarUri ?: room.coverUri)
                            }
                            if (hostImg != null) {
                                AsyncImage(
                                    model = hostImg,
                                    contentDescription = hostSeat.occupantName,
                                    modifier = Modifier.size(60.dp).clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                LalaAvatarBadge(name = hostSeat.occupantName ?: room.hostName, size = 60.dp, highlightGold = true)
                            }
                        } else {
                            LalaAvatarBadge(name = hostSeat.occupantName ?: room.hostName, size = 60.dp, highlightGold = true)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xCC0F172A),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 2.dp)
                        ) {
                            Text(
                                text = "🏠 ${hostSeat.giftTotal}",
                                fontSize = 8.sp,
                                color = Color(0xFFFDE68A),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (hostSpeakingIntensity > 0.08f) {
                        LiveVoiceEqualizerBars(active = true, barColor = LalaLuxuryColors.GoldBright)
                    }
                    Text(
                        text = hostSeat.occupantName ?: room.hostName,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 92.dp)
                    )
                }
            }
            seat3?.let {
                CircularPartySeatNode(
                    seat = it,
                    isVip = true,
                    size = 44.dp,
                    speakingIntensity = soundIntensityProvider(it),
                    onClick = { onSeatClick(it) }
                )
            }
        }

        // Tier 2: VIP / Row 2 Seats (4..8 in 18-seat mode, 4..6 in 16-seat mode)
        if (tier2.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                tier2.forEach { seat ->
                    CircularPartySeatNode(
                        seat = seat,
                        isVip = seat.seatNumber <= 6,
                        size = if (is18Seat) 38.dp else 44.dp,
                        speakingIntensity = soundIntensityProvider(seat),
                        onClick = { onSeatClick(seat) }
                    )
                }
            }
        }

        // Tier 3: Row 3 Seats (9..13 in 18-seat mode, 7..11 in 16-seat mode)
        if (tier3.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                tier3.forEach { seat ->
                    CircularPartySeatNode(
                        seat = seat,
                        isVip = false,
                        size = if (is18Seat) 38.dp else 42.dp,
                        speakingIntensity = soundIntensityProvider(seat),
                        onClick = { onSeatClick(seat) }
                    )
                }
            }
        }

        // Tier 4: Row 4 Seats (14..18 in 18-seat mode, 12..16 in 16-seat mode)
        if (tier4.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                tier4.forEach { seat ->
                    CircularPartySeatNode(
                        seat = seat,
                        isVip = false,
                        size = if (is18Seat) 38.dp else 42.dp,
                        speakingIntensity = soundIntensityProvider(seat),
                        onClick = { onSeatClick(seat) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CircularPartySeatNode(
    seat: LiveRoomSeat,
    isVip: Boolean,
    size: Dp,
    speakingIntensity: Float = 0f,
    onClick: () -> Unit
) {
    val occupied = !seat.occupantUid.isNullOrBlank()
    val isSpeaking = occupied && speakingIntensity > 0.08f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .clickable(onClick = onClick)
            .testTag("live_seat_${seat.seatNumber}")
    ) {
        SpeakingVoicePumpHalo(
            speakingIntensity = if (occupied) speakingIntensity else 0f,
            avatarSize = size,
            accentColor = if (isVip) LalaLuxuryColors.GoldBright else Color(0xFF34D399)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Box(
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(
                            when {
                                occupied -> Color(0x883A1078)
                                isVip -> Color(0x66583108)
                                else -> Color(0x66270B56)
                            }
                        )
                        .border(
                            width = if (isSpeaking || isVip) 1.6.dp else 1.dp,
                            color = when {
                                seat.locked -> Color(0xFFFB7185)
                                isSpeaking -> Color(0xFF34D399)
                                isVip -> LalaLuxuryColors.GoldBright
                                else -> Color(0x88C89CFF)
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (occupied) {
                        val decodedAvatar = remember(seat.avatarUri) { resolveLalaImageModel(seat.avatarUri) }
                        if (decodedAvatar != null) {
                            AsyncImage(
                                model = decodedAvatar,
                                contentDescription = seat.occupantName,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            LalaAvatarBadge(name = seat.occupantName ?: "G", size = size)
                        }
                    } else {
                        Icon(
                            imageVector = if (seat.locked) Icons.Default.Lock else Icons.Default.Chair,
                            contentDescription = "Seat ${seat.seatNumber}",
                            tint = if (seat.locked) Color(0xFFFB7185) else if (isVip) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (occupied && (seat.muted || seat.hostMuted)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MicOff, contentDescription = "Muted", tint = Color.White, modifier = Modifier.size(8.dp))
                    }
                } else if (isSpeaking) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = "Speaking", tint = Color.White, modifier = Modifier.size(8.dp))
                    }
                }
                if (!seat.seatReaction.isNullOrBlank()) {
                    Text(seat.seatReaction, fontSize = 11.sp)
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isSpeaking) {
                LiveVoiceEqualizerBars(active = true, barColor = Color(0xFF34D399))
            }
            Text(
                text = if (occupied) (seat.occupantName ?: "Guest") else if (isVip) "👑${seat.seatNumber}" else "${seat.seatNumber}",
                fontSize = 8.5.sp,
                color = if (isSpeaking) Color(0xFFA7F3D0) else Color.White.copy(alpha = 0.85f),
                fontWeight = if (isSpeaking) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

// --- SPLIT-SCREEN PK BATTLE STAGE (Matches 1c24bf8a Screenshot) ---

@Composable
fun PkSplitBattleStage(
    room: LiveRoom,
    isHost: Boolean,
    useFrontCamera: Boolean,
    pkRemainingSeconds: Int,
    hostMicMuted: Boolean,
    opponentAudioMuted: Boolean,
    onToggleHostMic: () -> Unit,
    onToggleOpponentAudio: () -> Unit,
    onBoostFlower: () -> Unit,
    onOpenGiftSheet: () -> Unit,
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    onBindZegoLocal: (TextureView) -> Unit = {},
    onUnbindZegoLocal: (TextureView) -> Unit = {},
    onBindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    onUnbindZegoRemote: (String, TextureView) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val total = (room.pkScoreHost + room.pkScoreOpponent).coerceAtLeast(1)
    val targetFraction = if (room.pkScoreHost == 0 && room.pkScoreOpponent == 0) {
        0.5f
    } else {
        (room.pkScoreHost.toFloat() / total.toFloat()).coerceIn(0.14f, 0.86f)
    }
    val animatedHostWeight by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 450),
        label = "pk_bar"
    )
    val mins = (pkRemainingSeconds.coerceAtLeast(0)) / 60
    val secs = (pkRemainingSeconds.coerceAtLeast(0)) % 60

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Dual Pink / Sky-Blue PK Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(animatedHostWeight)
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(Color(0xFFDB2777), Color(0xFFEC4899)))),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "${room.pkScoreHost}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f - animatedHostWeight)
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB)))),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = "${room.pkScoreOpponent}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }
            }
            // Center Golden Clash Emblem
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("⚡", fontSize = 11.sp)
            }
        }

        // Split 50/50 Video Panels with centered PK Timer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(242.dp)
                .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // LEFT: Host Video Panel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Brush.verticalGradient(listOf(Color(0xFF311042), Color(0xFF190A26))))
                ) {
                    val pkPrimaryRemote = if (!isHost && zegoState.isConfigured) {
                        zegoState.primaryRemoteVideoStream
                    } else {
                        null
                    }
                    if (isHost) {
                        if (zegoState.isConfigured) {
                            ZegoLocalPreviewSurface(
                                onBindView = onBindZegoLocal,
                                onUnbindView = onUnbindZegoLocal,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            LiveCameraSurface(useFrontCamera = useFrontCamera, modifier = Modifier.fillMaxSize())
                        }
                    } else if (pkPrimaryRemote != null) {
                        ZegoRemoteVideoSurface(
                            streamId = pkPrimaryRemote.streamId,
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
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            LalaAvatarBadge(name = room.hostName, size = 64.dp, highlightGold = true)
                        }
                    }

                    // Win x0 Badge
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xCC000000),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "🏆 Win x0",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDE68A),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }

                    // Host Name + Mic toggle
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Color(0x77000000))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = room.hostName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                                .clickable(onClick = onToggleHostMic),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (hostMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Toggle PK mic",
                                tint = if (hostMicMuted) Color(0xFFFB7185) else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Divider line
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .fillMaxHeight()
                        .background(Color(0x88FDE68A))
                )

                // RIGHT: Opponent Host Panel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Brush.verticalGradient(listOf(Color(0xFF0E294B), Color(0xFF0B162C))))
                ) {
                    val oppName = room.pkOpponentName ?: "Star Rival"
                    if (!room.pkOpponentAvatar.isNullOrBlank()) {
                        AsyncImage(
                            model = resolveLalaImageModel(room.pkOpponentAvatar),
                            contentDescription = oppName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            LalaAvatarBadge(name = oppName, size = 62.dp)
                            Spacer(Modifier.height(6.dp))
                            Text("LIVE PK", fontSize = 10.sp, color = Color(0xFF7DD3FC), fontWeight = FontWeight.Bold)
                        }
                    }

                    // Opponent Win badge
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xCC000000),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "Win x0",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFBAE6FD),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }

                    // Opponent Name + Speaker Mute toggle
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Color(0x77000000))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = oppName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0x66000000))
                                .clickable(onClick = onToggleOpponentAudio),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (opponentAudioMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = "Toggle opponent audio",
                                tint = if (opponentAudioMuted) Color(0xFFFB7185) else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Centered PK Countdown Pill
            Surface(
                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                color = Color(0xDD111827),
                border = BorderStroke(1.dp, Color(0x66FDE68A)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Text(
                    text = "PK %02d:%02d".format(mins, secs),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFDE68A),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                )
            }
        }

        // Quick PK Flower Boost Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCCBE185D),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onBoostFlower)
                    .testTag("pk_flower_boost_btn")
            ) {
                Text(
                    text = "🌸 Click Flowers (+10 PK)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC4F46E5),
                modifier = Modifier
                    .clickable(onClick = onOpenGiftSheet)
                    .testTag("pk_send_gift_btn")
            ) {
                Text(
                    text = "🎁 PK Gift",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

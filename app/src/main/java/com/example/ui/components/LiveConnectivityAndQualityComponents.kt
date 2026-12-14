package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.live.NetworkQualityLevel
import com.example.live.network.ConnectivityUiState
import com.example.live.network.LiveStreamTelemetry
import com.example.live.network.VideoQualityLadder
import com.example.live.network.ZegoRecoveryPhase
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSessionUiState
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Professional global internet connection banner powered by Android `ConnectivityManager.NetworkCallback`.
 * - Appears immediately on disconnection with a Retry CTA.
 * - Shows amber recovery indicator while restoring an active live session.
 * - Briefly shows an emerald "Back Online" confirmation when connectivity returns.
 */
@Composable
fun SmartConnectivityBanner(
    connectivity: ConnectivityUiState,
    hasActiveLiveSession: Boolean,
    onRetry: () -> Unit,
    onClearRestoredNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showReconnecting = connectivity.reconnectingLiveSession && hasActiveLiveSession
    LaunchedEffect(connectivity.isConnected, connectivity.wasDisconnected, showReconnecting) {
        if (connectivity.isConnected && connectivity.wasDisconnected && !showReconnecting) {
            delay(2_200L)
            onClearRestoredNotice()
        }
    }

    val shouldShow = !connectivity.isConnected || showReconnecting || connectivity.wasDisconnected

    AnimatedVisibility(
        visible = shouldShow,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        val (bgColor, borderColor, accentColor, icon, title, subtitle) = when {
            !connectivity.isConnected -> BannerVisual(
                bg = Color(0xF22D0E18),
                border = Color(0xFFEF4444),
                accent = Color(0xFFFCA5A5),
                icon = Icons.Default.WifiOff,
                title = "No Internet Connection",
                subtitle = if (hasActiveLiveSession) {
                    "Live session protected — auto-reconnecting when signal returns"
                } else {
                    "Check Wi-Fi or mobile data to stay connected"
                }
            )
            connectivity.reconnectingLiveSession -> BannerVisual(
                bg = Color(0xF22B1B09),
                border = Color(0xFFF59E0B),
                accent = Color(0xFFFDE68A),
                icon = Icons.Default.Sync,
                title = "Reconnecting Live Session...",
                subtitle = "Restoring your existing room on ${connectivity.transport.label}"
            )
            else -> BannerVisual(
                bg = Color(0xF2072B1F),
                border = Color(0xFF10B981),
                accent = Color(0xFF6EE7B7),
                icon = Icons.Default.Wifi,
                title = "Back Online (${connectivity.transport.label})",
                subtitle = if (hasActiveLiveSession) "Live session connection restored" else "Connection stable"
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.78f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag(
                    when {
                        !connectivity.isConnected -> "no_internet_banner"
                        connectivity.reconnectingLiveSession -> "reconnecting_live_banner"
                        else -> "internet_restored_banner"
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(borderColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (connectivity.reconnectingLiveSession) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = accentColor.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!connectivity.isConnected) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFEF4444),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onRetry)
                            .testTag("connectivity_retry_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Retry",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class BannerVisual(
    val bg: Color,
    val border: Color,
    val accent: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String
)

/**
 * Smooth, non-intrusive glassmorphic in-room stream recovery pill for live broadcasters & viewers.
 * Transitions smoothly across Weak Signal -> Native SDK Reconnecting -> Session Restoring ->
 * Stream Restored (or Manual Retry) without jarring error flashes or camera blackouts.
 */
@Composable
fun LiveStreamReconnectingPill(
    connectivity: ConnectivityUiState,
    zegoState: ZegoSessionUiState,
    onRetryNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recovery = zegoState.recovery
    val effectivePhase = when {
        !connectivity.isConnected -> ZegoRecoveryPhase.RECONNECTING_SDK
        recovery.phase != ZegoRecoveryPhase.HEALTHY -> recovery.phase
        zegoState.connectionState == ZegoConnectionState.RECONNECTING -> ZegoRecoveryPhase.RECONNECTING_SDK
        else -> ZegoRecoveryPhase.HEALTHY
    }

    val shouldShow = zegoState.isConfigured && effectivePhase != ZegoRecoveryPhase.HEALTHY

    val pulseTransition = rememberInfiniteTransition(label = "stream_recovery_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn(tween(220)) + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut(tween(280)) + shrinkVertically(shrinkTowards = Alignment.Top),
        modifier = modifier
    ) {
        val (bgColor, borderColor, accentColor) = when {
            !connectivity.isConnected -> Triple(
                Color(0xD927101C),
                Color(0xFFFB7185),
                Color(0xFFFDA4AF)
            )
            effectivePhase == ZegoRecoveryPhase.RECOVERED -> Triple(
                Color(0xD9063022),
                Color(0xFF10B981),
                Color(0xFF6EE7B7)
            )
            effectivePhase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> Triple(
                Color(0xE03A1419),
                Color(0xFFF87171),
                Color(0xFFFECACA)
            )
            effectivePhase == ZegoRecoveryPhase.NETWORK_FLUCTUATING -> Triple(
                Color(0xCC241C0A),
                Color(0xFFF59E0B),
                Color(0xFFFDE68A)
            )
            else -> Triple(
                Color(0xD91A162E),
                Color(0xFFF59E0B),
                Color(0xFFFDE68A)
            )
        }

        val messageText = when {
            !connectivity.isConnected -> "Signal lost — keeping live room ready..."
            effectivePhase == ZegoRecoveryPhase.RECONNECTING_SESSION && recovery.retryCountdownSec > 0 -> {
                val base = recovery.statusMessage ?: "Restoring live stream"
                "$base • ${recovery.retryCountdownSec}s"
            }
            !recovery.statusMessage.isNullOrBlank() -> recovery.statusMessage
            else -> effectivePhase.label
        }

        val showSpinner = connectivity.isConnected && effectivePhase.isRecovering
        val showRetryAction = !connectivity.isConnected ||
            effectivePhase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY ||
            effectivePhase == ZegoRecoveryPhase.RECONNECTING_SESSION

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.72f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_stream_recovery_pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(borderColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        showSpinner -> CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                        !connectivity.isConnected -> Icon(
                            imageVector = Icons.Default.WifiOff,
                            contentDescription = "Signal lost",
                            tint = accentColor,
                            modifier = Modifier
                                .size(15.dp)
                                .alpha(pulseAlpha)
                        )
                        effectivePhase == ZegoRecoveryPhase.RECOVERED -> Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Stream restored",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        effectivePhase == ZegoRecoveryPhase.NETWORK_FLUCTUATING -> Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = "Weak signal",
                            tint = accentColor,
                            modifier = Modifier
                                .size(15.dp)
                                .alpha(pulseAlpha)
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Connection paused",
                            tint = accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                AnimatedContent(
                    targetState = messageText,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "recovery_message_text",
                    modifier = Modifier.weight(1f)
                ) { currentMsg ->
                    Text(
                        text = currentMsg,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showRetryAction) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onRetryNow)
                            .testTag("live_stream_manual_retry_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (effectivePhase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY) {
                                Color(0xFFEF4444)
                            } else {
                                borderColor.copy(alpha = 0.28f)
                            },
                            border = BorderStroke(0.8.dp, borderColor.copy(alpha = 0.75f))
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Retry",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact live stage network quality & adaptive video preset HUD pill.
 * Tapping opens `LiveNetworkTelemetrySheet` with full upload/download telemetry.
 */
@Composable
fun LiveNetworkTelemetryChip(
    connectivity: ConnectivityUiState,
    zegoState: ZegoSessionUiState,
    networkQuality: NetworkQualityLevel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recovery = zegoState.recovery
    val effectiveQuality = if (!connectivity.isConnected) NetworkQualityLevel.RECONNECTING else networkQuality
    val dotColor = when {
        !connectivity.isConnected || recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> Color(0xFFEF4444)
        recovery.phase.isRecovering || recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING -> Color(0xFFF59E0B)
        recovery.phase == ZegoRecoveryPhase.RECOVERED -> Color(0xFF10B981)
        else -> when (effectiveQuality) {
            NetworkQualityLevel.EXCELLENT -> Color(0xFF10B981)
            NetworkQualityLevel.GOOD -> Color(0xFF38BDF8)
            NetworkQualityLevel.FAIR -> Color(0xFFF59E0B)
            NetworkQualityLevel.RECONNECTING -> Color(0xFFEF4444)
        }
    }
    val pingMs = zegoState.telemetry.activePingMs
    val presetShort = when (zegoState.telemetry.effectiveVideoPreset) {
        VideoQualityLadder.FULL_HD_1080P -> "1080p"
        VideoQualityLadder.HD_720P -> "720p"
        VideoQualityLadder.SD_540P -> "540p"
        else -> "360p"
    }
    val label = when {
        !connectivity.isConnected -> "Offline"
        recovery.phase == ZegoRecoveryPhase.RECOVERED -> "Restored"
        recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> "Tap Retry"
        recovery.phase == ZegoRecoveryPhase.RECONNECTING_SESSION && recovery.attempt > 0 ->
            "Retry ${recovery.attempt}/${recovery.maxAttempts}"
        recovery.phase.isRecovering || zegoState.connectionState == ZegoConnectionState.RECONNECTING ->
            "Reconnecting"
        recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING -> "Weak Signal"
        pingMs > 0 && zegoState.isVideoRoom -> "$presetShort • ${pingMs}ms"
        pingMs > 0 -> "${pingMs}ms"
        zegoState.isVideoRoom && zegoState.telemetry.autoQualityEnabled -> "Auto $presetShort"
        else -> effectiveQuality.label
    }

    val isPulsing = !connectivity.isConnected ||
        recovery.phase.isRecovering ||
        recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING
    val pulseAlpha = if (isPulsing) {
        val transition = rememberInfiniteTransition(label = "telemetry_chip_pulse")
        val value by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "dot_pulse"
        )
        value
    } else {
        1.0f
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0x78000000),
        border = BorderStroke(0.8.dp, dotColor.copy(alpha = 0.65f)),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("live_network_telemetry_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                fontSize = 9.5.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * Live Streaming Network & Quality Monitor bottom sheet.
 * Displays real ZEGOCLOUD upload/download bitrate, FPS, ping/latency, packet loss,
 * hardware acceleration status, and Auto-Optimize video quality controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveNetworkTelemetrySheet(
    connectivity: ConnectivityUiState,
    zegoState: ZegoSessionUiState,
    canAdjustVideoQuality: Boolean,
    onToggleAutoQuality: (Boolean) -> Unit,
    onSelectVideoQuality: (String) -> Unit,
    onReconnectNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val telemetry: LiveStreamTelemetry = zegoState.telemetry

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101322),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.25f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .testTag("live_network_telemetry_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Network & Stream Optimizer",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    val recoveryPhaseText = if (zegoState.recovery.phase != ZegoRecoveryPhase.HEALTHY) {
                        " • ${zegoState.recovery.phase.label}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${connectivity.transport.label} • ${zegoState.connectionState.label}$recoveryPhaseText",
                        fontSize = 12.sp,
                        color = when {
                            !connectivity.isConnected || zegoState.recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> Color(0xFFFCA5A5)
                            zegoState.recovery.phase.isRecovering || zegoState.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING -> Color(0xFFFDE68A)
                            else -> Color(0xFF38BDF8)
                        }
                    )
                }
                if (!connectivity.isConnected ||
                    zegoState.connectionState == ZegoConnectionState.ERROR ||
                    zegoState.connectionState == ZegoConnectionState.RECONNECTING ||
                    zegoState.recovery.phase.isRecovering ||
                    zegoState.recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY
                ) {
                    FilledTonalButton(
                        onClick = onReconnectNow,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("telemetry_reconnect_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFEF4444),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reconnect", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reconnect", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            val noticeBannerText = zegoState.recovery.statusMessage?.takeIf {
                zegoState.recovery.phase != ZegoRecoveryPhase.HEALTHY && it.isNotBlank()
            } ?: telemetry.adaptiveNotice
            if (!noticeBannerText.isNullOrBlank()) {
                val isRecoveringNotice = zegoState.recovery.phase.isRecovering ||
                    zegoState.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING
                val noticeAccent = when {
                    zegoState.recovery.phase == ZegoRecoveryPhase.RECOVERED -> Color(0xFF34D399)
                    isRecoveringNotice -> Color(0xFFF59E0B)
                    zegoState.recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> Color(0xFFF87171)
                    else -> Color(0xFF38BDF8)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = noticeAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, noticeAccent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AutoGraph, contentDescription = null, tint = noticeAccent, modifier = Modifier.size(16.dp))
                        Text(
                            text = noticeBannerText,
                            fontSize = 11.5.sp,
                            color = Color.White
                        )
                    }
                }
            }

            // Upload & Download real-time metric cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryMetricCard(
                    title = "Upload (Stream)",
                    accent = Color(0xFF34D399),
                    qualityLabel = telemetry.upstreamQuality.label,
                    lines = listOf(
                        "Bitrate" to "${telemetry.uploadKbps.toInt()} kbps",
                        "Frame Rate" to String.format(Locale.US, "%.0f fps", telemetry.uploadFps),
                        "Ping (RTT)" to "${telemetry.uploadRttMs} ms",
                        "Packet Loss" to String.format(Locale.US, "%.1f%%", telemetry.uploadPacketLossPct),
                        "Encoder" to if (telemetry.isHardwareEncode) "Hardware" else "Software"
                    ),
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricCard(
                    title = "Download (Play)",
                    accent = Color(0xFF38BDF8),
                    qualityLabel = telemetry.downstreamQuality.label,
                    lines = listOf(
                        "Bitrate" to "${telemetry.downloadKbps.toInt()} kbps",
                        "Render FPS" to String.format(Locale.US, "%.0f fps", telemetry.downloadFps),
                        "Latency" to "${telemetry.downloadDelayMs} ms",
                        "Freeze Rate" to String.format(Locale.US, "%.1f/m", telemetry.videoBreakRate),
                        "Decoder" to if (telemetry.isHardwareDecode) "Hardware" else "Software"
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // Auto Quality Optimization toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF191F36),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Auto Video Quality",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Active: ${telemetry.effectiveVideoPreset} • Target: ${telemetry.userTargetPreset}",
                            fontSize = 11.5.sp,
                            color = Color(0xFFA5B4FC)
                        )
                    }
                    Switch(
                        checked = telemetry.autoQualityEnabled,
                        onCheckedChange = onToggleAutoQuality,
                        modifier = Modifier.testTag("auto_quality_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF10B981)
                        )
                    )
                }
            }

            if (canAdjustVideoQuality) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (telemetry.autoQualityEnabled) "Maximum Target Quality" else "Locked Video Quality",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFCBD5E1)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoQualityLadder.orderedLowestToHighest.forEach { preset ->
                            val selected = telemetry.userTargetPreset == preset
                            val short = preset.removePrefix("SD ").removePrefix("HD ").removePrefix("Full HD ")
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFF6366F1) else Color(0xFF1C223B),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) Color(0xFFA5B4FC) else Color.White.copy(alpha = 0.12f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectVideoQuality(preset) }
                                    .testTag("quality_preset_${short.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                    Text(
                                        text = short,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = Color.White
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
private fun TelemetryMetricCard(
    title: String,
    accent: Color,
    qualityLabel: String,
    lines: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF171C31),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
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
                Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accent)
                Text(qualityLabel, fontSize = 10.sp, color = Color(0xFFE2E8F0))
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            lines.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(k, fontSize = 11.sp, color = Color(0xFF94A3B8))
                    Text(v, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
    }
}

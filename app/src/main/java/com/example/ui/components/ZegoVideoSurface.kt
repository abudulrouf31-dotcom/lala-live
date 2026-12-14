package com.example.ui.components

import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.live.network.ZegoRecoveryPhase
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSessionUiState

/**
 * Local host/co-host camera surface bound directly to ZEGOCLOUD Express `ZegoCanvas`.
 * Uses OnAttachStateChangeListener + post so ZEGOCLOUD always receives an attached TextureView
 * without interfering with Zego SDK's internal SurfaceTextureListener.
 */
@Composable
fun ZegoLocalPreviewSurface(
    onBindView: (TextureView) -> Unit,
    onUnbindView: (TextureView) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnBind by androidx.compose.runtime.rememberUpdatedState(onBindView)
    val currentOnUnbind by androidx.compose.runtime.rememberUpdatedState(onUnbindView)
    val textureView = remember(context) { TextureView(context) }

    DisposableEffect(textureView) {
        val attachListener = object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                textureView.post { currentOnBind(textureView) }
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                currentOnUnbind(textureView)
            }
        }
        textureView.addOnAttachStateChangeListener(attachListener)
        if (textureView.isAttachedToWindow) {
            textureView.post { currentOnBind(textureView) }
        }
        onDispose {
            textureView.removeOnAttachStateChangeListener(attachListener)
            currentOnUnbind(textureView)
        }
    }

    AndroidView(
        factory = { textureView },
        update = { view ->
            if (view.isAttachedToWindow) {
                view.post { currentOnBind(view) }
            }
        },
        modifier = modifier.testTag("zego_local_video_surface")
    )
}

/**
 * Remote broadcaster or seated video co-host surface bound to `startPlayingStream(streamId, ZegoCanvas)`.
 * Unbinding on minimize/PiP cleanly keeps remote audio playing without ending the session.
 */
@Composable
fun ZegoRemoteVideoSurface(
    streamId: String,
    onBindRemoteView: (String, TextureView) -> Unit,
    onUnbindRemoteView: (String, TextureView) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnBind by androidx.compose.runtime.rememberUpdatedState(onBindRemoteView)
    val currentOnUnbind by androidx.compose.runtime.rememberUpdatedState(onUnbindRemoteView)
    val textureView = remember(context, streamId) { TextureView(context) }

    DisposableEffect(streamId, textureView) {
        val attachListener = object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                textureView.post { currentOnBind(streamId, textureView) }
            }

            override fun onViewDetachedFromWindow(v: android.view.View) {
                currentOnUnbind(streamId, textureView)
            }
        }
        textureView.addOnAttachStateChangeListener(attachListener)
        if (textureView.isAttachedToWindow) {
            textureView.post { currentOnBind(streamId, textureView) }
        }
        onDispose {
            textureView.removeOnAttachStateChangeListener(attachListener)
            currentOnUnbind(streamId, textureView)
        }
    }

    AndroidView(
        factory = { textureView },
        update = { view ->
            if (view.isAttachedToWindow) {
                view.post { currentOnBind(streamId, view) }
            }
        },
        modifier = modifier.testTag("zego_remote_video_surface_$streamId")
    )
}

/**
 * Compact live RTC status badge showing real ZEGOCLOUD connection state or setup-required indicator.
 */
@Composable
fun ZegoRtcStatusChip(
    zegoState: ZegoSessionUiState,
    modifier: Modifier = Modifier
) {
    val recovery = zegoState.recovery
    val (dotColor, bgColor, text) = when {
        recovery.phase == ZegoRecoveryPhase.RECOVERED -> Triple(
            Color(0xFF10B981),
            Color(0x99064E3B),
            "Restored"
        )
        recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING -> Triple(
            Color(0xFFF59E0B),
            Color(0x9978350F),
            "Weak Signal"
        )
        recovery.phase == ZegoRecoveryPhase.RECONNECTING_SESSION && recovery.attempt > 0 -> Triple(
            Color(0xFFF59E0B),
            Color(0x9978350F),
            "Retry ${recovery.attempt}/${recovery.maxAttempts}"
        )
        recovery.phase.isRecovering -> Triple(
            Color(0xFFF59E0B),
            Color(0x9978350F),
            "Reconnecting"
        )
        recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> Triple(
            Color(0xFFEF4444),
            Color(0x997F1D1D),
            "Tap Retry"
        )
        else -> when (zegoState.connectionState) {
            ZegoConnectionState.CONNECTED -> Triple(
                Color(0xFF10B981),
                Color(0x99064E3B),
                if (zegoState.isPublishing) "Zego ON" else "Zego Live"
            )
            ZegoConnectionState.CONNECTING,
            ZegoConnectionState.FETCHING_TOKEN -> Triple(
                Color(0xFF38BDF8),
                Color(0x990C4A6E),
                "Zego..."
            )
            ZegoConnectionState.RECONNECTING -> Triple(
                Color(0xFFF59E0B),
                Color(0x9978350F),
                "Reconnecting"
            )
            ZegoConnectionState.ERROR,
            ZegoConnectionState.DISCONNECTED -> Triple(
                Color(0xFFEF4444),
                Color(0x997F1D1D),
                "Zego Off"
            )
            ZegoConnectionState.UNCONFIGURED -> Triple(
                Color(0xFFF59E0B),
                Color(0x993B1D5E),
                "Zego Setup"
            )
            ZegoConnectionState.IDLE -> Triple(
                Color(0xFF94A3B8),
                Color(0x771E293B),
                "Zego Ready"
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(0.7.dp, dotColor.copy(alpha = 0.7f)),
        modifier = modifier.testTag("zego_rtc_status_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = text,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

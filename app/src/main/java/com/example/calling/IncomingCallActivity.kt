package com.example.calling

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.MainActivity
import com.example.notifications.LalaNotificationDispatcher

/**
 * WhatsApp-style full-screen Incoming Call Activity supporting lock-screen and background wake-up.
 * Plays real looping ringtone via [CallRingtoneController] and routes Accept/Reject actions cleanly
 * into [MainActivity] / Firestore call state.
 */
class IncomingCallActivity : ComponentActivity() {

    private var callId: String = ""
    private var callerName: String = "LALA LIVE Caller"
    private var callerAvatar: String = ""
    private var callType: String = "video"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenDisplay()

        callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
        callerName = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty().ifBlank { "LALA LIVE Caller" }
        callerAvatar = intent.getStringExtra(EXTRA_CALLER_AVATAR).orEmpty()
        callType = intent.getStringExtra(EXTRA_CALL_TYPE).orEmpty().ifBlank { "video" }

        CallRingtoneController.startRinging(this, callId.ifBlank { "incoming" }) {
            LalaNotificationDispatcher.cancelForCall(this, callId)
            finish()
        }

        setContent {
            IncomingCallFullScreenContent(
                callerName = callerName,
                callerAvatar = callerAvatar,
                isVideo = callType.equals("video", ignoreCase = true),
                onAccept = {
                    CallRingtoneController.stopRinging()
                    LalaNotificationDispatcher.cancelForCall(this, callId)
                    val launch = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("lala_notif_type", "call")
                        putExtra("lala_call_id", callId)
                        putExtra("lala_call_action", "accept")
                    }
                    startActivity(launch)
                    finish()
                },
                onReject = {
                    CallRingtoneController.stopRinging()
                    LalaNotificationDispatcher.cancelForCall(this, callId)
                    val launch = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("lala_notif_type", "call")
                        putExtra("lala_call_id", callId)
                        putExtra("lala_call_action", "reject")
                    }
                    startActivity(launch)
                    finish()
                }
            )
        }
    }

    override fun onDestroy() {
        CallRingtoneController.stopRinging()
        super.onDestroy()
    }

    private fun configureLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    companion object {
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_CALLER_NAME = "extra_caller_name"
        const val EXTRA_CALLER_AVATAR = "extra_caller_avatar"
        const val EXTRA_CALL_TYPE = "extra_call_type"

        fun createIntent(
            context: Context,
            callId: String,
            callerName: String,
            callerAvatar: String = "",
            callType: String = "video"
        ): Intent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_CALLER_AVATAR, callerAvatar)
            putExtra(EXTRA_CALL_TYPE, callType)
        }
    }
}

@Composable
private fun IncomingCallFullScreenContent(
    callerName: String,
    callerAvatar: String,
    isVideo: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val gold = Color(0xFFF5C451)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A090F), Color(0xFF1A1328), Color(0xFF0B0A10))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 36.dp)
            .testTag("incoming_call_fullscreen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = gold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, gold.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = null,
                            tint = gold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isVideo) "LALA LIVE Video Call" else "LALA LIVE Audio Call",
                            color = Color(0xFFFFE6A3),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .border(3.dp, gold, CircleShape)
                        .background(Color(0xFF1D1730)),
                    contentAlignment = Alignment.Center
                ) {
                    if (callerAvatar.isNotBlank()) {
                        AsyncImage(
                            model = callerAvatar,
                            contentDescription = callerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = callerName.take(1).uppercase(),
                            color = gold,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Text(
                    text = callerName,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Incoming encrypted call…",
                    color = Color(0xFFCBD5E1),
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingActionButton(
                        onClick = onReject,
                        containerColor = Color(0xFFEF4444),
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp).testTag("incoming_call_reject_btn")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Decline Call", modifier = Modifier.size(32.dp))
                    }
                    Text("Decline", color = Color(0xFFFCA5A5), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingActionButton(
                        onClick = onAccept,
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp).testTag("incoming_call_accept_btn")
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = "Accept Call",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Text("Accept", color = Color(0xFF6EE7B7), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

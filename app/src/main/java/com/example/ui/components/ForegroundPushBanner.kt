package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notifications.LalaNotificationPayload
import com.example.notifications.LalaNotificationType
import kotlinx.coroutines.delay

/**
 * Luxury floating top notification banner displayed when an FCM push arrives
 * while the user is actively using LALA LIVE in the foreground.
 */
@Composable
fun ForegroundPushBanner(
    payload: LalaNotificationPayload?,
    onOpen: (LalaNotificationPayload) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(payload?.eventId) {
        if (payload != null) {
            val durationMs = if (payload.type == LalaNotificationType.CALL) 12_000L else 4_500L
            delay(durationMs)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = payload != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        val item = payload ?: return@AnimatedVisibility
        val accent = when (item.type) {
            LalaNotificationType.CALL -> Color(0xFF34D399)
            LalaNotificationType.MESSAGE -> Color(0xFF60A5FA)
            LalaNotificationType.GIFT -> LalaLuxuryColors.GoldBright
            LalaNotificationType.HOST_LIVE -> Color(0xFFF472B6)
            LalaNotificationType.FOLLOWER -> Color(0xFFFBBF24)
            LalaNotificationType.ROOM_INVITE -> Color(0xFF38BDF8)
            LalaNotificationType.VIP -> Color(0xFFF59E0B)
            LalaNotificationType.SYSTEM -> Color(0xFFC084FC)
        }
        val icon = when (item.type) {
            LalaNotificationType.CALL -> Icons.Default.Call
            LalaNotificationType.MESSAGE -> Icons.Default.ChatBubble
            LalaNotificationType.GIFT -> Icons.Default.CardGiftcard
            LalaNotificationType.HOST_LIVE -> Icons.Default.LiveTv
            LalaNotificationType.FOLLOWER -> Icons.Default.PersonAdd
            LalaNotificationType.ROOM_INVITE -> Icons.Default.RecordVoiceOver
            LalaNotificationType.VIP -> Icons.Default.WorkspacePremium
            LalaNotificationType.SYSTEM -> Icons.Default.NotificationsActive
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xF5120826),
            border = BorderStroke(1.2.dp, accent.copy(alpha = 0.85f)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(item) }
                .testTag("foreground_push_banner")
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
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.10f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = item.type.channelName,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.body,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("foreground_push_dismiss")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Dismiss notification",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LiveRoom
import com.example.data.PublicProfile

/**
 * Resolves the currently active Live or Party room that [targetUid] is either:
 * 1. Hosting directly (`room.hostUid == targetUid`), OR
 * 2. Seated on mic inside (`profile.currentLiveRoomId` matching an active live room).
 */
fun resolveUserActiveLiveRoom(
    targetUid: String,
    rooms: List<LiveRoom>,
    profile: PublicProfile? = null
): LiveRoom? {
    if (targetUid.isBlank() || rooms.isEmpty()) return null
    val activeRooms = rooms.filter { it.status.equals("live", ignoreCase = true) && it.endedAtMillis == 0L }
    if (activeRooms.isEmpty()) return null

    // 1. Direct host match
    activeRooms.firstOrNull { it.hostUid == targetUid }?.let { return it }

    // 2. Seated in a broadcast / party room via real-time public profile live presence
    val seatedRoomId = profile?.currentLiveRoomId?.trim()?.takeIf { it.isNotBlank() }
    if (seatedRoomId != null) {
        activeRooms.firstOrNull { it.id == seatedRoomId }?.let { return it }
    }
    return null
}

/**
 * Returns true if [targetUid] is currently seated on someone else's live/party broadcast
 * rather than hosting the room themselves.
 */
fun isUserSeatedInRoom(targetUid: String, room: LiveRoom): Boolean =
    room.hostUid != targetUid

/**
 * TikTok-style pulsing LIVE / PARTY ring + compact pill around a user avatar.
 * When [activeLiveRoom] is non-null, tapping the avatar jumps directly into the live/party room.
 */
@Composable
fun TikTokLiveAvatarBadge(
    avatarUri: String?,
    displayName: String,
    activeLiveRoom: LiveRoom?,
    targetUid: String,
    size: Dp = 44.dp,
    frameId: String? = null,
    customFrameUrl: String? = null,
    onAvatarClick: () -> Unit,
    onJoinLiveRoom: (LiveRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeLiveRoom == null) {
        Box(
            modifier = modifier.clickable(onClick = onAvatarClick),
            contentAlignment = Alignment.Center
        ) {
            FramedUserAvatar(
                avatarUri = avatarUri,
                displayName = displayName,
                frameId = frameId,
                frameAssetUrl = customFrameUrl,
                size = size
            )
        }
        return
    }

    val isPartyOrSeated = activeLiveRoom.roomType.equals("voice_party", ignoreCase = true) ||
        isUserSeatedInRoom(targetUid, activeLiveRoom)
    val badgeText = if (isPartyOrSeated) "PARTY" else "LIVE"

    val infiniteTransition = rememberInfiniteTransition(label = "tiktok_live_ring")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_pulse_scale"
    )
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_ring_alpha"
    )

    val ringColors = if (isPartyOrSeated) {
        listOf(Color(0xFF9333EA), Color(0xFFEC4899), Color(0xFF38BDF8))
    } else {
        listOf(Color(0xFFFF2D55), Color(0xFFFF006E), Color(0xFFFF6B35))
    }

    Box(
        modifier = modifier
            .clickable { onJoinLiveRoom(activeLiveRoom) },
        contentAlignment = Alignment.Center
    ) {
        // Outer pulsing TikTok halo ring
        Box(
            modifier = Modifier
                .size(size + 8.dp)
                .scale(pulseScale)
                .border(
                    width = 2.2.dp,
                    brush = Brush.linearGradient(ringColors.map { it.copy(alpha = ringAlpha) }),
                    shape = CircleShape
                )
        )
        // Inner ring framing the avatar
        Box(
            modifier = Modifier
                .size(size + 4.dp)
                .clip(CircleShape)
                .background(Color.White)
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            FramedUserAvatar(
                avatarUri = avatarUri,
                displayName = displayName,
                frameId = frameId,
                frameAssetUrl = customFrameUrl,
                size = size
            )
        }
        // Bottom-center floating LIVE / PARTY pill (TikTok style)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 5.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.horizontalGradient(ringColors))
                .border(1.dp, Color.White, RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 1.5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                color = Color.White,
                fontSize = if (size >= 56.dp) 9.sp else 8.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.4.sp,
                lineHeight = 9.sp
            )
        }
    }
}

/**
 * Compact clickable LIVE / IN PARTY pill button for profile sheets and search cards.
 * Tapping jumps directly into the user's live broadcast or party room.
 */
@Composable
fun LivePresenceActionPill(
    activeLiveRoom: LiveRoom,
    targetUid: String,
    onJoinLiveRoom: (LiveRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSeated = isUserSeatedInRoom(targetUid, activeLiveRoom)
    val isParty = activeLiveRoom.roomType.equals("voice_party", ignoreCase = true)
    val label = when {
        isSeated && isParty -> "In Party • Join"
        isSeated -> "In Live • Join"
        isParty -> "Party LIVE • Watch"
        else -> "LIVE Now • Watch"
    }
    val gradient = if (isParty || isSeated) {
        listOf(Color(0xFF7C3AED), Color(0xFFEC4899))
    } else {
        listOf(Color(0xFFFF2D55), Color(0xFFFF5E3A))
    }

    val infiniteTransition = rememberInfiniteTransition(label = "live_pill_pulse")
    val dotScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_pill_dot"
    )

    Surface(
        onClick = { onJoinLiveRoom(activeLiveRoom) },
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .background(Brush.horizontalGradient(gradient), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = when {
                    isParty || isSeated -> Icons.Default.GraphicEq
                    activeLiveRoom.roomType.equals("video", ignoreCase = true) -> Icons.Default.Videocam
                    else -> Icons.Default.Podcasts
                },
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier
                    .size(14.dp)
                    .scale(dotScale)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

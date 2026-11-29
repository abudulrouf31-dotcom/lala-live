package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.LiveRoom
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.StreamingLevelEngine
import com.example.data.live.MinimizedLiveSession
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSessionUiState
import kotlinx.coroutines.delay

/**
 * Compact 22.dp User Level Badge (Level 1–100).
 * Strictly compact pill/crest geometry (never tall or oversized) with visible level number,
 * 11-tier metallic gradient progression, and optional CEO custom badge artwork URL override.
 */
@Composable
fun CompactLevelBadge(
    level: Int,
    customArtworkUrl: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val clamped = level.coerceIn(1, 100)
    val tier = LevelProgressionEngine.badgeTierForLevel(clamped)
    val grad = Brush.horizontalGradient(
        listOf(Color(tier.primaryHex), Color(tier.secondaryHex))
    )
    val borderColor = Color(tier.borderHex)
    val shape = RoundedCornerShape(11.dp)

    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .height(22.dp)
            .clip(shape)
            .background(grad)
            .border(1.dp, borderColor.copy(alpha = 0.85f), shape)
            .then(clickMod)
            .padding(horizontal = 6.dp)
            .testTag("compact_level_badge_$clamped"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (!customArtworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = customArtworkUrl,
                contentDescription = "Level $clamped emblem",
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            val emblemIcon = when {
                clamped >= 91 -> Icons.Rounded.WorkspacePremium
                clamped >= 81 -> Icons.Rounded.Diamond
                clamped >= 51 -> Icons.Rounded.MilitaryTech
                clamped >= 21 -> Icons.Rounded.Star
                else -> Icons.Rounded.Shield
            }
            Icon(
                imageVector = emblemIcon,
                contentDescription = "Level $clamped tier emblem",
                tint = Color(tier.borderHex),
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = "Lv.$clamped",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Compact 22.dp Separate Streaming Level Badge (Level 1–25).
 * Visually distinct from User Level 1–100 (uses live broadcast wave crest & "SLv." prefix).
 */
@Composable
fun CompactStreamingLevelBadge(
    streamingLevel: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val clamped = streamingLevel.coerceIn(1, 25)
    val tier = StreamingLevelEngine.tierForLevel(clamped)
    val shape = RoundedCornerShape(11.dp)
    val grad = Brush.horizontalGradient(listOf(Color(tier.primaryHex), Color(tier.secondaryHex)))
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        modifier = modifier
            .height(22.dp)
            .clip(shape)
            .background(grad)
            .border(1.dp, Color(tier.borderHex).copy(alpha = 0.9f), shape)
            .then(clickMod)
            .padding(horizontal = 6.dp)
            .testTag("compact_streaming_level_badge_$clamped"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = if (clamped >= 21) Icons.Rounded.AutoAwesome else Icons.Rounded.Podcasts,
            contentDescription = "Streaming Level $clamped",
            tint = Color(tier.borderHex),
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = "SLv.$clamped",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Compact 22.dp Paid VIP Badge (VIP 1–10) — visually and structurally separate from User Level 1–100.
 */
@Composable
fun CompactVipTierBadge(
    vipTier: Int,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    if (vipTier <= 0) return
    val clamped = vipTier.coerceIn(1, 10)
    val shape = RoundedCornerShape(11.dp)
    val bgBrush = if (active) {
        Brush.horizontalGradient(listOf(Color(0xFF2B1900), Color(0xFFB45309), Color(0xFFF59E0B)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF334155), Color(0xFF475569)))
    }
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .height(22.dp)
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, if (active) Color(0xFFFDE047) else Color(0xFF94A3B8), shape)
            .then(clickMod)
            .padding(horizontal = 6.dp)
            .testTag("compact_vip_badge_$clamped"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.WorkspacePremium,
            contentDescription = "VIP $clamped",
            tint = if (active) Color(0xFFFDE047) else Color(0xFFCBD5E1),
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = if (active) "VIP $clamped" else "VIP $clamped (Exp)",
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFFFFBEB),
            maxLines = 1
        )
    }
}

/**
 * Animated Level-Up celebration banner triggered only after verified completed gifting advances the sender's level.
 */
@Composable
fun LevelUpCelebrationOverlay(
    newLevel: Int?,
    customBadgeUrls: Map<String, String> = emptyMap(),
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(newLevel) {
        if (newLevel != null) {
            delay(4500L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = newLevel != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        val lvl = (newLevel ?: 1).coerceIn(1, 100)
        val tier = LevelProgressionEngine.badgeTierForLevel(lvl)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .shadow(12.dp, RoundedCornerShape(18.dp))
                .testTag("level_up_celebration_banner"),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF131326),
            border = BorderStroke(1.2.dp, Color(tier.borderHex))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(tier.primaryHex).copy(alpha = 0.35f),
                                Color(0xFF131326),
                                Color(tier.secondaryHex).copy(alpha = 0.25f)
                            )
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CompactLevelBadge(
                    level = lvl,
                    customArtworkUrl = customBadgeUrls[lvl.toString()]
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LEVEL UP! Welcome to Level $lvl",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "${LevelProgressionEngine.badgeTitleForLevel(lvl)} badge unlocked",
                        color = Color(0xFFD8DDF0),
                        fontSize = 11.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss level up banner",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Floating In-App Mini Live Player shown whenever a host or audience member minimizes a Live
 * or Audio Party room so they can browse other screens without ending the broadcast or losing their seat.
 */
@Composable
fun MiniLivePlayerOverlay(
    session: MinimizedLiveSession,
    liveRoom: LiveRoom?,
    onToggleMute: () -> Unit,
    onRestore: () -> Unit,
    onCloseOrEnd: () -> Unit,
    zegoState: ZegoSessionUiState = ZegoSessionUiState(),
    modifier: Modifier = Modifier
) {
    var elapsed by remember(session.room.id, session.startedAtMillis) {
        mutableIntStateOf(session.currentElapsedSeconds())
    }
    LaunchedEffect(session.room.id, session.startedAtMillis) {
        while (true) {
            elapsed = session.currentElapsedSeconds()
            delay(1000L)
        }
    }

    val room = liveRoom ?: session.room
    val mm = (elapsed / 60).toString().padStart(2, '0')
    val ss = (elapsed % 60).toString().padStart(2, '0')

    Surface(
        modifier = modifier
            .width(184.dp)
            .shadow(14.dp, RoundedCornerShape(16.dp))
            .clickable(onClick = onRestore)
            .testTag("mini_live_player_overlay"),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xEE121324),
        border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.85f))
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    )
                    Text(
                        text = if (session.isHost) "LIVE $mm:$ss" else "ON AIR $mm:$ss",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Viewers",
                        tint = Color(0xFFCBD5E1),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${room.viewerCount.coerceAtLeast(1)}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2B234D)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!room.coverUri.isNullOrBlank()) {
                        AsyncImage(
                            model = room.coverUri,
                            contentDescription = room.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = room.hostName.take(1).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = room.title,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val rtcTag = when (zegoState.connectionState) {
                        ZegoConnectionState.CONNECTED -> "RTC Live"
                        ZegoConnectionState.RECONNECTING -> "Reconnecting"
                        ZegoConnectionState.UNCONFIGURED -> "RTC Pending"
                        else -> "Active"
                    }
                    val sub = if (session.occupiedSeatNumber != null) {
                        "Seat #${session.occupiedSeatNumber} • $rtcTag"
                    } else {
                        "${room.hostName} • $rtcTag"
                    }
                    Text(
                        text = sub,
                        color = Color(0xFFA78BFA),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (session.micMuted) Color(0xFF991B1B) else Color(0xFF1E293B),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clickable(onClick = onToggleMute)
                        .testTag("mini_player_mute_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (session.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (session.micMuted) "Unmute mic" else "Mute mic",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF6D28D9),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clickable(onClick = onRestore)
                        .testTag("mini_player_restore_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "Restore live room",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFDC2626),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clickable(onClick = onCloseOrEnd)
                        .testTag("mini_player_end_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (session.isHost) "End live stream" else "Leave live room",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

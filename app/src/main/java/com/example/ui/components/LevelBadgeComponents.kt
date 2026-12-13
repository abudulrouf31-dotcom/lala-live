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
import androidx.compose.foundation.Image
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness3
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flare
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.LiveRoom
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.MAX_CONFIGURABLE_LEVEL
import com.example.data.level.StreamingLevelEngine
import com.example.data.live.MinimizedLiveSession
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSessionUiState
import kotlinx.coroutines.delay

internal fun wealthEmblemIconForLevel(level: Int): ImageVector = when {
    level >= 90 -> Icons.Rounded.WorkspacePremium
    level >= 70 -> Icons.Rounded.Diamond
    level >= 50 -> Icons.Rounded.Star
    level >= 40 -> Icons.Rounded.Flare
    level >= 30 -> Icons.Rounded.Favorite
    level >= 20 -> Icons.Rounded.Star
    level >= 10 -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.Brightness3
}

/**
 * Unified Wealth Level Badge (Lv.0–Lv.300) used everywhere in LALA LIVE:
 * Me screen, Profile Detail, User DP popups, Live/Party room chat, Viewers, Search, and My Level.
 * Sleek glossy gradient pill with circular left emblem + crisp bold level number.
 */
@Composable
fun CompactLevelBadge(
    level: Int,
    customArtworkUrl: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
    val tier = LevelProgressionEngine.wealthBadgeTierForLevel(clamped)
    val grad = Brush.horizontalGradient(
        listOf(Color(tier.startHex), Color(tier.endHex))
    )
    val borderColor = Color(tier.borderHex)
    val shape = RoundedCornerShape(999.dp)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        modifier = modifier
            .height(20.dp)
            .shadow(elevation = if (clamped >= 50) 3.dp else 1.5.dp, shape = shape, clip = false)
            .clip(shape)
            .background(grad)
            .border(
                width = if (clamped >= 60) 1.15.dp else 0.9.dp,
                color = borderColor.copy(alpha = 0.95f),
                shape = shape
            )
            .then(clickMod)
            .padding(start = 2.5.dp, end = 7.dp)
            .testTag("compact_level_badge_$clamped"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(15.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.55f), Color(tier.emblemBgHex))
                    )
                )
                .border(0.75.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!customArtworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = customArtworkUrl,
                    contentDescription = "Wealth level $clamped emblem",
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = wealthEmblemIconForLevel(clamped),
                    contentDescription = "Wealth level $clamped",
                    tint = if (clamped >= 90) Color(0xFFFFF08A) else Color.White,
                    modifier = Modifier.size(10.5.dp)
                )
            }
        }
        Text(
            text = "$clamped",
            fontSize = 10.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Unified HD Charm Level Badge (Lv.0–Lv.300) earned from receiving gifts/gems.
 * Glossy gradient pill with circular glowing heart emblem + crisp level number.
 */
@Composable
fun CompactCharmLevelBadge(
    level: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
    val tier = LevelProgressionEngine.charmBadgeTierForLevel(clamped)
    val grad = Brush.horizontalGradient(
        listOf(Color(tier.startHex), Color(tier.endHex))
    )
    val shape = RoundedCornerShape(999.dp)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        modifier = modifier
            .height(20.dp)
            .shadow(elevation = if (clamped >= 50) 3.dp else 1.5.dp, shape = shape, clip = false)
            .clip(shape)
            .background(grad)
            .border(
                width = if (clamped >= 60) 1.15.dp else 0.9.dp,
                color = Color(tier.borderHex).copy(alpha = 0.92f),
                shape = shape
            )
            .then(clickMod)
            .padding(start = 2.5.dp, end = 7.dp)
            .testTag("compact_charm_badge_$clamped"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(15.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.30f))
                .border(0.75.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Charm level $clamped",
                tint = Color(tier.heartTintHex),
                modifier = Modifier.size(10.dp)
            )
        }
        Text(
            text = "$clamped",
            fontSize = 10.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Glowing circular Tier Crest Emblem used in the Upgrade Notification privilege card & modal.
 */
@Composable
fun LevelTierEmblemCircle(
    level: Int,
    isCharm: Boolean = false,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
    val colors = if (isCharm) {
        val t = LevelProgressionEngine.charmBadgeTierForLevel(clamped)
        Triple(Color(t.startHex), Color(t.endHex), Color(t.borderHex))
    } else {
        val t = LevelProgressionEngine.wealthBadgeTierForLevel(clamped)
        Triple(Color(t.startHex), Color(t.endHex), Color(t.borderHex))
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(colors.second, colors.first)))
            .border(2.dp, colors.third, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isCharm) Icons.Rounded.Favorite else wealthEmblemIconForLevel(clamped),
            contentDescription = "Level $clamped crest",
            tint = Color.White,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

/**
 * Per-level-tier Entry Animation glowing ribbon strip shown in My Level preview and Live/Party room joins.
 */
@Composable
fun LevelEntryRibbonStrip(
    level: Int,
    displayName: String,
    suffixText: String = "entered the room",
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
    val tier = LevelProgressionEngine.wealthBadgeTierForLevel(clamped)
    val ribbonGrad = Brush.horizontalGradient(
        listOf(
            Color(tier.entryRibbonStartHex).copy(alpha = 0.95f),
            Color(tier.entryRibbonEndHex).copy(alpha = 0.72f),
            Color.Transparent
        )
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(ribbonGrad)
            .border(
                width = 0.8.dp,
                brush = Brush.horizontalGradient(
                    listOf(Color(tier.borderHex).copy(alpha = 0.85f), Color.Transparent)
                ),
                shape = RoundedCornerShape(999.dp)
            )
            .padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CompactLevelBadge(level = clamped)
        Text(
            text = if (compact) displayName else "$displayName $suffixText",
            color = Color.White,
            fontSize = if (compact) 10.5.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact 22.dp Separate Streaming Level Badge (Level 1–25).
 * Visually distinct from User Level (uses live broadcast wave crest & "SLv." prefix).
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
            .height(20.dp)
            .clip(shape)
            .background(grad)
            .border(0.9.dp, Color(tier.borderHex).copy(alpha = 0.9f), shape)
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
            modifier = Modifier.size(11.dp)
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
 * Compact HD Paid VIP Badge (VIP 1–10) with distinct luxury metallic tier styling —
 * strictly displays "VIP 1" through "VIP 10" (never "T1"/"T2").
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
    val shape = RoundedCornerShape(12.dp)
    val (gradColors, borderHex) = if (!active) {
        listOf(Color(0xFF334155), Color(0xFF475569)) to Color(0xFF94A3B8)
    } else when (clamped) {
        1, 2 -> listOf(Color(0xFF2B2118), Color(0xFF8C5A2B), Color(0xFFD69E5C)) to Color(0xFFF6D5A1)
        3, 4 -> listOf(Color(0xFF102A43), Color(0xFF1D4ED8), Color(0xFF38BDF8)) to Color(0xFFBAE6FD)
        5, 6 -> listOf(Color(0xFF3B0764), Color(0xFF7E22CE), Color(0xFFD946EF)) to Color(0xFFF5D0FE)
        7, 8 -> listOf(Color(0xFF450A0A), Color(0xFFB91C1C), Color(0xFFF59E0B)) to Color(0xFFFDE68A)
        else -> listOf(Color(0xFF140D05), Color(0xFF854D0E), Color(0xFFFACC15)) to Color(0xFFFFF08A)
    }
    val bgBrush = Brush.horizontalGradient(gradColors)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .height(22.dp)
            .shadow(elevation = if (clamped >= 7) 4.dp else 2.dp, shape = shape, clip = false)
            .clip(shape)
            .background(bgBrush)
            .border(1.1.dp, borderHex, shape)
            .then(clickMod)
            .padding(horizontal = 7.dp)
            .testTag("compact_vip_badge_$clamped"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.WorkspacePremium,
            contentDescription = "VIP $clamped",
            tint = if (active) Color(0xFFFFF08A) else Color(0xFFCBD5E1),
            modifier = Modifier.size(12.5.dp)
        )
        Text(
            text = if (active) "VIP $clamped" else "VIP EXP",
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Animated 3D Rocket Level-Up celebration banner triggered when a user levels up in LALA LIVE.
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
            delay(4800L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = newLevel != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        val lvl = (newLevel ?: 1).coerceIn(1, MAX_CONFIGURABLE_LEVEL)
        val tier = LevelProgressionEngine.wealthBadgeTierForLevel(lvl)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .shadow(16.dp, RoundedCornerShape(20.dp))
                .testTag("level_up_celebration_banner"),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1A120E),
            border = BorderStroke(1.3.dp, Color(tier.borderHex))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(tier.startHex).copy(alpha = 0.38f),
                                Color(0xFF211610),
                                Color(tier.endHex).copy(alpha = 0.28f)
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_level_upgrade_rocket_1796229664820),
                    contentDescription = "Level Up Rocket",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(12.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "LEVEL UP!",
                            color = Color(0xFFFFE58F),
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp
                        )
                        CompactLevelBadge(
                            level = lvl,
                            customArtworkUrl = customBadgeUrls[lvl.toString()]
                        )
                    }
                    Text(
                        text = "A higher level will make you cooler in LALA LIVE",
                        color = Color(0xFFF3E8D2),
                        fontSize = 11.sp,
                        maxLines = 2
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss level up banner",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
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

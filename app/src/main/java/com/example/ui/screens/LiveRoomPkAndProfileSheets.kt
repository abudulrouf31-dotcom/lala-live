package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.layout.ContentScale
import com.example.data.*
import com.example.data.level.LevelConfig
import com.example.data.pk.PkBattleDoc
import com.example.ui.components.CompactCharmLevelBadge
import com.example.ui.components.CompactLevelBadge
import com.example.ui.components.FramedUserAvatar
import com.example.ui.components.LalaAsyncImage
import com.example.ui.components.LalaAvatarBadge
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await

private val PkPurpleStart = Color(0xFF9B4DFF)
private val PkPurpleEnd = Color(0xFF7B3AED)
private val PkPinkAccent = Color(0xFFEC4899)
private val CardInkPrimary = Color(0xFF181A24)
private val CardInkMuted = Color(0xFF8C92A4)

/**
 * Reference-matched User Profile Card Bottom Sheet (Screenshots 3 & 11).
 * Opens whenever tapping any user's avatar or name in Live, Party, Viewers, Chat, Seats, or PK.
 * Shows Verified green checkmark ONLY when face-verified (verified == true); otherwise shows Unverified badge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveUserProfileCardSheet(
    displayName: String,
    numericId: String,
    avatarUri: String?,
    frameId: String? = null,
    frameAssetUrl: String? = null,
    targetUid: String = "",
    countryCode: String = "PK",
    countryLabel: String = "Pakistan",
    gender: String = "Male",
    age: Int = 24,
    wealthLevel: Int = 1,
    charmLevel: Int = 1,
    wealthExp: Long = 0L,
    charmExp: Long = 0L,
    giftCatalog: List<GiftCenterItem> = emptyList(),
    wealthThresholds: List<Long> = LevelConfig().effectiveWealthThresholds(),
    charmThresholds: List<Long> = LevelConfig().effectiveCharmThresholds(),
    vipTier: Int = 0,
    role: String = "user",
    agencyName: String? = null,
    followersCount: Int = 0,
    receivedGiftsCount: Int = 0,
    verified: Boolean = false,
    isSelf: Boolean = false,
    isFollowing: Boolean = false,
    isHostViewer: Boolean = false,
    seat: LiveRoomSeat? = null,
    seatSupportsVideo: Boolean = false,
    onToggleFollow: (() -> Unit)? = null,
    onToggleMic: (() -> Unit)? = null,
    onToggleCamera: (() -> Unit)? = null,
    onLeaveSeat: (() -> Unit)? = null,
    onHostMute: (() -> Unit)? = null,
    onHostOffSeat: (() -> Unit)? = null,
    onHostKick: (() -> Unit)? = null,
    onReportUser: (() -> Unit)? = null,
    activeLiveRoom: LiveRoom? = null,
    onJoinActiveLiveRoom: ((LiveRoom) -> Unit)? = null,
    onSendGift: () -> Unit,
    onOpenChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cleanId = numericId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }
    val flagEmoji = remember(countryCode, countryLabel) {
        CountryCatalog.flagFor(countryCode.ifBlank { countryLabel })
    }
    val resolvedCountry = remember(countryCode, countryLabel) {
        countryLabel.takeIf { it.isNotBlank() }
            ?: CountryCatalog.allCountries.firstOrNull { it.isoCode.equals(countryCode, ignoreCase = true) }?.name
            ?: "Global"
    }
    val isFemale = gender.equals("female", ignoreCase = true) || gender.equals("woman", ignoreCase = true)
    val genderSymbol = if (isFemale) "♀" else "♂"
    val genderBg = if (isFemale) Color(0xFFFF69B4) else Color(0xFF4AA8FF)
    val unlockedLevelMedals = remember(wealthLevel, charmLevel) {
        autoUnlockedLevelMedals(wealthLevel.coerceAtLeast(1), charmLevel.coerceAtLeast(1))
    }
    val activeGiftCatalog = remember(giftCatalog) {
        giftCatalog.filter { it.isAvailableForPurchase() }
    }
    var levelPopupIsWealth by remember { mutableStateOf<Boolean?>(null) }
    var showMedalsPopup by remember { mutableStateOf(false) }
    var showGiftWallSheet by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFE2E5EC)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with optional Report shield icon on right + Centered overlapping avatar
            Box(modifier = Modifier.fillMaxWidth()) {
                if (!isSelf && onReportUser != null) {
                    IconButton(
                        onClick = {
                            onDismiss()
                            onReportUser()
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(38.dp)
                            .testTag("profile_card_report_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = "Report user",
                            tint = Color(0xFF9CA3AF),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier.align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    if (activeLiveRoom != null && onJoinActiveLiveRoom != null) {
                        com.example.ui.components.TikTokLiveAvatarBadge(
                            avatarUri = avatarUri,
                            displayName = displayName,
                            activeLiveRoom = activeLiveRoom,
                            targetUid = targetUid,
                            size = 82.dp,
                            frameId = frameId,
                            customFrameUrl = frameAssetUrl,
                            onAvatarClick = {
                                onDismiss()
                                onJoinActiveLiveRoom(activeLiveRoom)
                            },
                            onJoinLiveRoom = { roomToJoin ->
                                onDismiss()
                                onJoinActiveLiveRoom(roomToJoin)
                            }
                        )
                    } else {
                        FramedUserAvatar(
                            avatarUri = avatarUri,
                            displayName = displayName,
                            frameId = frameId,
                            frameAssetUrl = frameAssetUrl,
                            size = 82.dp,
                            userLevel = wealthLevel,
                            vipTier = vipTier
                        )
                    }
                }
            }

            if (activeLiveRoom != null && onJoinActiveLiveRoom != null) {
                Spacer(Modifier.height(10.dp))
                com.example.ui.components.LivePresenceActionPill(
                    activeLiveRoom = activeLiveRoom,
                    targetUid = targetUid,
                    onJoinLiveRoom = { roomToJoin ->
                        onDismiss()
                        onJoinActiveLiveRoom(roomToJoin)
                    }
                )
            }

            Spacer(Modifier.height(10.dp))

            // Bold Name + Country Flag + Compact Gender/Age pill + Face-Verified Green Checkmark (ONLY if verified!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text(
                    text = displayName.ifBlank { "Lala Creator" },
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CardInkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(text = flagEmoji, fontSize = 15.sp)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = genderBg
                ) {
                    Text(
                        text = "$genderSymbol${age.coerceIn(18, 99)}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                    )
                }
                if (verified) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Face Verified",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFF3F4F6)
                    ) {
                        Text(
                            text = "Unverified",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF9CA3AF),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // ID: XXXXXXX + Copy + Location Pin Country
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("LALA ID", cleanId))
                            Toast.makeText(context, "Copied ID: $cleanId", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "ID: $cleanId",
                        fontSize = 12.5.sp,
                        color = Color(0xFF6B7280),
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Copy ID",
                        tint = Color(0xFF9CA3AF),
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text("|", fontSize = 11.sp, color = Color(0xFFD1D5DB))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = Color(0xFF9CA3AF),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = resolvedCountry,
                        fontSize = 12.5.sp,
                        color = Color(0xFF6B7280),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Role / VIP / Staff / Agency / Influencer Badges Strip
            val hasRoleBadges = role.equals("ceo", true) || role.equals("admin", true) ||
                vipTier > 0 || !agencyName.isNullOrBlank() || followersCount >= 100
            if (hasRoleBadges) {
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (role.equals("ceo", true) || role.equals("admin", true)) {
                        item {
                            ProfileRankPill("👑 Admin", Color(0xFF2B1B0F), Color(0xFFFDE68A))
                        }
                    }
                    if (vipTier > 0) {
                        item {
                            ProfileRankPill("VIP$vipTier", Color(0xFF92400E), Color(0xFFFFF3C4))
                        }
                    }
                    if (!agencyName.isNullOrBlank()) {
                        item {
                            ProfileRankPill("⭐ ${agencyName.take(14)}", Color(0xFF1E1B4B), Color(0xFFE0E7FF))
                        }
                    }
                    if (followersCount >= 100) {
                        item {
                            ProfileRankPill("✨ Influencer", Color(0xFF6D28D9), Color.White)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Side-by-side Wealth Level (warm gold) & Charm Level (soft pink) Cards — tap to view exact 0%-100% progress
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFFF7D6), Color(0xFFFFECB3))
                            )
                        )
                        .clickable { levelPopupIsWealth = true }
                        .testTag("profile_card_wealth_level_btn")
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFFFBBF24), Color(0xFFF59E0B)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("💎", fontSize = 15.sp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Wealth level", fontSize = 11.5.sp, color = Color(0xFF92400E), fontWeight = FontWeight.Medium)
                            Text(
                                text = "Lv.${wealthLevel.coerceAtLeast(1)}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF78350F)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFFEDF7), Color(0xFFFFD8EE))
                            )
                        )
                        .clickable { levelPopupIsWealth = false }
                        .testTag("profile_card_charm_level_btn")
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFFF472B6), Color(0xFFEC4899)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⭐", fontSize = 15.sp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Charm level", fontSize = 11.5.sp, color = Color(0xFF9D174D), fontWeight = FontWeight.Medium)
                            Text(
                                text = "Lv.${charmLevel.coerceAtLeast(1)}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF831843)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Clean Auto-Unlocking Level Medals Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFFBF0), Color(0xFFFFF1C7))))
                    .clickable { showMedalsPopup = true }
                    .testTag("profile_card_medals_strip")
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Level Medals", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CardInkPrimary)
                        Text(
                            "(${unlockedLevelMedals.size}/${LalaMilestoneLevelMedals.size} unlocked)",
                            fontSize = 11.5.sp,
                            color = CardInkMuted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (unlockedLevelMedals.isEmpty()) {
                            Text("Reach Lv.10", fontSize = 11.sp, color = Color(0xFF92400E), fontWeight = FontWeight.SemiBold)
                        } else {
                            unlockedLevelMedals.take(4).forEach { m ->
                                Text(m.emoji, fontSize = 20.sp)
                            }
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color(0xFF9CA3AF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Dynamic Gift Wall Strip (connected to live giftCatalog + received gifts)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFF5FA), Color(0xFFFFE4F2))))
                    .clickable { showGiftWallSheet = true }
                    .testTag("profile_card_gift_wall_strip")
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Gift Wall", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CardInkPrimary)
                        val catalogTotal = activeGiftCatalog.size.coerceAtLeast(1)
                        Text(
                            text = if (receivedGiftsCount > 0) "$receivedGiftsCount received • $catalogTotal gifts" else "0/$catalogTotal lit",
                            fontSize = 11.5.sp,
                            color = CardInkMuted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val previewGifts = activeGiftCatalog.take(3)
                        if (previewGifts.isEmpty()) {
                            Text("🎁", fontSize = 20.sp)
                            Text("💎", fontSize = 20.sp)
                            Text("👑", fontSize = 20.sp)
                        } else {
                            previewGifts.forEach { g ->
                                Text(g.emoji.ifBlank { "🎁" }, fontSize = 20.sp)
                            }
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color(0xFF9CA3AF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Bottom Action Bar
            if (isSelf && seat != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onToggleMic != null) {
                        OutlinedButton(
                            onClick = { onToggleMic(); onDismiss() },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(if (seat.muted) Icons.Default.Mic else Icons.Default.MicOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (seat.muted) "Unmute" else "Mute", fontSize = 12.5.sp)
                        }
                    }
                    if (seatSupportsVideo && onToggleCamera != null) {
                        OutlinedButton(
                            onClick = { onToggleCamera(); onDismiss() },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(if (seat.videoEnabled) Icons.Default.VideocamOff else Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (seat.videoEnabled) "Cam Off" else "Cam On", fontSize = 12.5.sp)
                        }
                    }
                    if (seat.seatNumber != 1 && onLeaveSeat != null) {
                        Button(
                            onClick = { onLeaveSeat(); onDismiss() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text("Leave", fontSize = 12.5.sp)
                        }
                    }
                }
            } else if (!isSelf) {
                // Screenshot 11 Bottom Action Row: [ Chat ]  ( Gift )  [ + Follow ]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onDismiss(); onOpenChat() },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.2.dp, Color(0xFFE0D7F9)),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("profile_card_chat_btn")
                    ) {
                        Text("Chat", color = Color(0xFF7C3AED), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFFFD1E8), Color(0xFFFFA6D5))))
                            .clickable { onDismiss(); onSendGift() }
                            .testTag("profile_card_gift_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CardGiftcard,
                            contentDescription = "Send Gift",
                            tint = Color(0xFFDB2777),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (isFollowing) {
                                    Brush.horizontalGradient(listOf(Color(0xFFE5E7EB), Color(0xFFD1D5DB)))
                                } else {
                                    Brush.horizontalGradient(listOf(PkPurpleStart, PkPurpleEnd))
                                }
                            )
                            .clickable {
                                onToggleFollow?.invoke()
                            }
                            .testTag("profile_card_follow_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFollowing) "Following" else "+ Follow",
                            color = if (isFollowing) Color(0xFF374151) else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                if (isHostViewer && seat != null && seat.seatNumber != 1) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onHostMute != null) {
                            OutlinedButton(onClick = { onHostMute(); onDismiss() }, modifier = Modifier.weight(1f)) {
                                Text(if (seat.muted) "Unmute" else "Mute", fontSize = 11.5.sp)
                            }
                        }
                        if (onHostOffSeat != null) {
                            OutlinedButton(onClick = { onHostOffSeat(); onDismiss() }, modifier = Modifier.weight(1f)) {
                                Text("Off Seat", fontSize = 11.5.sp)
                            }
                        }
                        if (onHostKick != null) {
                            Button(
                                onClick = { onHostKick(); onDismiss() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Kick", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    levelPopupIsWealth?.let { isWealth ->
        LevelProgressQuickDialog(
            isWealth = isWealth,
            currentLevel = if (isWealth) wealthLevel.coerceAtLeast(1) else charmLevel.coerceAtLeast(1),
            currentExp = if (isWealth) wealthExp.coerceAtLeast(0L) else charmExp.coerceAtLeast(0L),
            thresholds = if (isWealth) wealthThresholds else charmThresholds,
            onDismiss = { levelPopupIsWealth = null }
        )
    }

    if (showMedalsPopup) {
        val unlockedIds = remember(unlockedLevelMedals) { unlockedLevelMedals.map { it.id }.toSet() }
        AlertDialog(
            onDismissRequest = { showMedalsPopup = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "$displayName • Level Medals (${unlockedIds.size}/${LalaMilestoneLevelMedals.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CardInkPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LalaMilestoneLevelMedals.forEach { medal ->
                        val unlocked = medal.id in unlockedIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (unlocked) Color(0xFFFFFBEB) else Color(0xFFF3F4F6),
                            border = BorderStroke(
                                1.dp,
                                if (unlocked) Color(0xFFF59E0B) else Color(0xFFE5E7EB)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(medal.emoji, fontSize = 20.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = medal.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (unlocked) CardInkPrimary else Color(0xFF6B7280)
                                    )
                                    Text(
                                        text = medal.description,
                                        fontSize = 11.sp,
                                        color = Color(0xFF6B7280)
                                    )
                                }
                                Text(
                                    text = if (unlocked) "Unlocked" else "Locked",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (unlocked) Color(0xFF059669) else Color(0xFF9CA3AF)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMedalsPopup = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showGiftWallSheet) {
        DynamicGiftWallBottomSheet(
            targetUid = targetUid,
            displayName = displayName,
            giftCatalog = giftCatalog,
            onDismiss = { showGiftWallSheet = false }
        )
    }
}

/**
 * Dynamic Gift Wall Bottom Sheet connected live to the Admin Panel's `giftCatalog`
 * AND the user's real received gifts in Firestore (`giftTransactions` where `receiverUid == targetUid`).
 * Any new gift added in Admin Panel automatically appears here!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynamicGiftWallBottomSheet(
    targetUid: String,
    displayName: String,
    giftCatalog: List<GiftCenterItem>,
    onDismiss: () -> Unit
) {
    val activeCatalog = remember(giftCatalog) {
        giftCatalog.filter { it.isAvailableForPurchase() }.sortedBy { it.effectiveCoinCost() }
    }
    var receivedByGiftId by remember(targetUid) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var receivedByName by remember(targetUid) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var isLoading by remember(targetUid) { mutableStateOf(true) }

    val sheetContext = LocalContext.current
    LaunchedEffect(targetUid) {
        if (targetUid.isBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        try {
            val snap = FirebaseFirestore.getInstance(
                sheetContext.getString(com.example.R.string.firestore_database_id)
            )
                .collection("giftTransactions")
                .whereEqualTo("receiverUid", targetUid)
                .limit(200)
                .get()
                .await()
            val idMap = mutableMapOf<String, Int>()
            val nameMap = mutableMapOf<String, Int>()
            for (doc in snap.documents) {
                val tx = doc.toObject(GiftTransaction::class.java) ?: continue
                val qty = tx.quantity.coerceAtLeast(1)
                if (tx.giftId.isNotBlank()) {
                    idMap[tx.giftId] = (idMap[tx.giftId] ?: 0) + qty
                }
                if (tx.giftName.isNotBlank()) {
                    val key = tx.giftName.trim().lowercase()
                    nameMap[key] = (nameMap[key] ?: 0) + qty
                }
            }
            receivedByGiftId = idMap
            receivedByName = nameMap
        } catch (_: Exception) {
            // Gracefully show catalog with 0 counts on network/rule error
        } finally {
            isLoading = false
        }
    }

    val countsPerGift = remember(activeCatalog, receivedByGiftId, receivedByName) {
        activeCatalog.associate { g ->
            val byId = receivedByGiftId[g.id] ?: 0
            val byName = receivedByName[g.name.trim().lowercase()] ?: 0
            g.id to maxOf(byId, byName)
        }
    }
    val litCount = countsPerGift.values.count { it > 0 }
    val totalReceived = countsPerGift.values.sum()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171126),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding()
                .testTag("dynamic_gift_wall_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$displayName's Gift Wall",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Lit: $litCount / ${activeCatalog.size} • Total Received: $totalReceived",
                        color = Color(0xFFFDE68A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close Gift Wall", tint = Color.White)
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFFF59E0B), strokeWidth = 2.5.dp)
                }
            } else if (activeCatalog.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No gifts in catalog yet. Add gifts in Admin Panel to populate the Gift Wall.",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                ) {
                    items(activeCatalog, key = { it.id }) { gift ->
                        val qty = countsPerGift[gift.id] ?: 0
                        val lit = qty > 0
                        val imgUrl = gift.animationUrl?.takeIf {
                            it.startsWith("http", ignoreCase = true) || it.startsWith("data:image", ignoreCase = true)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (lit) Color(0xFF2B1B4E) else Color(0xFF201834),
                            border = BorderStroke(
                                1.dp,
                                if (lit) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.10f)
                            ),
                            modifier = Modifier.testTag("gift_wall_item_${gift.id}")
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                                if (lit) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFF59E0B),
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Text(
                                            text = "x$qty",
                                            color = Color(0xFF1A1002),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (!imgUrl.isNullOrBlank()) {
                                        LalaAsyncImage(
                                            model = imgUrl,
                                            contentDescription = gift.name,
                                            contentScale = ContentScale.Fit,
                                            allowRetryOnError = false,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    } else {
                                        Text(
                                            text = gift.emoji.ifBlank { "🎁" },
                                            fontSize = 26.sp,
                                            color = if (lit) Color.White else Color.White.copy(alpha = 0.45f)
                                        )
                                    }
                                    Text(
                                        text = gift.name,
                                        color = if (lit) Color.White else Color.White.copy(alpha = 0.6f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "🪙 ${gift.effectiveCoinCost()}",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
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
private fun ProfileRankPill(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Viewers-ONLY Sheet (Screenshot 4 — explicitly NO "Contribution" and NO "Fan Contribution Rank" tabs!).
 * Shows exact real-time viewer count starting at 0, and lets anyone tap a viewer to inspect their Profile Card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveViewersOnlySheet(
    room: LiveRoom,
    seats: List<LiveRoomSeat>,
    activeViewers: List<LiveRoomViewer> = emptyList(),
    messages: List<LiveRoomMessage>,
    knownProfiles: List<PublicProfile>,
    onSelectViewer: (PublicProfile) -> Unit,
    onInviteFriends: () -> Unit,
    onDismiss: () -> Unit
) {
    val seatByUid = remember(seats) {
        seats.mapNotNull { s -> s.occupantUid?.takeIf { it.isNotBlank() }?.let { it to s.seatNumber } }.toMap()
    }
    val realViewers = remember(room, seats, activeViewers, messages, knownProfiles) {
        val byUid = linkedMapOf<String, PublicProfile>()
        // 1. Authoritative real-time active viewers currently inside the room
        activeViewers.filter { it.userId.isNotBlank() && it.userId != room.hostUid }.forEach { av ->
            val known = knownProfiles.firstOrNull { it.userId == av.userId }
            byUid[av.userId] = known?.copy(online = true) ?: PublicProfile(
                userId = av.userId,
                displayName = av.displayName.ifBlank { "Viewer" },
                lalaId = av.lalaId,
                avatarUri = av.avatarUri,
                countryName = av.countryName,
                userLevel = av.userLevel.coerceAtLeast(1),
                wealthLevel = av.userLevel.coerceAtLeast(1),
                vipTier = av.vipTier,
                online = true
            )
        }
        // 2. Seated stage guests (always active)
        seats.filter { !it.occupantUid.isNullOrBlank() && it.occupantUid != room.hostUid }.forEach { seat ->
            val uid = seat.occupantUid!!
            if (!byUid.containsKey(uid)) {
                val known = knownProfiles.firstOrNull { it.userId == uid }
                byUid[uid] = known?.copy(online = true) ?: PublicProfile(
                    userId = uid,
                    displayName = seat.occupantName ?: "Viewer",
                    avatarUri = seat.avatarUri,
                    userLevel = seat.occupantLevel,
                    wealthLevel = seat.occupantLevel,
                    vipTier = seat.occupantVipTier,
                    online = true
                )
            }
        }
        // 3. Fallback only if activeViewers subcollection is empty while viewerCount > 0 (legacy clients)
        if (byUid.isEmpty() && room.viewerCount > 0) {
            messages.filter { it.type != "system" && it.senderUid.isNotBlank() && it.senderUid != room.hostUid }
                .takeLast(room.viewerCount.coerceAtMost(20))
                .forEach { msg ->
                    if (!byUid.containsKey(msg.senderUid)) {
                        val known = knownProfiles.firstOrNull { it.userId == msg.senderUid }
                        byUid[msg.senderUid] = known ?: PublicProfile(
                            userId = msg.senderUid,
                            displayName = msg.senderName,
                            avatarUri = msg.senderAvatarUri,
                            userLevel = msg.senderLevel ?: 1,
                            wealthLevel = msg.senderLevel ?: 1,
                            vipTier = msg.senderVipTier,
                            online = true
                        )
                    }
                }
        }
        byUid.values.sortedWith(
            compareByDescending<PublicProfile> { seatByUid.containsKey(it.userId) }
                .thenByDescending { it.vipTier }
                .thenByDescending { it.wealthLevel }
                .thenByDescending { it.charmLevel }
        )
    }
    // Exact real-time count: host is NOT counted; reflects actual joined active viewers
    val displayCount = maxOf(activeViewers.size, realViewers.size, room.viewerCount.coerceAtLeast(0))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFE2E5EC)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 500.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ONLY "Viewers (N)" header — no Contribution / Fan Rank tabs
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Text(
                    text = "Active Viewers ($displayCount)",
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CardInkPrimary,
                    modifier = Modifier.testTag("live_viewers_only_header")
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(PkPurpleStart, PkPinkAccent)))
                )
            }
            HorizontalDivider(color = Color(0xFFF3F4F6))

            if (displayCount == 0 && realViewers.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF5F3FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFFC084FC), modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No viewers have joined yet",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CardInkPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Invite friends so they can join and interact live!",
                        fontSize = 12.5.sp,
                        color = CardInkMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.horizontalGradient(listOf(PkPurpleStart, PkPinkAccent)))
                            .clickable {
                                onDismiss()
                                onInviteFriends()
                            }
                            .padding(horizontal = 28.dp, vertical = 10.dp)
                            .testTag("live_viewers_invite_btn")
                    ) {
                        Text("Invite Friends", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(realViewers, key = { it.userId }) { viewer ->
                        val seatNum = seatByUid[viewer.userId]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectViewer(viewer)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                FramedUserAvatar(
                                    avatarUri = viewer.avatarUri,
                                    displayName = viewer.displayName,
                                    frameId = viewer.equippedFrameId,
                                    size = 44.dp,
                                    userLevel = viewer.wealthLevel,
                                    vipTier = viewer.vipTier
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF10B981))
                                        .border(1.5.dp, Color.White, CircleShape)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(
                                        text = viewer.displayName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CardInkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(CountryCatalog.flagFor(viewer.countryCode.ifBlank { viewer.countryName }), fontSize = 13.sp)
                                    if (seatNum != null) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0xFFF3E8FF)
                                        ) {
                                            Text(
                                                text = "Seat #$seatNum",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF7C3AED),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CompactLevelBadge(level = viewer.wealthLevel.coerceAtLeast(1))
                                    CompactCharmLevelBadge(level = viewer.charmLevel.coerceAtLeast(1))
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "View profile",
                                tint = Color(0xFFC4C9D4),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reference-matched PK Bottom Sheet (Screenshots 5, 7, 8, 10):
 * - Top header: PK ? + History + Settings (3/4/5 min duration)
 * - 3 visual mode cards: Random PK (1v1) | Friends PK (1v1) | Team PK (Team)
 * - Real-time Random PK orbital matchmaker with Searching & Cancel states
 * - Real-time Friends PK search by ID + live friends list + PK invite button
 * - Real-time Team PK with Friends / Popular / Followers / Recently sub-tabs
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivePkMatchSheet(
    currentRoom: LiveRoom,
    otherLiveRooms: List<LiveRoom>,
    friendsProfiles: List<PublicProfile>,
    pkInvitations: List<PkInvitation>,
    activeRandomSearchId: String?,
    onInitiateRandomPk: (durationSeconds: Int) -> Unit,
    onCancelRandomPk: () -> Unit,
    onSendPkInvite: (targetRoom: LiveRoom, mode: String, durationSeconds: Int) -> Unit,
    onEndPk: () -> Unit,
    onInspectHost: (LiveRoom) -> Unit,
    onDismiss: () -> Unit,
    defaultDurationSeconds: Int = 300,
    pkBattleHistory: List<PkBattleDoc> = emptyList(),
    onSendPkInviteById: (targetIdQuery: String, mode: String, durationSeconds: Int) -> Unit = { _, _, _ -> },
    onCancelPkInvite: (invitationId: String) -> Unit = {}
) {
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Random PK, 1 = Friends PK, 2 = Team PK
    var teamSubTab by remember { mutableIntStateOf(0) } // 0 = Friends, 1 = Popular, 2 = Followers, 3 = Recently
    var searchIdQuery by remember { mutableStateOf("") }
    var durationSeconds by remember(defaultDurationSeconds) {
        mutableIntStateOf(defaultDurationSeconds.coerceIn(60, 1800))
    }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    val isSearchingRandom = !activeRandomSearchId.isNullOrBlank()
    val pendingInviteByTargetUid = remember(pkInvitations, currentRoom.hostUid) {
        val nowMs = System.currentTimeMillis()
        pkInvitations
            .filter {
                it.fromUid == currentRoom.hostUid &&
                    it.status == "pending" &&
                    (it.expiresAtMillis == 0L || it.expiresAtMillis > nowMs)
            }
            .associate { it.targetUid to it.id }
    }
    val pendingTargetUids = remember(pendingInviteByTargetUid) { pendingInviteByTargetUid.keys }
    val currentIsVideo = remember(currentRoom.roomType, currentRoom.liveType, currentRoom.videoParty) {
        com.example.data.live.LiveRoomLifecycleEngine.isVideoRoom(currentRoom)
    }
    val liveCandidates = remember(otherLiveRooms, currentRoom.id, currentRoom.hostUid, currentIsVideo) {
        otherLiveRooms
            .filter {
                it.id != currentRoom.id &&
                    it.hostUid != currentRoom.hostUid &&
                    com.example.data.live.LiveRoomLifecycleEngine.isVideoRoom(it) == currentIsVideo &&
                    com.example.data.live.LiveRoomLifecycleEngine.isRoomActiveAndFresh(it)
            }
            .distinctBy { it.hostUid }
    }
    val friendUids = remember(friendsProfiles) { friendsProfiles.map { it.userId }.toSet() }

    val filteredFriendsRooms = remember(liveCandidates, searchIdQuery) {
        val q = searchIdQuery.trim().lowercase()
        val numQ = q.replace(Regex("[^0-9]"), "")
        if (q.isEmpty()) liveCandidates
        else liveCandidates.filter {
            it.hostName.lowercase().contains(q) ||
                it.hostLalaId.lowercase().contains(q) ||
                (numQ.isNotEmpty() && it.hostLalaId.replace(Regex("[^0-9]"), "").contains(numQ))
        }
    }

    val teamFilteredRooms = remember(liveCandidates, teamSubTab, friendUids) {
        when (teamSubTab) {
            0 -> liveCandidates.filter { it.hostUid in friendUids }.ifEmpty { liveCandidates }
            1 -> liveCandidates.sortedByDescending { it.popularityScore + it.viewerCount * 10 }
            2 -> liveCandidates.sortedByDescending { it.newFollowers }
            else -> liveCandidates.sortedByDescending { it.lastHeartbeatMillis }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFE2E5EC)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 580.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding()
        ) {
            // Top bar: PK ?  ----- History  Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable { showRulesDialog = true }
                ) {
                    Text(
                        text = "PK",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = CardInkPrimary
                    )
                    Icon(
                        Icons.Outlined.HelpOutline,
                        contentDescription = "PK rules",
                        tint = CardInkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (currentRoom.pkActive) {
                    TextButton(onClick = { onEndPk(); onDismiss() }) {
                        Text("End PK", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                IconButton(onClick = { showHistoryDialog = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.History, contentDescription = "PK History", tint = CardInkPrimary, modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = { showSettingsDialog = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Settings, contentDescription = "PK Settings", tint = CardInkPrimary, modifier = Modifier.size(21.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            // 3 Mode Cards: Random PK (1v1) | Friends PK (1v1) | Team PK (Team)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PkModeCard(
                    title = "Random PK",
                    tag = "1v1",
                    emoji = "⚡",
                    gradient = listOf(Color(0xFFFFF1E6), Color(0xFFFFD8C2)),
                    tagColor = Color(0xFFF97316),
                    selected = selectedMode == 0,
                    onClick = { selectedMode = 0 },
                    modifier = Modifier.weight(1f).testTag("pk_mode_random")
                )
                PkModeCard(
                    title = "Friends PK",
                    tag = "1v1",
                    emoji = "⚔️",
                    gradient = listOf(Color(0xFFE6FFF9), Color(0xFFC2F5EA)),
                    tagColor = Color(0xFF0D9488),
                    selected = selectedMode == 1,
                    onClick = { selectedMode = 1 },
                    modifier = Modifier.weight(1f).testTag("pk_mode_friends")
                )
                PkModeCard(
                    title = "Team PK",
                    tag = "Team",
                    emoji = "🏆",
                    gradient = listOf(Color(0xFFF3E8FF), Color(0xFFE4CCFF)),
                    tagColor = Color(0xFF7C3AED),
                    selected = selectedMode == 2,
                    onClick = { selectedMode = 2 },
                    modifier = Modifier.weight(1f).testTag("pk_mode_team")
                )
            }

            Spacer(Modifier.height(14.dp))

            when (selectedMode) {
                0 -> {
                    // RANDOM PK MATCHING VIEW (Screenshots 5 & 7)
                    val infinite = rememberInfiniteTransition(label = "pk_orbit")
                    val angle by infinite.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(if (isSearchingRandom) 1800 else 5500, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "orbit_angle"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Box(
                            modifier = Modifier.size(164.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension * 0.42f
                                rotate(angle) {
                                    drawCircle(
                                        color = Color(0xFFEC4899).copy(alpha = 0.28f),
                                        radius = r,
                                        style = Stroke(width = 3.dp.toPx())
                                    )
                                    drawCircle(
                                        color = Color(0xFFEC4899),
                                        radius = 6.dp.toPx(),
                                        center = Offset(center.x + r, center.y)
                                    )
                                }
                                rotate(-angle * 0.8f) {
                                    drawCircle(
                                        color = Color(0xFF38BDF8).copy(alpha = 0.28f),
                                        radius = r * 0.78f,
                                        style = Stroke(width = 2.5.dp.toPx())
                                    )
                                    drawCircle(
                                        color = Color(0xFF38BDF8),
                                        radius = 5.5.dp.toPx(),
                                        center = Offset(center.x - r * 0.78f, center.y)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFFE0C3FC), Color(0xFF8EC5FC))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🌐", fontSize = 38.sp)
                            }
                        }

                        Text(
                            text = if (isSearchingRandom) {
                                "Looking for opponents with similar level to you..."
                            } else {
                                "Match globally with a live host (${durationSeconds / 60} min battle)"
                            },
                            fontSize = 13.sp,
                            color = if (isSearchingRandom) PkPurpleEnd else CardInkMuted,
                            fontWeight = if (isSearchingRandom) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )

                        if (isSearchingRandom) {
                            OutlinedButton(
                                onClick = onCancelRandomPk,
                                shape = RoundedCornerShape(26.dp),
                                border = BorderStroke(1.5.dp, Color(0xFFD8B4FE)),
                                modifier = Modifier
                                    .fillMaxWidth(0.78f)
                                    .height(48.dp)
                                    .testTag("cancel_random_pk_btn")
                            ) {
                                Text(
                                    "Cancel PK match",
                                    color = PkPurpleEnd,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.82f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFFC054FF), PkPurpleEnd)))
                                    .clickable { onInitiateRandomPk(durationSeconds) }
                                    .testTag("initiate_random_pk_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Initiate PK match",
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                1 -> {
                    // FRIENDS PK (Screenshot 8): Search by ID + Friends who are in livestreaming
                    Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFF3F4F7),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = CardInkMuted, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchIdQuery.isEmpty()) {
                                        Text("Enter the user ID you want to PK", fontSize = 13.sp, color = Color(0xFFACB0BD))
                                    }
                                    BasicTextField(
                                        value = searchIdQuery,
                                        onValueChange = { searchIdQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = CardInkPrimary, fontSize = 13.5.sp),
                                        cursorBrush = SolidColor(PkPurpleEnd),
                                        modifier = Modifier.fillMaxWidth().testTag("pk_friends_search_input")
                                    )
                                }
                                if (searchIdQuery.trim().length >= 4) {
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Brush.horizontalGradient(listOf(PkPurpleStart, PkPurpleEnd)))
                                            .clickable {
                                                onSendPkInviteById(searchIdQuery.trim(), "friends", durationSeconds)
                                                searchIdQuery = ""
                                            }
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                            .testTag("pk_invite_by_id_btn")
                                    ) {
                                        Text("Invite", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Friends who are in livestreaming",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CardInkPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        PkLiveHostList(
                            rooms = filteredFriendsRooms,
                            pendingTargetUids = pendingTargetUids,
                            pendingInviteByTargetUid = pendingInviteByTargetUid,
                            emptyText = "No friends are currently live. Enter a Host ID above or tap PK when a friend goes live!",
                            onInvite = { target -> onSendPkInvite(target, "friends", durationSeconds) },
                            onCancelInvite = onCancelPkInvite,
                            onInspectHost = onInspectHost,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                else -> {
                    // TEAM PK (Screenshot 10): Friends | Popular | Followers | Recently
                    Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("Friends", "Popular", "Followers", "Recently").forEachIndexed { idx, label ->
                                val active = teamSubTab == idx
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable { teamSubTab = idx }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = if (active) 14.5.sp else 13.5.sp,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (active) CardInkPrimary else CardInkMuted
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(if (active) 20.dp else 0.dp)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(PkPurpleStart)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        PkLiveHostList(
                            rooms = teamFilteredRooms,
                            pendingTargetUids = pendingTargetUids,
                            pendingInviteByTargetUid = pendingInviteByTargetUid,
                            emptyText = "No live hosts available for Team PK right now.",
                            onInvite = { target -> onSendPkInvite(target, "team", durationSeconds) },
                            onCancelInvite = onCancelPkInvite,
                            onInspectHost = onInspectHost,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showRulesDialog) {
        AlertDialog(
            onDismissRequest = { showRulesDialog = false },
            title = { Text("PK Battle Rules", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "• Random PK (1v1): Automatically pairs two live hosts seeking a battle.\n" +
                        "• Friends PK (1v1): Send a direct PK invite to any live host; battle starts when they accept.\n" +
                        "• Team PK: Challenge multiple live hosts in team rankings.\n" +
                        "• Gifts sent by viewers add real-time PK score points. Higher score at timer end wins!",
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = { TextButton(onClick = { showRulesDialog = false }) { Text("Got it") } }
        )
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("PK Battle Duration", fontWeight = FontWeight.Bold) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(180 to "3 Min", 240 to "4 Min", 300 to "5 Min").forEach { (secs, label) ->
                        FilterChip(
                            selected = durationSeconds == secs,
                            onClick = { durationSeconds = secs },
                            label = { Text(label) }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSettingsDialog = false }) { Text("Save") } }
        )
    }

    if (showHistoryDialog) {
        val recentInvites = pkInvitations.filter { it.fromUid == currentRoom.hostUid || it.targetUid == currentRoom.hostUid }.take(10)
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Recent PK Matches", fontWeight = FontWeight.Bold) },
            text = {
                if (pkBattleHistory.isEmpty() && recentInvites.isEmpty()) {
                    Text("No recent PK history yet.", fontSize = 13.sp, color = CardInkMuted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pkBattleHistory.take(8).forEach { battle ->
                            val myScore = battle.scoreForHost(currentRoom.hostUid)
                            val oppScore = battle.opponentScoreForHost(currentRoom.hostUid)
                            val oppName = battle.opponentNameForHost(currentRoom.hostUid).ifBlank { "Opponent" }
                            val resultTag = when {
                                battle.winnerId.equals("draw", ignoreCase = true) -> "DRAW"
                                battle.winnerId == currentRoom.hostUid -> "WIN"
                                else -> "LOSS"
                            }
                            Text(
                                text = "• [$resultTag] vs $oppName ($myScore - $oppScore)",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when (resultTag) {
                                    "WIN" -> Color(0xFF16A34A)
                                    "DRAW" -> Color(0xFFD97706)
                                    else -> CardInkPrimary
                                }
                            )
                        }
                        if (pkBattleHistory.isEmpty()) {
                            recentInvites.forEach { item ->
                                val opp = if (item.fromUid == currentRoom.hostUid) item.targetName.ifBlank { "Searching..." } else item.fromName
                                Text(
                                    text = "• ${item.mode.uppercase()} vs $opp (${item.status})",
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun PkModeCard(
    title: String,
    tag: String,
    emoji: String,
    gradient: List<Color>,
    tagColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(gradient))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) PkPurpleStart else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = tagColor,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Text(
                text = tag,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(emoji, fontSize = 18.sp)
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CardInkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PkLiveHostList(
    rooms: List<LiveRoom>,
    pendingTargetUids: Set<String>,
    pendingInviteByTargetUid: Map<String, String> = emptyMap(),
    emptyText: String,
    onInvite: (LiveRoom) -> Unit,
    onCancelInvite: (String) -> Unit = {},
    onInspectHost: (LiveRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    if (rooms.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyText,
                fontSize = 12.5.sp,
                color = CardInkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(rooms, key = { it.id }) { target ->
                val isBusy = target.pkActive
                val isInvited = target.hostUid in pendingTargetUids
                val pendingInviteId = pendingInviteByTargetUid[target.hostUid]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onInspectHost(target) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileThumbCircle(target.coverUri, target.hostName, 44.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = target.hostName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = CardInkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(CountryCatalog.flagFor(target.hostCountry), fontSize = 12.sp)
                        }
                        Text(
                            text = "ID: ${target.hostLalaId.ifBlank { target.hostUid.take(7) }} • ${target.viewerCount.coerceAtLeast(0)} viewers",
                            fontSize = 11.5.sp,
                            color = CardInkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    when {
                        isBusy -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFF3F4F6)
                            ) {
                                Text(
                                    text = "Busy",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CardInkMuted,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                                )
                            }
                        }
                        isInvited -> {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFEDE9FE),
                                modifier = Modifier.clickable(enabled = !pendingInviteId.isNullOrBlank()) {
                                    pendingInviteId?.let(onCancelInvite)
                                }
                            ) {
                                Text(
                                    text = "Cancel",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PkPurpleEnd,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Brush.horizontalGradient(listOf(PkPurpleStart, PkPurpleEnd)))
                                    .clickable { onInvite(target) }
                                    .padding(horizontal = 18.dp, vertical = 7.dp)
                            ) {
                                Text("PK", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Incoming Real-Time PK Challenge Banner/Popup for Live Hosts (Accept / Decline).
 */
@Composable
fun IncomingPkInviteBanner(
    invite: PkInvitation,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    var secondsLeft by remember(invite.id, invite.expiresAtMillis) {
        mutableIntStateOf(
            if (invite.expiresAtMillis > 0L) {
                ((invite.expiresAtMillis - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
            } else 30
        )
    }
    LaunchedEffect(invite.id, invite.expiresAtMillis) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft = if (invite.expiresAtMillis > 0L) {
                ((invite.expiresAtMillis - System.currentTimeMillis()).coerceAtLeast(0L) / 1000L).toInt()
            } else {
                (secondsLeft - 1).coerceAtLeast(0)
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF519102E),
        border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(PkPinkAccent, PkPurpleStart))),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("incoming_pk_invite_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ProfileThumbCircle(invite.fromAvatar, invite.fromName, 44.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "⚡ ${invite.mode.replaceFirstChar { it.uppercase() }} PK Challenge • ${secondsLeft}s",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFDE68A)
                )
                val senderTag = invite.fromLalaId.takeIf { it.isNotBlank() }?.let { " (ID: $it)" }.orEmpty()
                Text(
                    text = "${invite.fromName}$senderTag invited you to PK (${invite.durationSeconds / 60} min)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onDecline,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.testTag("decline_pk_invite_btn")
            ) {
                Text("Reject", color = Color(0xFFFB7185), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(PkPinkAccent, PkPurpleStart)))
                    .clickable(onClick = onAccept)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("accept_pk_invite_btn")
            ) {
                Text("Accept", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Reference-matched Guest Call Sheet (`Apply (N)` | `Invite` with `Viewer` | `Recent` | `Friends` pills — Screenshot 6).
 * Works for BOTH Video Live and Party Live: viewers apply to join the live call; host accepts or rejects!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveGuestCallSheet(
    room: LiveRoom,
    isHost: Boolean,
    viewerProfiles: List<PublicProfile>,
    allFriendsProfiles: List<PublicProfile>,
    onApproveRequest: (String) -> Unit,
    onRejectRequest: (String) -> Unit,
    onRequestCall: () -> Unit,
    onInviteToCall: (PublicProfile) -> Unit,
    onSelectUserProfile: (PublicProfile) -> Unit,
    onUpdateMicSettings: (approvalRequired: Boolean, scope: String) -> Unit,
    onDismiss: () -> Unit,
    currentUid: String = "",
    seats: List<LiveRoomSeat> = emptyList()
) {
    var topTab by remember { mutableIntStateOf(0) } // 0 = Apply (N), 1 = Invite
    var inviteFilter by remember { mutableIntStateOf(0) } // 0 = Viewer, 1 = Recent, 2 = Friends
    var showSettings by remember { mutableStateOf(false) }

    val isVideoCallRoom = com.example.data.live.VideoCallSeatPolicy.isVideoCallRoom(room)
    val totalVideoParticipants = com.example.data.live.VideoCallSeatPolicy.totalParticipantCount(room, seats)
    val isVideoCallFull = isVideoCallRoom &&
        !com.example.data.live.VideoCallSeatPolicy.canAdmitGuest(room, seats, currentUid)
    val isAlreadySeated = currentUid.isNotBlank() && seats.any { it.occupantUid == currentUid }
    val hasPendingSelfRequest = currentUid.isNotBlank() &&
        room.micRequests.any { it.substringBefore(":") == currentUid }

    val inviteCandidates = remember(inviteFilter, viewerProfiles, allFriendsProfiles) {
        when (inviteFilter) {
            0 -> viewerProfiles
            1 -> (viewerProfiles + allFriendsProfiles).distinctBy { it.userId }.take(15)
            else -> allFriendsProfiles
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFE2E5EC)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 360.dp, max = 540.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding()
        ) {
            // Header Tabs: Apply (N) | Invite  + 4-person capacity pill + Settings gear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Apply (${room.micRequests.size})", "Invite").forEachIndexed { idx, label ->
                        val active = topTab == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { topTab = idx }
                                .padding(vertical = 4.dp)
                                .testTag("guest_call_tab_$idx")
                        ) {
                            Text(
                                text = label,
                                fontSize = if (active) 16.sp else 15.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (active) CardInkPrimary else CardInkMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (active) 24.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(PkPurpleStart)
                            )
                        }
                    }
                }
                if (isVideoCallRoom) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isVideoCallFull) Color(0xFFFEE2E2) else Color(0xFFEDE9FE),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(
                            text = "$totalVideoParticipants/${com.example.data.live.VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS} in Call",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isVideoCallFull) Color(0xFFDC2626) else PkPurpleStart,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                if (isHost) {
                    IconButton(onClick = { showSettings = !showSettings }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Call settings", tint = CardInkPrimary, modifier = Modifier.size(21.dp))
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFF3F4F6))

            if (showSettings && isHost) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Require host approval for call", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CardInkPrimary)
                        Switch(
                            checked = room.micApprovalRequired,
                            onCheckedChange = { onUpdateMicSettings(it, room.micRequestScope) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = room.micRequestScope == "all",
                            onClick = { onUpdateMicSettings(room.micApprovalRequired, "all") },
                            label = { Text("All Viewers") }
                        )
                        FilterChip(
                            selected = room.micRequestScope == "fans",
                            onClick = { onUpdateMicSettings(room.micApprovalRequired, "fans") },
                            label = { Text("Followers Only") }
                        )
                    }
                }
            } else if (topTab == 0) {
                // Apply (N) Tab
                if (room.micRequests.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF5F3FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, tint = Color(0xFFC084FC), modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("No call applications yet", fontSize = 13.5.sp, color = CardInkMuted)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(room.micRequests) { req ->
                            val parts = req.split(":")
                            val reqUid = parts.firstOrNull().orEmpty()
                            val reqName = parts.getOrNull(1)?.ifBlank { "Viewer" } ?: req
                            val profileMatch = (viewerProfiles + allFriendsProfiles).firstOrNull { it.userId == reqUid }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF8F9FC),
                                border = BorderStroke(1.dp, Color(0xFFECEEF4))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onDismiss()
                                            onSelectUserProfile(
                                                profileMatch ?: PublicProfile(userId = reqUid, displayName = reqName)
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ProfileThumbCircle(profileMatch?.avatarUri, reqName, 40.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(reqName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CardInkPrimary)
                                        Text(
                                            if (isVideoCallRoom) "Applied to join video call" else "Applied for mic seat",
                                            fontSize = 11.5.sp,
                                            color = CardInkMuted
                                        )
                                    }
                                    if (isHost) {
                                        TextButton(
                                            onClick = { onRejectRequest(req) },
                                            modifier = Modifier.testTag("reject_call_req_$reqUid")
                                        ) {
                                            Text("Reject", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    if (isVideoCallFull) Brush.horizontalGradient(listOf(Color(0xFF9CA3AF), Color(0xFF6B7280)))
                                                    else Brush.horizontalGradient(listOf(PkPurpleStart, PkPurpleEnd))
                                                )
                                                .clickable(enabled = !isVideoCallFull) { onApproveRequest(req) }
                                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                                .testTag("accept_call_req_$reqUid")
                                        ) {
                                            Text(
                                                text = if (isVideoCallFull) "Full" else "Accept",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!isHost) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val ctaEnabled = !isAlreadySeated && !hasPendingSelfRequest && !isVideoCallFull
                        val ctaLabel = when {
                            isAlreadySeated -> "You Are Live on This Call"
                            hasPendingSelfRequest -> "Request Sent • Waiting for Host"
                            isVideoCallFull -> "Video Call Full (4/4 Participants)"
                            isVideoCallRoom -> "Apply to Join Video Call"
                            else -> "Apply for Mic Seat"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    if (ctaEnabled) Brush.horizontalGradient(listOf(PkPurpleStart, PkPurpleEnd))
                                    else Brush.horizontalGradient(listOf(Color(0xFF9CA3AF), Color(0xFF6B7280)))
                                )
                                .clickable(enabled = ctaEnabled) {
                                    onRequestCall()
                                    onDismiss()
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .testTag("apply_live_call_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(ctaLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                // Invite Tab: Viewer | Recent | Friends pills (matching Screenshot 6)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Viewer", "Recent", "Friends").forEachIndexed { idx, label ->
                        val active = inviteFilter == idx
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) Color(0xFFEDE9FE) else Color(0xFFF3F4F6),
                            modifier = Modifier.clickable { inviteFilter = idx }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) PkPurpleEnd else Color(0xFF4B5563),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (inviteCandidates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No users available in this list yet", fontSize = 13.sp, color = CardInkMuted)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(inviteCandidates, key = { "inv_${it.userId}" }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onSelectUserProfile(user)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProfileThumbCircle(user.avatarUri, user.displayName, 42.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${user.displayName} ${CountryCatalog.flagFor(user.countryCode.ifBlank { user.countryName })}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CardInkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    CompactLevelBadge(level = user.wealthLevel.coerceAtLeast(1))
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Brush.horizontalGradient(listOf(PkPurpleStart, PkPurpleEnd)))
                                        .clickable { onInviteToCall(user) }
                                        .padding(horizontal = 16.dp, vertical = 7.dp)
                                        .testTag("invite_call_user_${user.userId}")
                                ) {
                                    Text("Invite", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

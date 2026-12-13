package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.resolveLalaImageModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PartyActionGradient = listOf(Color(0xFFEC72F8), Color(0xFFA87BFF))

// --- 1. SMOOTH GIFT CENTER SHEET (HOT | LUCKY | KINGS | LEVEL — NO PROMO/GEM BANNERS) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyGiftCenterSheet(
    room: LiveRoom,
    seats: List<LiveRoomSeat>,
    effectiveCoins: Long,
    giftCatalog: List<GiftCenterItem>,
    currentUid: String = "",
    isSendingGift: Boolean = false,
    giftStatusBanner: String? = null,
    onSendGift: (gift: GiftCenterItem, quantity: Int, targetUid: String, targetName: String) -> Unit,
    onOpenRecharge: () -> Unit,
    onDismiss: () -> Unit
) {
    val enabledGifts = remember(giftCatalog) {
        giftCatalog.filter { it.enabled }.ifEmpty { SocialEconomyCatalogs.defaultGiftCatalog }
    }
    val partyTabs = listOf("Hot", "Lucky", "Kings", "Level")
    var selectedTab by remember { mutableStateOf("Hot") }
    var selectedQty by remember { mutableIntStateOf(1) }

    // Seated recipients (Host + occupied seats)
    val seatedTargets = remember(seats, room) {
        val list = mutableListOf<Triple<String, String, String?>>()
        list.add(Triple(room.hostUid, room.hostName, room.coverUri))
        seats.filter { !it.occupantUid.isNullOrBlank() && it.occupantUid != room.hostUid }.forEach { seat ->
            list.add(Triple(seat.occupantUid!!, seat.occupantName ?: "Guest", seat.avatarUri))
        }
        list
    }
    val defaultTargetUid = remember(room.id, seatedTargets, currentUid) {
        seatedTargets.firstOrNull { it.first != currentUid }?.first ?: room.hostUid
    }
    var selectedTargetUid by remember(room.id, defaultTargetUid) { mutableStateOf(defaultTargetUid) }
    val selectedTargetName = seatedTargets.firstOrNull { it.first == selectedTargetUid }?.second ?: room.hostName
    var localWarning by remember { mutableStateOf<String?>(null) }

    val tabGifts = remember(enabledGifts, selectedTab) {
        val filtered = enabledGifts.filter { g ->
            when (selectedTab) {
                "Hot" -> g.category.equals("Hot", true) || g.category in listOf("Normal", "Premium", "Animated")
                "Lucky" -> g.category.equals("Lucky", true) || g.category in listOf("Festival", "Special Event")
                "Kings" -> g.category.equals("Kings", true) || g.category in listOf("Luxury", "VIP", "Royal", "Vehicle")
                "Level" -> g.category.equals("Level", true) || g.category in listOf("Exclusive", "Entry Effects", "Profile Decorations")
                else -> true
            }
        }
        filtered.ifEmpty { enabledGifts }
    }
    var pickedGift by remember(selectedTab, tabGifts) { mutableStateOf(tabGifts.firstOrNull() ?: enabledGifts.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1026),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Recipient Bar (All + Seated users)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "send_to_label") {
                    Text("Send to", fontSize = 11.5.sp, color = Color(0xFFA799BF), fontWeight = FontWeight.Medium)
                }
                items(seatedTargets, key = { it.first }) { (uid, name, avatar) ->
                    val active = selectedTargetUid == uid
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) Color(0x44EC72F8) else Color(0x22FFFFFF))
                            .border(1.dp, if (active) Color(0xFFEC72F8) else Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                            .clickable { selectedTargetUid = uid }
                            .padding(start = 3.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ProfileThumbCircle(avatar, name, 22.dp)
                        Text(
                            text = if (uid == room.hostUid) "Host" else name.take(10),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            // 4 Clean Tabs: Hot | Lucky | Kings | Level
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                partyTabs.forEach { tab ->
                    val active = selectedTab == tab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { selectedTab = tab }
                            .testTag("party_gift_tab_${tab.lowercase()}")
                    ) {
                        Text(
                            text = tab,
                            fontSize = 14.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else Color(0xFF9E8FB8)
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(if (active) Color(0xFFEC72F8) else Color.Transparent)
                        )
                    }
                }
            }

            // Clean 4-Column HD Gift Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(216.dp)
            ) {
                items(tabGifts, key = { it.id }) { gift ->
                    val selected = pickedGift.id == gift.id
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Color(0x38C084FC) else Color(0x16FFFFFF))
                            .border(
                                width = if (selected) 1.4.dp else 0.6.dp,
                                color = if (selected) Color(0xFFEC72F8) else Color(0x1FFFFFFF),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { pickedGift = gift }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("party_gift_item_${gift.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val animImg = remember(gift.animationUrl) { resolveLalaImageModel(gift.animationUrl) }
                        if (animImg != null) {
                            AsyncImage(
                                model = animImg,
                                contentDescription = gift.name,
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x22FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(gift.emoji, fontSize = 22.sp)
                            }
                        }
                        Text(
                            text = gift.name,
                            fontSize = 10.5.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "🪙 ${gift.coinCost}",
                            fontSize = 10.sp,
                            color = Color(0xFFFCD34D),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val bannerMessage = localWarning ?: giftStatusBanner
            if (!bannerMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (localWarning != null || bannerMessage.contains("insufficient", true) || bannerMessage.contains("fail", true) || bannerMessage.contains("cannot", true)) {
                        Color(0x55EF4444)
                    } else {
                        Color(0x4410B981)
                    },
                    border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth().testTag("party_gift_status_banner")
                ) {
                    Text(
                        text = bannerMessage,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Bottom Balance + Combo Pills (1, 10, 50, 200, 500) + Send CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x22FFFFFF))
                        .clickable {
                            onDismiss()
                            onOpenRecharge()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("party_gift_coin_balance"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("🪙 $effectiveCoins", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFCD34D))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Recharge", tint = Color(0xFFD8B4FE), modifier = Modifier.size(16.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1, 10, 50, 200, 500).forEach { q ->
                        val active = selectedQty == q
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Color(0x44EC72F8) else Color(0x1CFFFFFF))
                                .border(0.8.dp, if (active) Color(0xFFEC72F8) else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable { selectedQty = q }
                                .padding(horizontal = 7.dp, vertical = 5.dp)
                                .testTag("party_gift_qty_$q")
                        ) {
                            Text(
                                text = "$q",
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else Color(0xFFC4B5FD)
                            )
                        }
                    }

                    Spacer(Modifier.width(2.dp))

                    val requiredCoins = pickedGift.coinCost.toLong() * selectedQty.toLong()
                    val canAfford = effectiveCoins >= requiredCoins
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (isSendingGift) Brush.horizontalGradient(listOf(Color(0xFF4C3575), Color(0xFF3B285F)))
                                else Brush.horizontalGradient(PartyActionGradient)
                            )
                            .clickable(enabled = !isSendingGift) {
                                if (!canAfford) {
                                    localWarning = "Not enough coins (need $requiredCoins 🪙). Tap balance to recharge."
                                } else {
                                    localWarning = null
                                    // Stay in room & keep gift sheet open (never auto-dismiss or navigate back on gift send)
                                    onSendGift(pickedGift, selectedQty, selectedTargetUid, selectedTargetName)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("party_gift_send_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSendingGift) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text(
                                text = if (canAfford) "Send" else "Send ($requiredCoins)",
                                fontSize = 13.sp,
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

// --- 2. EMPTY SEAT ACTION SHEET (INVITE FRIENDS / LOCK / SIT HERE / CANCEL) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyEmptySeatActionSheet(
    seat: LiveRoomSeat,
    isHost: Boolean,
    micApprovalRequired: Boolean,
    onInviteFriends: () -> Unit,
    onToggleLock: () -> Unit,
    onSitHere: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            SeatSheetRow(
                label = "Invite friends",
                testTagName = "empty_seat_invite_btn",
                onClick = {
                    onDismiss()
                    onInviteFriends()
                }
            )
            HorizontalDivider(color = Color(0xFFF1F5F9))
            if (isHost) {
                SeatSheetRow(
                    label = if (seat.locked) "Unlock" else "Lock",
                    testTagName = "empty_seat_lock_btn",
                    onClick = {
                        onToggleLock()
                        onDismiss()
                    }
                )
                HorizontalDivider(color = Color(0xFFF1F5F9))
            }
            if (!seat.locked) {
                SeatSheetRow(
                    label = if (!isHost && micApprovalRequired) "Request Seat" else "Sit Here",
                    testTagName = "empty_seat_sit_btn",
                    onClick = {
                        onSitHere()
                        onDismiss()
                    }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Color(0xFFF3F4F6))
            )
            SeatSheetRow(
                label = "Cancel",
                color = Color(0xFF6B7280),
                testTagName = "empty_seat_cancel_btn",
                onClick = onDismiss
            )
        }
    }
}

@Composable
private fun SeatSheetRow(
    label: String,
    color: Color = Color(0xFF1F1633),
    testTagName: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clickable(onClick = onClick)
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = color)
    }
}

// --- 3. USER PROFILE POPUP SHEET (ON OCCUPIED SEAT / AVATAR TAP) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyUserProfileSheet(
    displayName: String,
    numericId: String,
    avatarUri: String?,
    countryLabel: String,
    wealthLevel: Int,
    charmLevel: Int,
    verified: Boolean,
    isSelf: Boolean,
    isHostViewer: Boolean,
    seat: LiveRoomSeat?,
    seatSupportsVideo: Boolean,
    onToggleMic: (() -> Unit)? = null,
    onToggleCamera: (() -> Unit)? = null,
    onLeaveSeat: (() -> Unit)? = null,
    onHostMute: (() -> Unit)? = null,
    onHostOffSeat: (() -> Unit)? = null,
    onHostKick: (() -> Unit)? = null,
    onSendGift: () -> Unit,
    onOpenChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cleanId = numericId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, Brush.linearGradient(PartyActionGradient), CircleShape)
                        .padding(2.dp)
                ) {
                    ProfileThumbCircle(avatarUri, displayName, 72.dp)
                }
                if (verified) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF3B82F6))
                            .border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Verified", tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(displayName, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1F1633))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("LALA ID", cleanId))
                        Toast.makeText(context, "Copied ID: $cleanId", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("ID: $cleanId", fontSize = 12.5.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.Medium)
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy ID", tint = Color(0xFF9CA3AF), modifier = Modifier.size(13.dp))
                    Text("• $countryLabel", fontSize = 12.sp, color = Color(0xFF6B7280))
                }
            }

            // Unified Wealth & Charm Badges + Highlight Level Cards
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.example.ui.components.CompactLevelBadge(level = wealthLevel.coerceAtLeast(0))
                com.example.ui.components.CompactCharmLevelBadge(level = charmLevel.coerceAtLeast(0))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFF8DC),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Wealth level", fontSize = 11.sp, color = Color(0xFF92400E))
                            com.example.ui.components.CompactLevelBadge(level = wealthLevel.coerceAtLeast(0))
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFDF2F8),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Charm level", fontSize = 11.sp, color = Color(0xFF9D174D))
                            com.example.ui.components.CompactCharmLevelBadge(level = charmLevel.coerceAtLeast(0))
                        }
                    }
                }
            }

            // Medals & Gift Wall Compact Strips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF9FAFB),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Medals", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF374151))
                        Text("🏅 ⭐", fontSize = 13.sp)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF9FAFB),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Gift Wall", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF374151))
                        Text("🎁 ${seat?.giftTotal ?: 0}", fontSize = 12.sp, color = Color(0xFF7E22CE), fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Seat & Social Controls
            if (isSelf && seat != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onToggleMic != null) {
                        OutlinedButton(
                            onClick = { onToggleMic(); onDismiss() },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(if (seat.muted) Icons.Default.Mic else Icons.Default.MicOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (seat.muted) "Unmute" else "Mute", fontSize = 12.sp)
                        }
                    }
                    if (seatSupportsVideo && onToggleCamera != null) {
                        OutlinedButton(
                            onClick = { onToggleCamera(); onDismiss() },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(if (seat.videoEnabled) Icons.Default.VideocamOff else Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (seat.videoEnabled) "Cam Off" else "Cam On", fontSize = 12.sp)
                        }
                    }
                    if (seat.seatNumber != 1 && onLeaveSeat != null) {
                        Button(
                            onClick = { onLeaveSeat(); onDismiss() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Leave", fontSize = 12.sp)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onDismiss(); onOpenChat() },
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, Color(0xFFD8B4FE)),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text("Message", color = Color(0xFF7E22CE), fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.horizontalGradient(PartyActionGradient))
                            .clickable { onDismiss(); onSendGift() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Send Gift", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                if (isHostViewer && seat != null && seat.seatNumber != 1) {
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
}

// --- 4. VIEWERS SHEET (ONLY "Viewer (N)" TAB — NO CONTRIBUTION / NO FAKE VIEWERS!) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyViewersSheet(
    room: LiveRoom,
    seats: List<LiveRoomSeat>,
    messages: List<LiveRoomMessage>,
    knownProfiles: List<PublicProfile>,
    onSelectUser: (displayName: String, numericId: String, avatarUri: String?, uid: String) -> Unit,
    onInviteFriends: () -> Unit,
    onDismiss: () -> Unit
) {
    data class RankedViewerRow(
        val uid: String,
        val name: String,
        val lalaId: String,
        val avatarUri: String?,
        val wealthLevel: Int,
        val charmLevel: Int
    )

    // Only real non-host viewers present in seats or room join/chat messages — sorted by descending Wealth Level (Top rank privilege!)
    val realViewers = remember(room, seats, messages, knownProfiles) {
        val byUid = linkedMapOf<String, RankedViewerRow>()
        seats.filter { !it.occupantUid.isNullOrBlank() && it.occupantUid != room.hostUid }.forEach { seat ->
            val p = knownProfiles.firstOrNull { it.userId == seat.occupantUid }
            val wLv = maxOf(seat.occupantLevel, p?.userLevel ?: 0, p?.wealthLevel ?: 0)
            val cLv = p?.charmLevel ?: 0
            byUid[seat.occupantUid!!] = RankedViewerRow(
                uid = seat.occupantUid!!,
                name = seat.occupantName ?: p?.displayName ?: "Viewer",
                lalaId = p?.lalaId.orEmpty(),
                avatarUri = seat.avatarUri ?: p?.avatarUri,
                wealthLevel = wLv,
                charmLevel = cLv
            )
        }
        messages.filter { it.type != "system" && it.senderUid.isNotBlank() && it.senderUid != room.hostUid }.forEach { msg ->
            if (!byUid.containsKey(msg.senderUid)) {
                val p = knownProfiles.firstOrNull { it.userId == msg.senderUid }
                val wLv = maxOf(msg.senderLevel ?: 0, p?.userLevel ?: 0, p?.wealthLevel ?: 0)
                val cLv = p?.charmLevel ?: 0
                byUid[msg.senderUid] = RankedViewerRow(
                    uid = msg.senderUid,
                    name = msg.senderName,
                    lalaId = p?.lalaId.orEmpty(),
                    avatarUri = msg.senderAvatarUri ?: p?.avatarUri,
                    wealthLevel = wLv,
                    charmLevel = cLv
                )
            }
        }
        byUid.values.sortedWith(compareByDescending<RankedViewerRow> { it.wealthLevel }.thenByDescending { it.charmLevel })
    }
    val displayCount = maxOf(realViewers.size, (room.viewerCount - 1).coerceAtLeast(0))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Viewer ($displayCount)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F1633)
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFA855F7))
                )
            }

            if (realViewers.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF5F3FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFFC084FC), modifier = Modifier.size(34.dp))
                    }
                    Text(
                        text = "No audience has joined yet, go and invite your friends~",
                        fontSize = 13.sp,
                        color = Color(0xFF6B7280),
                        textAlign = TextAlign.Center
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.horizontalGradient(PartyActionGradient))
                            .clickable {
                                onDismiss()
                                onInviteFriends()
                            }
                            .padding(horizontal = 30.dp, vertical = 10.dp)
                            .testTag("viewers_empty_invite_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Invite", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(realViewers.indices.toList(), key = { realViewers[it].uid }) { idx ->
                        val viewer = realViewers[idx]
                        val cleanId = viewer.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }
                        val rankColor = when (idx) {
                            0 -> Color(0xFFD97706)
                            1 -> Color(0xFF64748B)
                            2 -> Color(0xFFB45309)
                            else -> Color(0xFF9CA3AF)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onSelectUser(viewer.name, cleanId, viewer.avatarUri, viewer.uid)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = rankColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.width(20.dp),
                                textAlign = TextAlign.Center
                            )
                            ProfileThumbCircle(viewer.avatarUri, viewer.name, 42.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(viewer.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F1633), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    com.example.ui.components.CompactLevelBadge(level = viewer.wealthLevel)
                                    if (viewer.charmLevel > 0) {
                                        com.example.ui.components.CompactCharmLevelBadge(level = viewer.charmLevel)
                                    }
                                    Text("ID: $cleanId", fontSize = 11.sp, color = Color(0xFF6B7280))
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF9CA3AF))
                        }
                    }
                }
            }
        }
    }
}

// --- 5. THREE-LINES MENU (≡) PARTY TOOLS SHEET ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyMoreToolsSheet(
    isHost: Boolean,
    canOpenRolesManager: Boolean = false,
    showCameraControls: Boolean = false,
    isCameraEnabled: Boolean = false,
    onToggleCamera: (() -> Unit)? = null,
    onFlipCamera: (() -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
    onOpenRolesManager: () -> Unit = {},
    onCleanChat: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenSeatMode: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenNotice: () -> Unit,
    onInviteFriends: () -> Unit,
    onOpenAudioStudio: () -> Unit,
    onShareRoom: () -> Unit,
    onDismiss: () -> Unit
) {
    data class ToolTile(val icon: ImageVector, val label: String, val tag: String, val tint: Color, val onClick: () -> Unit)
    val tools = buildList {
        if (showCameraControls && onToggleCamera != null) {
            add(ToolTile(if (isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff, if (isCameraEnabled) "Cam On" else "Cam Off", "party_tool_camera", Color(0xFFEC4899), onToggleCamera))
        }
        if (showCameraControls && onFlipCamera != null) {
            add(ToolTile(Icons.Default.Cameraswitch, "Flip Cam", "party_tool_flip_cam", Color(0xFF38BDF8), onFlipCamera))
        }
        if (onMinimize != null) {
            add(ToolTile(Icons.Default.PictureInPictureAlt, "Minimize", "party_tool_minimize", Color(0xFFFBBF24), onMinimize))
        }
        if (canOpenRolesManager || isHost) {
            add(ToolTile(Icons.Default.AdminPanelSettings, "Roles & Bans", "party_tool_roles_bans", Color(0xFFD946EF), onOpenRolesManager))
        }
        add(ToolTile(Icons.Rounded.CleaningServices, "Clean Chat", "party_tool_clean_chat", Color(0xFF38BDF8), onCleanChat))
        add(ToolTile(Icons.Rounded.LibraryMusic, "Audio Music", "party_tool_music", Color(0xFFEC4899), onOpenMusic))
        if (isHost) {
            add(ToolTile(Icons.Rounded.EventSeat, "Seat Mode", "party_tool_seat_mode", Color(0xFFA855F7), onOpenSeatMode))
            add(ToolTile(Icons.Rounded.Wallpaper, "Background", "party_tool_background", Color(0xFFF59E0B), onOpenBackground))
            add(ToolTile(Icons.Rounded.Campaign, "Room Notice", "party_tool_notice", Color(0xFF10B981), onOpenNotice))
        }
        add(ToolTile(Icons.Rounded.PersonAdd, "Invite", "party_tool_invite", Color(0xFF8B5CF6), onInviteFriends))
        add(ToolTile(Icons.Rounded.Tune, "Audio FX", "party_tool_audio_fx", Color(0xFF6366F1), onOpenAudioStudio))
        add(ToolTile(Icons.Rounded.Share, "Share", "party_tool_share", Color(0xFFF472B6), onShareRoom))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C102B),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Party Tools",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.heightIn(max = 220.dp)
            ) {
                items(tools, key = { it.tag }) { tool ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                tool.onClick()
                            }
                            .padding(vertical = 4.dp)
                            .testTag(tool.tag)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x22FFFFFF))
                                .border(0.8.dp, tool.tint.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(tool.icon, contentDescription = tool.label, tint = tool.tint, modifier = Modifier.size(22.dp))
                        }
                        Text(
                            text = tool.label,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.92f),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// --- 6. MINIMIZE / EXIT OVERLAY & CLOSE PARTY CONFIRMATION SHEET ---

@Composable
fun PartyMinimizeOrExitOverlay(
    onMinimize: () -> Unit,
    onExitClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8090412))
            .clickable(onClick = onDismiss)
            .testTag("party_exit_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .clickable(onClick = onMinimize)
                    .testTag("party_overlay_minimize_btn")
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Minimize", tint = Color(0xFF1F1633), modifier = Modifier.size(28.dp))
                }
                Text("Minimize", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .clickable(onClick = onExitClick)
                    .testTag("party_overlay_exit_btn")
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = "Exit room", tint = Color(0xFF1F1633), modifier = Modifier.size(28.dp))
                }
                Text("Exit room", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyCloseConfirmSheet(
    onCloseParty: () -> Unit,
    onContinue: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onContinue,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Are you sure you want to close the party room?",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F1633),
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCloseParty,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.2.dp, Color(0xFFC084FC)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("confirm_close_party_btn")
                ) {
                    Text("Close party", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7E22CE))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.horizontalGradient(PartyActionGradient))
                        .clickable(onClick = onContinue)
                        .testTag("confirm_continue_party_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Continue", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

// --- 7. PARTY ENDED SUMMARY SCREEN (NO "Game share" STAT!) ---

data class PartyContributionEntry(
    val uid: String,
    val name: String,
    val avatarUri: String?,
    val totalCoins: Long
)

@Composable
fun PartyEndedSummaryScreen(
    room: LiveRoom?,
    topContributors: List<PartyContributionEntry> = emptyList(),
    giftSendersCount: Int = 0,
    spokenViewersCount: Int = 0,
    onMicPeopleCount: Int = 1,
    onOpenStreamerCenter: () -> Unit,
    onDone: () -> Unit
) {
    BackHandler(onBack = onDone)
    val endMillis = (room?.endedAtMillis ?: 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
    val startMillis = (endMillis - (room?.durationSeconds ?: 0) * 1000L).coerceAtMost(endMillis)
    val dateFmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val timeRange = "${dateFmt.format(Date(startMillis))}~${timeFmt.format(Date(endMillis))}"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF28163A), Color(0xFF1A0F28), Color(0xFF11091C))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: < Back + Party ended
            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = onDone,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("party_ended_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = "Party ended",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Room Cover + Title + Host + Time Range
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val coverModel = remember(room?.coverUri) { resolveLalaImageModel(room?.coverUri) }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF341C4F))
                        .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = "Room Cover",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        ProfileThumbCircle(null, room?.hostName ?: "Host", 64.dp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = room?.title?.ifBlank { "${room.hostName}'s Party" } ?: "Party Room",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = room?.hostName ?: "Lala Host",
                        fontSize = 12.5.sp,
                        color = Color(0xFFD1C4E9)
                    )
                    Text(
                        text = timeRange,
                        fontSize = 11.5.sp,
                        color = Color(0xFF9E8FB8)
                    )
                }
            }

            // Income & 5 Stats Card (EXPLICITLY NO "Game share")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x1CFFFFFF),
                border = BorderStroke(0.8.dp, Color(0x28FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PartySummaryGemIcon(modifier = Modifier.size(34.dp))
                        Column {
                            Text(
                                text = "${room?.pointsEarned ?: 0}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "This session's income",
                                fontSize = 12.sp,
                                color = Color(0xFFC4B5FD)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0x1AFFFFFF))

                    Row(modifier = Modifier.fillMaxWidth()) {
                        PartySummaryStatCell("${room?.newFollowers ?: 0}", "New Followers", Modifier.weight(1f))
                        PartySummaryStatCell("${(room?.viewerCount ?: 1).coerceAtLeast(0)}", "Viewer", Modifier.weight(1f))
                        PartySummaryStatCell("$giftSendersCount", "Number of gift senders", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        PartySummaryStatCell("$spokenViewersCount", "Number of viewer spoken", Modifier.weight(1f))
                        PartySummaryStatCell("$onMicPeopleCount", "On microphone people", Modifier.weight(1f))
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Contribution Rank Top 3 Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x1CFFFFFF),
                border = BorderStroke(0.8.dp, Color(0x28FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Contribution Rank", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(onClick = onOpenStreamerCenter)
                        ) {
                            Text("View All", fontSize = 12.sp, color = Color(0xFFC4B5FD))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFC4B5FD), modifier = Modifier.size(16.dp))
                        }
                    }

                    val medals = listOf(
                        Triple("1", Color(0xFFFBBF24), Color(0xFF78350F)),
                        Triple("2", Color(0xFFD1D5DB), Color(0xFF374151)),
                        Triple("3", Color(0xFFF59E0B), Color(0xFF7C2D12))
                    )
                    medals.forEachIndexed { idx, (rankStr, medalBg, medalFg) ->
                        val entry = topContributors.getOrNull(idx)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(medalBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(rankStr, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = medalFg)
                            }
                            if (entry != null) {
                                ProfileThumbCircle(entry.avatarUri, entry.name, 38.dp)
                                Text(
                                    text = entry.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x26FFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = Color(0x88FFFFFF), modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    text = "No Users Available",
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF9E8FB8),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = "🪙 ${entry?.totalCoins ?: 0}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFCD34D)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartySummaryStatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 10.5.sp, lineHeight = 13.sp, color = Color(0xFFA799BF))
    }
}

@Composable
private fun PartySummaryGemIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.05f)
            lineTo(w * 0.92f, h * 0.36f)
            lineTo(w * 0.5f, h * 0.95f)
            lineTo(w * 0.08f, h * 0.36f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(listOf(Color(0xFFF472B6), Color(0xFFC026D3), Color(0xFF7E22CE)))
        )
    }
}

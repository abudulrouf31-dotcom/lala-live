package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserProfile
import com.example.data.virtualstore.UserVirtualItem
import com.example.data.virtualstore.VirtualItemType
import com.example.data.virtualstore.VirtualStoreEngine
import com.example.ui.components.FramedUserAvatar
import com.example.ui.components.FramedUserIdPill
import com.example.ui.components.VirtualAssetImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * User My Collection Screen (Module 11):
 * Displays all purchased & CEO-assigned Profile Frames, ID Frames, Live Frames,
 * Entry Animations, Badges, and Special Effects with live transparent preview,
 * remaining validity & expiry date, 1-tap Activate/Deactivate, and Purchase History.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyCollectionScreen(
    profile: UserProfile?,
    myCollection: List<UserVirtualItem>,
    busy: Boolean,
    onToggleEquip: (UserVirtualItem, Boolean) -> Unit,
    onOpenStore: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0=All, 1=Frames, 2=Entries, 3=Name & Chat, 4=Badges & VIP, 5=Room & FX, 6=History
    val nowMs = System.currentTimeMillis()
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    val filteredItems = remember(myCollection, selectedTab) {
        when (selectedTab) {
            1 -> myCollection.filter {
                it.resolvedType() in setOf(VirtualItemType.PROFILE_FRAME, VirtualItemType.ID_FRAME, VirtualItemType.LIVE_FRAME)
            }
            2 -> myCollection.filter { it.resolvedType() == VirtualItemType.ENTRY_ANIMATION }
            3 -> myCollection.filter {
                it.resolvedType() in setOf(VirtualItemType.NAME_DECORATION, VirtualItemType.CHAT_BUBBLE)
            }
            4 -> myCollection.filter {
                it.resolvedType() in setOf(VirtualItemType.BADGE, VirtualItemType.VIP_DECORATION)
            }
            5 -> myCollection.filter {
                it.resolvedType() in setOf(VirtualItemType.ROOM_DECORATION, VirtualItemType.EFFECT, VirtualItemType.GIFT, VirtualItemType.BAG)
            }
            else -> myCollection
        }
    }

    Scaffold(
        containerColor = Color(0xFF0E0B1A),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF151026),
                    titleContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("collection_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("My Collection", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) },
                actions = {
                    TextButton(onClick = onOpenStore, modifier = Modifier.testTag("collection_open_store_btn")) {
                        Icon(Icons.Rounded.Storefront, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Store", color = Color(0xFFFFD700), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Live Profile Frame + ID Frame Showcase Header
            if (profile != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF1A1332),
                    border = BorderStroke(1.dp, Color(0x55FFD700)),
                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        FramedUserAvatar(
                            avatarUri = profile.avatarUri,
                            displayName = profile.displayName.ifBlank { "Creator" },
                            frameId = profile.equippedFrameId,
                            frameAssetUrl = profile.equippedFrameUrl,
                            frameScale = profile.equippedFrameScale,
                            size = 60.dp,
                            userLevel = profile.userLevel,
                            vipTier = profile.vipTier
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(profile.displayName.ifBlank { "LALA Creator" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            FramedUserIdPill(
                                lalaId = profile.lalaId.ifBlank { "1111" },
                                idFrameId = profile.equippedIdFrameId,
                                idFrameUrl = profile.equippedIdFrameUrl
                            )
                            val activeSlots = listOfNotNull(
                                profile.equippedEntryEffectId?.takeIf { it.isNotBlank() }?.let { "Entry: $it" },
                                profile.equippedNameDecorationId?.takeIf { it.isNotBlank() }?.let { "Name: $it" },
                                profile.equippedBadgeId?.takeIf { it.isNotBlank() }?.let { "Badge: $it" },
                                profile.equippedChatBubbleId?.takeIf { it.isNotBlank() }?.let { "Bubble: $it" },
                                profile.equippedRoomDecorationId?.takeIf { it.isNotBlank() }?.let { "Room: $it" },
                                profile.equippedSpecialEffectId?.takeIf { it.isNotBlank() }?.let { "FX: $it" },
                                profile.equippedVipDecorationId?.takeIf { it.isNotBlank() }?.let { "VIP: $it" }
                            )
                            Text(
                                text = if (activeSlots.isEmpty()) "No active decorations equipped yet"
                                else activeSlots.joinToString(" • "),
                                color = Color(0xFFB3A9D1),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color(0xFF151026),
                contentColor = Color(0xFFFFD700),
                edgePadding = 12.dp
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("All (${myCollection.size})", fontSize = 11.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Frames", fontSize = 11.sp) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Entries", fontSize = 11.sp) })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Name & Chat", fontSize = 11.sp) })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Badges & VIP", fontSize = 11.sp) })
                Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }, text = { Text("Room & FX", fontSize = 11.sp) })
                Tab(selected = selectedTab == 6, onClick = { selectedTab = 6 }, text = { Text("History", fontSize = 11.sp) })
            }

            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(44.dp))
                        Text("Your Collection is Empty", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Visit the Virtual Store to unlock custom PNG/GIF frames & entry animations.", color = Color(0xFFB3A9D1), fontSize = 12.sp)
                        Button(
                            onClick = onOpenStore,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color(0xFF120C21))
                        ) {
                            Text("Explore Virtual Store", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.assignmentId }) { item ->
                        val usable = item.isUsable(nowMs)
                        val validity = VirtualStoreEngine.remainingValidityLabel(item, nowMs)
                        val expiryText = if (item.permanent) "Permanent Ownership" else if (item.expiresAtMillis > 0L) {
                            "Expires ${dateFormat.format(Date(item.expiresAtMillis))} ($validity)"
                        } else validity

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF19132E),
                            border = BorderStroke(
                                width = if (item.equipped) 1.5.dp else 1.dp,
                                color = if (item.equipped) Color(0xFFFFD700) else Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.radialGradient(listOf(Color(0xFF2D1E54), Color(0xFF120D22)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    VirtualAssetImage(
                                        model = item.resolvedPreviewUrl(),
                                        contentDescription = item.itemName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(54.dp)
                                    )
                                }

                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = item.itemName,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.equipped) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0x33FFD700)) {
                                                Text(
                                                    text = "ACTIVE",
                                                    color = Color(0xFFFFD700),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 9.sp,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${item.resolvedType().label} • ${item.itemId}",
                                        color = Color(0xFFD8B4FE),
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = expiryText,
                                        color = if (usable) Color(0xFF4ADE80) else Color(0xFFF87171),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (selectedTab == 6) {
                                        Text(
                                            text = "Ref: ${item.assignmentId} • ${item.source.replace('_', ' ').uppercase()} • ${item.coinsPaid} Coins",
                                            color = Color(0xFF9E95B8),
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                val equipEligible = VirtualStoreEngine.canUserEquipItem(item, profile?.vipTier ?: 0, nowMs).isSuccess
                                if (selectedTab != 6) {
                                    if (usable && equipEligible) {
                                        if (item.equipped) {
                                            OutlinedButton(
                                                onClick = { onToggleEquip(item, false) },
                                                enabled = !busy,
                                                border = BorderStroke(1.dp, Color(0xFFFFD700)),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("collection_unequip_${item.assignmentId}")
                                            ) {
                                                Text("Remove", color = Color(0xFFFFD700), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Button(
                                                onClick = { onToggleEquip(item, true) },
                                                enabled = !busy,
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color(0xFF140D24)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("collection_equip_${item.assignmentId}")
                                            ) {
                                                Text("Activate", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    } else {
                                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0x22F87171)) {
                                            Text(
                                                text = when {
                                                    item.revoked -> "Revoked"
                                                    !usable -> "Expired"
                                                    else -> "VIP ${item.minVipTier}+"
                                                },
                                                color = Color(0xFFF87171),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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
    }
}

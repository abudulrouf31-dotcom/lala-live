package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.level.CharmBadgeTier
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.MAX_CONFIGURABLE_LEVEL
import com.example.data.level.WealthBadgeTier
import com.example.ui.components.CompactCharmLevelBadge
import com.example.ui.components.CompactLevelBadge
import com.example.ui.components.LevelEntryRibbonStrip
import com.example.ui.components.LevelTierEmblemCircle
import java.text.NumberFormat
import java.util.Locale

enum class MyLevelPrivilegeType {
    LEVEL_BADGE,
    UPGRADE_NOTIFICATION,
    TOP_RANK,
    LIVESTREAM_MIC,
    EXCLUSIVE_GIFTS,
    START_PARTY,
    START_LIVESTREAM,
    ENTRY_ANIMATION,
    EXCLUSIVE_CUSTOMER_SERVICE,
    EXCLUSIVE_VEHICLE
}

internal fun formatLevelNumber(v: Long): String =
    NumberFormat.getNumberInstance(Locale.US).format(v)

private val ModalBronzeBg = Color(0xFF513B2D)
private val ModalBronzeDark = Color(0xFF3E2C21)
private val ModalBorderGold = Color(0xFF9F7E61)
private val ModalGoldTitle = Color(0xFFFFE5B8)
private val ModalWarmMuted = Color(0xFFDCC3AA)
private val TableEspressoBg = Color(0xFF19120D)
private val TableRowDark = Color(0xFF231913)
private val TableHeaderBg = Color(0xFF31231A)
private val TableGridLine = Color(0xFF563F2E)
private val LinkTeal = Color(0xFF4FD1C5)

private data class ExclusiveGiftSpec(
    val unlockLevel: Int,
    val name: String,
    val emoji: String,
    val coins: Int,
    val useDrawable: Boolean = false
)

private val LevelExclusiveGiftsList = listOf(
    ExclusiveGiftSpec(3, "Winged Heart", "🪽", 299, useDrawable = true),
    ExclusiveGiftSpec(5, "Dream Moon", "🌙", 599),
    ExclusiveGiftSpec(6, "Rose Bear", "🧸", 999),
    ExclusiveGiftSpec(8, "Mystic Mask", "🎭", 1_999),
    ExclusiveGiftSpec(9, "Royal Crown", "👑", 3_999),
    ExclusiveGiftSpec(10, "Golden Castle", "🏰", 9_999)
)

/**
 * Rich interactive Privilege Preview Modal matching the warm-bronze luxury aesthetic of My Level.
 */
@Composable
fun MyLevelPrivilegeModal(
    privilege: MyLevelPrivilegeType,
    isCharmTab: Boolean,
    currentLevel: Int,
    displayName: String,
    levelConfig: LevelConfig,
    onOpenCustomerService: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val nextWealthTier = LevelProgressionEngine.nextWealthTierLevel(currentLevel) ?: 150
    val nextCharmTier = LevelProgressionEngine.nextCharmTierLevel(currentLevel) ?: 150
    val lv31Min = levelConfig.vehicleLv31MinLevel
    val lv54Min = levelConfig.vehicleLv54MinLevel

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 420.dp)
                .heightIn(max = 590.dp)
                .testTag("level_privilege_modal_${privilege.name.lowercase()}"),
            shape = RoundedCornerShape(22.dp),
            color = ModalBronzeBg,
            border = BorderStroke(1.2.dp, ModalBorderGold.copy(alpha = 0.75f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF5D4434), ModalBronzeBg, ModalBronzeDark))
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = when (privilege) {
                            MyLevelPrivilegeType.LEVEL_BADGE -> if (isCharmTab) "Charm level badge" else "Level badge"
                            MyLevelPrivilegeType.UPGRADE_NOTIFICATION -> "Upgrade notification"
                            MyLevelPrivilegeType.TOP_RANK -> "Top rank"
                            MyLevelPrivilegeType.LIVESTREAM_MIC -> "Livestream Mic"
                            MyLevelPrivilegeType.EXCLUSIVE_GIFTS -> "Exclusive gifts"
                            MyLevelPrivilegeType.START_PARTY -> "Start party"
                            MyLevelPrivilegeType.START_LIVESTREAM -> "Start livestream"
                            MyLevelPrivilegeType.ENTRY_ANIMATION -> "Entry animation"
                            MyLevelPrivilegeType.EXCLUSIVE_CUSTOMER_SERVICE -> "Exclusive customer service"
                            MyLevelPrivilegeType.EXCLUSIVE_VEHICLE -> "Exclusive vehicle"
                        },
                        color = ModalGoldTitle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(32.dp)
                            .testTag("level_privilege_modal_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = ModalWarmMuted
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                when (privilege) {
                    MyLevelPrivilegeType.LEVEL_BADGE -> {
                        // Chat preview card showing upgraded badges in action
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF211626),
                            border = BorderStroke(0.8.dp, ModalBorderGold.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isCharmTab) CompactCharmLevelBadge(level = currentLevel.coerceAtLeast(1))
                                    else CompactLevelBadge(level = currentLevel.coerceAtLeast(1))
                                    Text(
                                        text = "$displayName sent a gift to host",
                                        color = Color(0xFFE9D5FF),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isCharmTab) CompactCharmLevelBadge(level = nextCharmTier)
                                    else CompactLevelBadge(level = nextWealthTier)
                                    Text(
                                        text = "Next tier badge shines brighter in chat!",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF9333EA)) {
                                        Text(
                                            text = "Host",
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "Welcome everyone to LALA LIVE!",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Your badge will upgrade as your level increases",
                            color = ModalWarmMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))

                        // Scrollable Badge Tier Table
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ModalBronzeDark,
                            border = BorderStroke(0.8.dp, TableGridLine),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 260.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(TableHeaderBg)
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    Text("Level", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                                    Text("Badge", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                                }
                                HorizontalDivider(color = TableGridLine)
                                LazyColumn {
                                    if (isCharmTab) {
                                        items(CharmBadgeTier.entries) { tier ->
                                            val sampleLv = tier.minLevel.coerceAtLeast(1)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tier.rangeLabel,
                                                    color = ModalGoldTitle,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f),
                                                    textAlign = TextAlign.Center
                                                )
                                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                                    CompactCharmLevelBadge(level = sampleLv)
                                                }
                                            }
                                            HorizontalDivider(color = TableGridLine.copy(alpha = 0.6f))
                                        }
                                    } else {
                                        items(WealthBadgeTier.entries) { tier ->
                                            val sampleLv = tier.minLevel.coerceAtLeast(1)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tier.rangeLabel,
                                                    color = ModalGoldTitle,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f),
                                                    textAlign = TextAlign.Center
                                                )
                                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                                    CompactLevelBadge(level = sampleLv)
                                                }
                                            }
                                            HorizontalDivider(color = TableGridLine.copy(alpha = 0.6f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MyLevelPrivilegeType.UPGRADE_NOTIFICATION -> {
                        Image(
                            painter = painterResource(id = R.drawable.img_level_upgrade_rocket_1796229664820),
                            contentDescription = "Upgrade Notification Rocket",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, ModalBorderGold, RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LevelTierEmblemCircle(level = currentLevel.coerceAtLeast(1), size = 40.dp)
                            Text("»»»»", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            LevelTierEmblemCircle(level = nextWealthTier, size = 44.dp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "A higher level will make you cooler in LALA LIVE",
                            color = ModalGoldTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Every time your Wealth Level advances, a golden celebratory upgrade banner announces your achievement across LALA LIVE.",
                            color = ModalWarmMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    MyLevelPrivilegeType.TOP_RANK -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF231812),
                            border = BorderStroke(0.8.dp, ModalBorderGold.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Live Room Audience Ranking", color = ModalGoldTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                listOf(
                                    Triple("#1", displayName, maxOf(currentLevel, 70)),
                                    Triple("#2", "Royal Supporter", 45),
                                    Triple("#3", "VIP Listener", 22)
                                ).forEach { (rank, name, lv) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(rank, color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                        Text(name, color = Color.White, fontSize = 12.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        CompactLevelBadge(level = lv)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFFFDE047), modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "The higher the level, the higher the audience rank",
                            color = ModalGoldTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Audience members inside every LALA LIVE Party and Livestream room are automatically ranked from highest Wealth Level to lowest.",
                            color = ModalWarmMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    MyLevelPrivilegeType.LIVESTREAM_MIC -> {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Color(0xFF8C6239), ModalBronzeDark)))
                                .border(2.dp, Color(0xFFFDE047), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Livestream Mic", tint = Color(0xFFFFE58F), modifier = Modifier.size(40.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Connect on Mic with Live Hosts",
                            color = ModalGoldTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Higher Wealth Levels give you priority access to join host video/audio mic seats during LALA LIVE broadcasts and party rooms.",
                            color = ModalWarmMuted,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    MyLevelPrivilegeType.EXCLUSIVE_GIFTS -> {
                        Image(
                            painter = painterResource(id = R.drawable.img_level_gift_wings_1796229663081),
                            contentDescription = "Exclusive Level Gift",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.2.dp, Color(0xFFFDE68A), RoundedCornerShape(18.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Unlock exclusive luxury 3D gifts as you level up",
                            color = ModalWarmMuted,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ModalBronzeDark,
                            border = BorderStroke(0.8.dp, TableGridLine),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(TableHeaderBg)
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text("Level", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.35f), textAlign = TextAlign.Center)
                                    Text("Exclusive Gift", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.65f), textAlign = TextAlign.Center)
                                }
                                HorizontalDivider(color = TableGridLine)
                                LazyColumn {
                                    items(LevelExclusiveGiftsList) { g ->
                                        val unlocked = currentLevel >= g.unlockLevel
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(modifier = Modifier.weight(0.35f), contentAlignment = Alignment.Center) {
                                                Text("LV.${g.unlockLevel}", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                            }
                                            Row(
                                                modifier = Modifier.weight(0.65f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (g.useDrawable) {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.img_level_gift_wings_1796229663081),
                                                        contentDescription = g.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                                                    )
                                                } else {
                                                    Text(g.emoji, fontSize = 22.sp)
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(g.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                    Text("${formatLevelNumber(g.coins.toLong())} coins", color = Color(0xFFFDE68A), fontSize = 10.5.sp)
                                                }
                                                Icon(
                                                    imageVector = if (unlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                                    contentDescription = if (unlocked) "Unlocked" else "Locked",
                                                    tint = if (unlocked) Color(0xFF4ADE80) else ModalWarmMuted.copy(alpha = 0.6f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = TableGridLine.copy(alpha = 0.6f))
                                    }
                                }
                            }
                        }
                    }

                    MyLevelPrivilegeType.START_PARTY -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF281A36),
                            border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("🎉 Multi-Seat Audio & Video Party", color = Color(0xFFF3E8FF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    "Host up to 16 guests on stage with VIP themes, room music, games, and gift rain.",
                                    color = ModalWarmMuted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    MyLevelPrivilegeType.START_LIVESTREAM -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF2B1823),
                            border = BorderStroke(1.dp, Color(0xFFF472B6).copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("📹 Go Live on LALA LIVE", color = Color(0xFFFCE7F3), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    "Broadcast solo or PK battles in HD, receive gems to raise your Charm Level, and grow your fan community.",
                                    color = ModalWarmMuted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    MyLevelPrivilegeType.ENTRY_ANIMATION -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1A1224),
                            border = BorderStroke(0.8.dp, ModalBorderGold.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Current Room Entry Banner", color = ModalWarmMuted, fontSize = 11.sp)
                                LevelEntryRibbonStrip(
                                    level = currentLevel.coerceAtLeast(1),
                                    displayName = displayName
                                )
                                Text("Next Tier Entry Banner (Lv.$nextWealthTier)", color = Color(0xFFFDE68A), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                LevelEntryRibbonStrip(
                                    level = nextWealthTier,
                                    displayName = displayName
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Every level tier unlocks a distinct glowing entrance ribbon when you join any LALA LIVE room.",
                            color = ModalWarmMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    MyLevelPrivilegeType.EXCLUSIVE_CUSTOMER_SERVICE -> {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Color(0xFF8C6239), ModalBronzeDark)))
                                .border(2.dp, Color(0xFFFDE047), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SupportAgent, contentDescription = "Exclusive Customer Service", tint = Color(0xFFFFE58F), modifier = Modifier.size(38.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "24/7 Priority VIP Support",
                            color = ModalGoldTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Enjoy priority assistance from LALA LIVE exclusive customer service for account, gifting, and VIP inquiries.",
                            color = ModalWarmMuted,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                        if (onOpenCustomerService != null) {
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenCustomerService()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Contact Customer Service", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    MyLevelPrivilegeType.EXCLUSIVE_VEHICLE -> {
                        var selectedPreview by remember { mutableIntStateOf(if (currentLevel >= lv54Min) 1 else 0) }
                        val previewRes = if (selectedPreview == 1) {
                            R.drawable.img_vehicle_blue_supercar_1796229664167
                        } else {
                            R.drawable.img_vehicle_gold_moto_1796229663483
                        }
                        Image(
                            painter = painterResource(id = previewRes),
                            contentDescription = if (selectedPreview == 1) "3D Blue Supercar" else "3D Golden Motorcycle",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.2.dp, Color(0xFFFDE68A), RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Automatically rides into every Live & Party room when you join!",
                            color = ModalWarmMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ModalBronzeDark,
                            border = BorderStroke(0.8.dp, TableGridLine),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(TableHeaderBg)
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text("Level", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.3f), textAlign = TextAlign.Center)
                                    Text("3D Exclusive Vehicle", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.7f), textAlign = TextAlign.Center)
                                }
                                HorizontalDivider(color = TableGridLine)
                                // LV 31 Golden Motorcycle
                                val unlocked31 = currentLevel >= lv31Min
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedPreview = 0 }
                                        .background(if (selectedPreview == 0) Color(0x33F59E0B) else Color.Transparent)
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("LV.$lv31Min", color = Color(0xFFFDE047), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.weight(0.3f), textAlign = TextAlign.Center)
                                    Row(
                                        modifier = Modifier.weight(0.7f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_vehicle_gold_moto_1796229663483),
                                            contentDescription = "3D Golden Motorcycle",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(44.dp, 30.dp).clip(RoundedCornerShape(6.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("3D Golden Motorcycle", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text(if (unlocked31) "Unlocked & Active" else "Unlocks at Lv.$lv31Min", color = if (unlocked31) Color(0xFF4ADE80) else ModalWarmMuted, fontSize = 10.5.sp)
                                        }
                                    }
                                }
                                HorizontalDivider(color = TableGridLine)
                                // LV 54 Blue Supercar
                                val unlocked54 = currentLevel >= lv54Min
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedPreview = 1 }
                                        .background(if (selectedPreview == 1) Color(0x3338BDF8) else Color.Transparent)
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("LV.$lv54Min", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.weight(0.3f), textAlign = TextAlign.Center)
                                    Row(
                                        modifier = Modifier.weight(0.7f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_vehicle_blue_supercar_1796229664167),
                                            contentDescription = "3D Blue Supercar",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(44.dp, 30.dp).clip(RoundedCornerShape(6.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("3D Blue Supercar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text(if (unlocked54) "Unlocked & Active" else "Unlocks at Lv.$lv54Min", color = if (unlocked54) Color(0xFF4ADE80) else ModalWarmMuted, fontSize = 10.5.sp)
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

/**
 * Exact "Level description" screen opened from the top-right (?) icon on My Level.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelDescriptionSubScreen(
    onOpenWealthUpgradeTable: () -> Unit,
    onOpenCharmUpgradeTable: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = TableEspressoBg,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = TableEspressoBg,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                title = {
                    Text("Level description", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("level_description_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "1. How do I upgrade my wealth level?",
                color = ModalGoldTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Wealth level reflects your generosity and activity across LALA LIVE. Earn Wealth EXP through the channels below:",
                color = ModalWarmMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            // 2-Column EXP Sources Table
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TableRowDark,
                border = BorderStroke(1.dp, TableGridLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TableHeaderBg)
                            .padding(vertical = 10.dp, horizontal = 12.dp)
                    ) {
                        Text("EXP Source", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(0.45f))
                        Text("EXP Earned", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(0.55f))
                    }
                    HorizontalDivider(color = TableGridLine)
                    val rows = listOf(
                        "Send regular gifts" to "1 Coin = 1 EXP",
                        "Send lucky gifts" to "100 Coins = 1 EXP",
                        "Watch livestream" to "5 EXP / min (up to 300/day)",
                        "Chat in live room" to "5 EXP / message (up to 100/day)"
                    )
                    rows.forEachIndexed { idx, (source, earned) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(source, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(0.45f))
                            Text(earned, color = ModalWarmMuted, fontSize = 13.sp, modifier = Modifier.weight(0.55f))
                        }
                        if (idx < rows.lastIndex) HorizontalDivider(color = TableGridLine.copy(alpha = 0.7f))
                    }
                }
            }

            Text(
                text = "Wealth Level Upgrade Table  ›",
                color = LinkTeal,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable(onClick = onOpenWealthUpgradeTable)
                    .padding(vertical = 4.dp)
                    .testTag("open_wealth_upgrade_table_link")
            )

            HorizontalDivider(color = TableGridLine.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "2. How do I upgrade my charm level?",
                color = ModalGoldTitle,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Charm level reflects the gifts and gems you receive from supporters in LALA LIVE livestreams, party rooms, and profiles.",
                color = ModalWarmMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TableRowDark,
                border = BorderStroke(1.dp, TableGridLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Receive gifts (Gems)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("1 Gem = 1 Charm EXP", color = Color(0xFFF9A8D4), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "Charm Level Upgrade Table  ›",
                color = LinkTeal,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable(onClick = onOpenCharmUpgradeTable)
                    .padding(vertical = 4.dp)
                    .testTag("open_charm_upgrade_table_link")
            )
        }
    }
}

/**
 * Exact warm espresso-dark "Upgrade Table" showing Lv.0..Lv.N with unified badges and Required EXP.
 * Automatically reflects live CEO edits and any newly added levels beyond Lv.150!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelUpgradeTableSubScreen(
    isCharmTable: Boolean,
    thresholds: List<Long>,
    currentUserLevel: Int,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = TableEspressoBg,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = TableEspressoBg,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isCharmTable) "Charm Upgrade Table" else "Upgrade Table",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            text = "Lv.0 – Lv.${thresholds.lastIndex}",
                            color = ModalWarmMuted,
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("level_upgrade_table_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = TableRowDark,
                border = BorderStroke(1.dp, TableGridLine),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TableHeaderBg)
                            .padding(vertical = 11.dp, horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Level",
                            color = ModalGoldTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(0.46f),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Required EXP",
                            color = ModalGoldTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(0.54f),
                            textAlign = TextAlign.Center
                        )
                    }
                    HorizontalDivider(color = TableGridLine)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("level_upgrade_table_list")
                    ) {
                        itemsIndexed(thresholds, key = { idx, _ -> "row_${isCharmTable}_$idx" }) { level, reqExp ->
                            val isCurrent = level == currentUserLevel
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isCurrent) Color(0x33F59E0B) else Color.Transparent)
                                    .padding(vertical = 10.dp, horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(0.46f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Lv.$level",
                                        color = if (isCurrent) Color(0xFFFDE047) else Color.White,
                                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.widthIn(min = 44.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    if (isCharmTable) {
                                        CompactCharmLevelBadge(level = level)
                                    } else {
                                        CompactLevelBadge(level = level)
                                    }
                                }
                                Text(
                                    text = formatLevelNumber(reqExp),
                                    color = if (isCurrent) Color(0xFFFDE047) else ModalGoldTitle,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(0.54f),
                                    textAlign = TextAlign.Center
                                )
                            }
                            HorizontalDivider(color = TableGridLine.copy(alpha = 0.65f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * CEO Mobile Level Manager Modal: lets CEO edit EXP/coins of any Wealth or Charm level,
 * add new levels beyond Lv.150 (up to Lv.300), adjust Lv.31/Lv.54 vehicle unlock thresholds,
 * and publish immediately to Firestore (`levelConfigs/current`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoMobileLevelManagerSheet(
    levelConfig: LevelConfig,
    onPublish: (draft: LevelConfig, changeNote: String) -> Unit,
    onDismiss: () -> Unit
) {
    var editingCharm by remember { mutableStateOf(false) }
    val wealthList = remember(levelConfig.version) {
        mutableStateListOf<Long>().apply { addAll(levelConfig.effectiveWealthThresholds()) }
    }
    val charmList = remember(levelConfig.version) {
        mutableStateListOf<Long>().apply { addAll(levelConfig.effectiveCharmThresholds()) }
    }
    var lv31Text by remember(levelConfig.version) { mutableStateOf(levelConfig.vehicleLv31MinLevel.toString()) }
    var lv54Text by remember(levelConfig.version) { mutableStateOf(levelConfig.vehicleLv54MinLevel.toString()) }
    var searchLevel by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activeList = if (editingCharm) charmList else wealthList
    val filteredIndices = remember(activeList.size, searchLevel) {
        val q = searchLevel.trim()
        if (q.isEmpty()) activeList.indices.toList()
        else activeList.indices.filter { it.toString().contains(q) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF17110D),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("CEO Level Economy Control", color = ModalGoldTitle, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Text("Edit coins/EXP per level or add new levels (v${levelConfig.version})", color = ModalWarmMuted, fontSize = 11.5.sp)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ModalWarmMuted)
                }
            }

            // Toggle Wealth vs Charm
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !editingCharm,
                    onClick = { editingCharm = false; errorMsg = null },
                    label = { Text("Wealth (Lv.0–${wealthList.lastIndex})", fontSize = 12.sp) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = editingCharm,
                    onClick = { editingCharm = true; errorMsg = null },
                    label = { Text("Charm (Lv.0–${charmList.lastIndex})", fontSize = 12.sp) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Vehicle unlock level controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = lv31Text,
                    onValueChange = { lv31Text = it.filter(Char::isDigit).take(3) },
                    label = { Text("Gold Moto Lv.", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                OutlinedTextField(
                    value = lv54Text,
                    onValueChange = { lv54Text = it.filter(Char::isDigit).take(3) },
                    label = { Text("Supercar Lv.", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            }

            // Search + Add Level Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchLevel,
                    onValueChange = { searchLevel = it.filter(Char::isDigit) },
                    placeholder = { Text("Filter level #", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Button(
                    onClick = {
                        if (activeList.size <= MAX_CONFIGURABLE_LEVEL) {
                            val lastVal = activeList.lastOrNull() ?: 0L
                            val suggested = maxOf(lastVal + 1_000_000L, (lastVal * 1.08).toLong())
                            activeList.add(suggested)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("ceo_add_new_level_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Lv.${activeList.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            errorMsg?.let { err ->
                Text(err, color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredIndices, key = { "edit_${editingCharm}_$it" }) { lvl ->
                    val currentVal = activeList[lvl]
                    var textVal by remember(lvl, editingCharm, currentVal) { mutableStateOf(currentVal.toString()) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TableRowDark)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Lv.$lvl", color = ModalGoldTitle, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.width(48.dp))
                        if (editingCharm) CompactCharmLevelBadge(level = lvl) else CompactLevelBadge(level = lvl)
                        OutlinedTextField(
                            value = textVal,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(15)
                                textVal = digits
                                if (lvl > 0) {
                                    digits.toLongOrNull()?.let { parsed -> activeList[lvl] = parsed }
                                }
                            },
                            enabled = lvl > 0,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                disabledTextColor = ModalWarmMuted
                            )
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val wCheck = LevelProgressionEngine.validateDynamicThresholds(wealthList.toList())
                    val cCheck = LevelProgressionEngine.validateDynamicThresholds(charmList.toList())
                    if (wCheck.isFailure) {
                        errorMsg = "Wealth Table: ${wCheck.exceptionOrNull()?.message}"
                        return@Button
                    }
                    if (cCheck.isFailure) {
                        errorMsg = "Charm Table: ${cCheck.exceptionOrNull()?.message}"
                        return@Button
                    }
                    val draft = levelConfig.copy(
                        thresholds = wCheck.getOrThrow(),
                        wealthThresholds = wCheck.getOrThrow(),
                        charmThresholds = cCheck.getOrThrow(),
                        vehicleLv31MinLevel = (lv31Text.toIntOrNull() ?: 31).coerceIn(1, MAX_CONFIGURABLE_LEVEL),
                        vehicleLv54MinLevel = (lv54Text.toIntOrNull() ?: 54).coerceIn(1, MAX_CONFIGURABLE_LEVEL)
                    )
                    onPublish(draft, "CEO updated Wealth (Lv.0–${wealthList.lastIndex}) & Charm (Lv.0–${charmList.lastIndex}) tables")
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ceo_publish_levels_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEAB308)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF1A120A), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save & Publish to All Apps", color = Color(0xFF1A120A), fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

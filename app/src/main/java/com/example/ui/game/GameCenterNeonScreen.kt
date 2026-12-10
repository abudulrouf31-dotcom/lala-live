package com.example.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.game.FruitRollerConfig
import java.text.NumberFormat
import java.util.Locale

private val GcBgTop = Color(0xFF19063B)
private val GcBgMid = Color(0xFF0D0429)
private val GcBgBottom = Color(0xFF07021A)
private val GcNeonPurple = Color(0xFFA855F7)
private val GcNeonMagenta = Color(0xFFE879F9)
private val GcNeonCyan = Color(0xFF38BDF8)
private val GcNeonBlue = Color(0xFF2563EB)
private val GcGoldBright = Color(0xFFFFF08A)
private val GcGoldPrimary = Color(0xFFFACC15)
private val GcGoldDeep = Color(0xFFD97706)

/**
 * Neon Royal-Purple Arcade Game Center screen for the Me -> Games hub.
 * - Live Wallet Coins bar + direct Coin Seller shortcut at top.
 * - "Play & Win More Rewards!" glowing trophy hero banner.
 * - Clean real playable games grid featuring ONLY the live multiplayer FRUIT ROLLER game
 *   (all placeholder/mock room games removed).
 * - Bottom neon action bar with ONLY "Coin Seller >" and "Rules >" (no empty Banner button)
 *   plus "Play Smart • Win Big" footer.
 */
@Composable
fun GameCenterNeonScreen(
    effectiveCoins: Long,
    onOpenCoinSeller: () -> Unit,
    onOpenFruitRoller: () -> Unit,
    onBack: () -> Unit,
    fruitRollerConfig: FruitRollerConfig = FruitRollerConfig()
) {
    BackHandler(onBack = onBack)

    var showRulesDialog by remember { mutableStateOf(false) }

    val formattedCoins = remember(effectiveCoins) {
        NumberFormat.getIntegerInstance(Locale.US).format(effectiveCoins.coerceAtLeast(0L))
    }

    val infiniteTransition = rememberInfiniteTransition(label = "gc_neon_pulse")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow_pulse"
    )
    val badgePulse by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "badge_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(GcBgTop, Color(0xFF1F084A), GcBgMid, Color(0xFF120536), GcBgBottom)
                )
            )
            .testTag("game_center_screen")
    ) {
        // Cosmic Neon Light Arcs & Sparkle Backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top radiant violet-magenta halo behind "Game Center"
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(GcNeonMagenta.copy(alpha = 0.34f * glowPulse), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.08f),
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.5f, h * 0.08f)
            )
            // Mid-left electric blue glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(GcNeonBlue.copy(alpha = 0.25f), Color.Transparent),
                    center = Offset(w * 0.1f, h * 0.45f),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.1f, h * 0.45f)
            )
            // Bottom electric cyan-magenta energy waves
            val wave1 = Path().apply {
                moveTo(0f, h * 0.90f)
                cubicTo(w * 0.3f, h * 0.84f, w * 0.7f, h * 0.96f, w, h * 0.88f)
            }
            drawPath(
                path = wave1,
                brush = Brush.horizontalGradient(listOf(GcNeonCyan.copy(alpha = 0.45f), GcNeonMagenta.copy(alpha = 0.5f), GcNeonCyan.copy(alpha = 0.45f))),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            val wave2 = Path().apply {
                moveTo(0f, h * 0.94f)
                cubicTo(w * 0.35f, h * 0.99f, w * 0.65f, h * 0.87f, w, h * 0.93f)
            }
            drawPath(
                path = wave2,
                brush = Brush.horizontalGradient(listOf(GcNeonPurple.copy(alpha = 0.35f), GcNeonCyan.copy(alpha = 0.5f), GcNeonPurple.copy(alpha = 0.35f))),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Crisp starlight sparkles
            val stars = listOf(
                Offset(w * 0.12f, h * 0.10f) to 2.2f,
                Offset(w * 0.86f, h * 0.12f) to 2.6f,
                Offset(w * 0.24f, h * 0.22f) to 1.8f,
                Offset(w * 0.78f, h * 0.27f) to 2.0f,
                Offset(w * 0.10f, h * 0.62f) to 2.3f,
                Offset(w * 0.90f, h * 0.58f) to 2.0f,
                Offset(w * 0.18f, h * 0.80f) to 1.9f,
                Offset(w * 0.84f, h * 0.77f) to 2.4f
            )
            stars.forEach { (pos, r) ->
                drawCircle(color = GcGoldBright.copy(alpha = 0.75f), radius = r.dp.toPx(), center = pos)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Scrollable Top + Hero + Playable Games Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Header: Back + Crown + "Game Center" Metallic Title + Gold Gamepad
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF280D59).copy(alpha = 0.88f))
                            .border(1.2.dp, GcNeonPurple.copy(alpha = 0.75f), CircleShape)
                            .testTag("game_center_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = GcGoldPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Game ",
                                    style = TextStyle(
                                        brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFDBEAFE))),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic
                                    )
                                )
                                Text(
                                    text = "Center",
                                    style = TextStyle(
                                        brush = Brush.verticalGradient(listOf(GcGoldBright, GcGoldPrimary, GcGoldDeep)),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic
                                    )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(126.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Transparent, GcGoldPrimary, GcGoldBright, Color.Transparent)
                                        )
                                    )
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = GcGoldPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // 2. Top Neon Coins & Direct Coin Seller Pill Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF1A073F).copy(alpha = 0.94f),
                    border = BorderStroke(
                        width = 1.6.dp,
                        brush = Brush.horizontalGradient(listOf(GcNeonMagenta, GcNeonCyan, GcNeonMagenta))
                    ),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(listOf(GcGoldBright, GcGoldPrimary, GcGoldDeep))
                                    )
                                    .border(1.2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MonetizationOn,
                                    contentDescription = "My Coins",
                                    tint = Color(0xFF451A03),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "My Coins :",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formattedCoins,
                                    color = GcGoldPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("game_center_my_coins_text")
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(22.dp)
                                .background(Color.White.copy(alpha = 0.25f))
                        )

                        Spacer(Modifier.width(10.dp))

                        Surface(
                            modifier = Modifier
                                .clickable(onClick = onOpenCoinSeller)
                                .testTag("game_center_top_coin_seller_btn"),
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.2.dp, GcNeonMagenta.copy(alpha = 0.85f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF7C3AED), Color(0xFF5B21B6), Color(0xFF9333EA))
                                        )
                                    )
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ShoppingCart,
                                    contentDescription = "Coin Seller",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Coin Seller",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // 3. Glossy "Play & Win More Rewards!" Trophy Banner Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenFruitRoller)
                        .testTag("game_center_hero_banner"),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF1E0B4B),
                    border = BorderStroke(
                        width = 1.8.dp,
                        brush = Brush.horizontalGradient(listOf(GcNeonCyan, GcNeonMagenta, GcGoldPrimary, GcNeonCyan))
                    ),
                    shadowElevation = 12.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF1D1052), Color(0xFF4C1D95), Color(0xFF1E3A8A))
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Radiant Golden Trophy Medallion
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        Brush.radialGradient(
                                            listOf(GcGoldPrimary.copy(alpha = 0.42f), Color(0xFF2E1065).copy(alpha = 0.85f))
                                        )
                                    )
                                    .border(1.5.dp, GcGoldBright.copy(alpha = 0.8f), RoundedCornerShape(20.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = "Win Rewards Trophy",
                                    tint = GcGoldPrimary,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .scale(badgePulse)
                                )
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = GcGoldBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Play & Win",
                                        style = TextStyle(
                                            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFE0F2FE))),
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Black,
                                            fontStyle = FontStyle.Italic
                                        )
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFB91C1C),
                                    border = BorderStroke(1.2.dp, GcGoldPrimary)
                                ) {
                                    Text(
                                        text = "More Rewards!",
                                        color = GcGoldBright,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = "Real Wallet Coins • Instant Win Payouts",
                                    color = Color(0xFFE9D5FF),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // 4. Section Label: Live Games
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = GcGoldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "LIVE GAMES",
                            color = GcGoldBright,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF14532D).copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, Color(0xFF4ADE80))
                    ) {
                        Text(
                            text = "ONLINE NOW",
                            color = Color(0xFF4ADE80),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // 5. Exclusive Playable Game Card: FRUIT ROLLER (Iconic Neon Arcade Tile + Play CTA)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenFruitRoller)
                        .testTag("game_center_fruit_roller_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1A0842).copy(alpha = 0.94f),
                    border = BorderStroke(
                        width = 2.dp,
                        brush = Brush.linearGradient(listOf(GcGoldBright, GcGoldPrimary, GcNeonMagenta, GcNeonCyan))
                    ),
                    shadowElevation = 14.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF2B0E68), Color(0xFF16073B), Color(0xFF210B4F))
                                )
                            )
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Glowing Gold-Framed Square Game Icon (matching mockup tile style)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(106.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .border(
                                            width = 2.6.dp,
                                            brush = Brush.linearGradient(listOf(GcGoldBright, GcGoldPrimary, GcNeonMagenta)),
                                            shape = RoundedCornerShape(22.dp)
                                        )
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_fruit_roller_logo_1796835582156),
                                        contentDescription = "Fruit Roller Game Icon",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFE11D48),
                                        border = BorderStroke(1.dp, GcGoldBright)
                                    ) {
                                        Text(
                                            text = "HOT",
                                            color = Color.White,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                // Glowing Purple Name Capsule right under the icon (exact mockup styling)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF2C0E6E),
                                    border = BorderStroke(1.2.dp, GcNeonPurple)
                                ) {
                                    Text(
                                        text = "Fruit Roller",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            // Details & Play Button
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "FRUIT ROLLER",
                                    style = TextStyle(
                                        brush = Brush.verticalGradient(listOf(GcGoldBright, GcGoldPrimary)),
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp
                                    )
                                )
                                Text(
                                    text = "Pick your lucky fruits in 15s live rounds. Hit BIG LUCK (x2), SUPER LUCK (x3) & up to x50 real coin payouts!",
                                    color = Color(0xFFE9D5FF),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NeonFeaturePill("x4 – x50", GcGoldPrimary)
                                    NeonFeaturePill("BIG & SUPER", GcNeonCyan)
                                }

                                Spacer(Modifier.height(2.dp))

                                Button(
                                    onClick = onOpenFruitRoller,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF16A34A), Color(0xFF22C55E), Color(0xFF15803D))
                                            )
                                        )
                                        .border(1.4.dp, GcGoldBright, RoundedCornerShape(14.dp))
                                        .testTag("game_center_fruit_roller_play_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "PLAY NOW",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }

            // 6. Bottom Neon Dock: ONLY "Coin Seller >" & "Rules >" (Banner removed as requested!) + Tagline
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Glossy Gold "Coin Seller >" Button
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clickable(onClick = onOpenCoinSeller)
                            .testTag("game_center_bottom_coin_seller_btn"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.8.dp, GcGoldBright),
                        shadowElevation = 10.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFD97706))
                                    )
                                )
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = "Buy Coins",
                                tint = Color(0xFF451A03),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Coin Seller",
                                color = Color(0xFF2B0F02),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF2B0F02),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Glossy Electric Blue "Rules >" Button
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clickable { showRulesDialog = true }
                            .testTag("game_center_bottom_rules_btn"),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.8.dp, Color(0xFF93C5FD)),
                        shadowElevation = 10.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF1D4ED8))
                                    )
                                )
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = "Game Rules",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Rules",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Footer Tagline: "Play Smart • Win Big"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(1.5.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, GcGoldPrimary)))
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = GcGoldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Play Smart  •  Win Big",
                        color = GcGoldBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(1.5.dp)
                            .background(Brush.horizontalGradient(listOf(GcGoldPrimary, Color.Transparent)))
                    )
                }
            }
        }
    }

    // Complete Fruit Roller Rules Modal opened directly from Game Center "Rules >" button
    if (showRulesDialog) {
        FruitRollerRulesDialog(
            config = fruitRollerConfig,
            onDismiss = { showRulesDialog = false }
        )
    }
}

@Composable
private fun NeonFeaturePill(label: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.72f))
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

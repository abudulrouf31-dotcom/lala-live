package com.example.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.game.FruitRollerConfig
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitRollerRound
import com.example.data.game.RoundSettlementSummary
import com.example.data.game.SpecialLuckMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Large, dramatic center-screen WIN / LOSS overlay displayed during the AWARDING phase.
 * - Big radiant gold-emerald "YOU WIN!" card with pulsing starburst, huge coin reward, and win streak.
 * - Big unmistakable crimson "LOSS" card showing what landed and exact coins lost.
 * - Clean compact "ROUND RESULT" banner when spectating without a bet.
 */
@Composable
fun FruitRollerResultBannerOverlay(
    visible: Boolean,
    round: FruitRollerRound?,
    settlement: RoundSettlementSummary?,
    config: FruitRollerConfig,
    winStreak: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fruitMap = config.fruits.associateBy { it.id }
    val winningIds = round?.winningFruitIds.orEmpty().ifEmpty { settlement?.winningFruitIds.orEmpty() }
    val specialMode = round?.parsedSpecialMode ?: SpecialLuckMode.NONE
    val userPlacedBet = (settlement?.totalBetCoins ?: 0L) > 0L
    val userWon = (settlement?.totalPayoutCoins ?: 0L) > 0L

    val inf = rememberInfiniteTransition(label = "result_burst")
    val pulse by inf.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val spinAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000), RepeatMode.Restart),
        label = "rays_angle"
    )

    AnimatedVisibility(
        visible = visible && winningIds.isNotEmpty(),
        enter = fadeIn(tween(180)) + scaleIn(
            initialScale = 0.72f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        ),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (userPlacedBet) 0.56f else 0.22f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!userPlacedBet) {
                // Sleek spectator result card
                Surface(
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .testTag("fruit_spectator_result_card"),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF281006).copy(alpha = 0.96f),
                    border = BorderStroke(2.dp, FrGoldPrimary)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (specialMode != SpecialLuckMode.NONE) {
                            SpecialModePill(specialMode)
                        }
                        Text(
                            text = "ROUND WINNER",
                            color = FrGoldLight,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            winningIds.forEach { fid ->
                                val slot = fruitMap[fid]
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    FruitVisualBadge(slot = slot, size = 48.dp)
                                    Text(
                                        text = slot?.name ?: fid,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Next round starting shortly...",
                            color = Color(0xFFFDE68A).copy(alpha = 0.78f),
                            fontSize = 11.sp
                        )
                    }
                }
            } else if (userWon && settlement != null) {
                // BIG DRAMATIC "YOU WIN!" CELEBRATION OVERLAY
                Box(
                    modifier = Modifier.widthIn(max = 350.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Rotating radiant golden rays behind card
                    Canvas(modifier = Modifier.size(320.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxR = size.minDimension / 2f
                        val rayCount = 12
                        for (i in 0 until rayCount) {
                            val rad = ((spinAngle + i * (360f / rayCount)) * PI / 180.0)
                            val end = Offset(
                                center.x + (cos(rad) * maxR).toFloat(),
                                center.y + (sin(rad) * maxR).toFloat()
                            )
                            drawLine(
                                brush = Brush.linearGradient(
                                    listOf(FrGoldLight.copy(alpha = 0.45f), Color.Transparent),
                                    start = center,
                                    end = end
                                ),
                                start = center,
                                end = end,
                                strokeWidth = 18.dp.toPx()
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scale(pulse)
                            .testTag("fruit_big_win_overlay"),
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFF0E3F24),
                        border = BorderStroke(3.dp, FrGoldLight),
                        shadowElevation = 18.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF1A6B3C),
                                            Color(0xFF0F4426),
                                            Color(0xFF1F1604)
                                        )
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = FrGoldLight,
                                    modifier = Modifier.size(26.dp)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = FrGoldPrimary,
                                    border = BorderStroke(2.dp, Color.White)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EmojiEvents,
                                        contentDescription = "Winner Trophy",
                                        tint = Color(0xFF3E1907),
                                        modifier = Modifier
                                            .padding(8.dp)
                                            .size(34.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = FrGoldLight,
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            if (specialMode != SpecialLuckMode.NONE) {
                                SpecialModePill(specialMode)
                            }

                            Text(
                                text = "WIN!",
                                color = FrGoldLight,
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 3.sp,
                                textAlign = TextAlign.Center
                            )

                            // Winning Fruit Medallions
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                winningIds.forEach { fid ->
                                    val slot = fruitMap[fid]
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        FruitVisualBadge(slot = slot, size = 46.dp)
                                        Text(
                                            text = slot?.name ?: fid,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Giant Payout Number
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF072615),
                                border = BorderStroke(1.5.dp, FrGoldPrimary)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "+${FruitRollerEngine.formatCompactCoins(settlement.totalPayoutCoins)} COINS WON",
                                        color = Color(0xFF4ADE80),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp
                                    )
                                    Text(
                                        text = "Bet: ${FruitRollerEngine.formatCompactCoins(settlement.totalBetCoins)} (${settlement.betTier.label})  •  Profit: +${FruitRollerEngine.formatCompactCoins(settlement.netProfitCoins.coerceAtLeast(0L))}",
                                        color = FrGoldLight,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    settlement.walletBalanceAfter?.let { balAfter ->
                                        Text(
                                            text = "Wallet Balance: ${FruitRollerEngine.formatCompactCoins(balAfter)} Coins",
                                            color = Color(0xFFA7F3D0),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }

                            if (winStreak >= 2) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFFEA580C),
                                    border = BorderStroke(1.dp, FrGoldLight)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = FrGoldLight,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "$winStreak WIN STREAK!",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Tap anywhere to continue",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else if (settlement != null) {
                // BIG UNMISTAKABLE "LOSS" OVERLAY
                Surface(
                    modifier = Modifier
                        .widthIn(max = 340.dp)
                        .fillMaxWidth()
                        .testTag("fruit_big_loss_overlay"),
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF3A0A14),
                    border = BorderStroke(2.5.dp, Color(0xFFFB7185)),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF6B1022),
                                        Color(0xFF3B0914),
                                        Color(0xFF1F070A)
                                    )
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF9F1239),
                            border = BorderStroke(1.5.dp, Color(0xFFFDA4AF))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SentimentDissatisfied,
                                contentDescription = "Round Loss",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(32.dp)
                            )
                        }

                        Text(
                            text = "LOSS",
                            color = Color(0xFFFF6B81),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 3.sp,
                            textAlign = TextAlign.Center
                        )

                        // Exact Loss Amount + Confirmed Post-Cut Wallet Balance
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF28050D),
                            border = BorderStroke(1.2.dp, Color(0xFFFB7185).copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "-${FruitRollerEngine.formatCompactCoins(settlement.totalBetCoins)} COINS CUT",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Black
                                )
                                settlement.walletBalanceAfter?.let { balAfter ->
                                    Text(
                                        text = "Wallet Balance: ${FruitRollerEngine.formatCompactCoins(balAfter)} Coins",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Winning Fruit:",
                            color = Color(0xFFFDE68A),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            winningIds.forEach { fid ->
                                val slot = fruitMap[fid]
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    FruitVisualBadge(slot = slot, size = 42.dp)
                                    Text(
                                        text = slot?.name ?: fid,
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Better luck next round! Tap to dismiss",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecialModePill(mode: SpecialLuckMode) {
    val bg = if (mode == SpecialLuckMode.SUPER_LUCK) FrPurpleLuck else FrCyanLuck
    val label = if (mode == SpecialLuckMode.SUPER_LUCK) "SUPER LUCK • 3 WINNERS!" else "BIG LUCK • 2 WINNERS!"
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.2.dp, Color.White)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
        )
    }
}

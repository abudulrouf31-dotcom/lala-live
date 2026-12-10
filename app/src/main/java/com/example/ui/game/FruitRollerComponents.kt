package com.example.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.game.FruitRollerConfig
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitRollerRound
import com.example.data.game.FruitRollerTrackStop
import com.example.data.game.FruitRoundPhase
import com.example.data.game.FruitSlotConfig
import com.example.data.game.SpecialLuckMode
import com.example.data.game.SynchronizedRoundWindow
import com.example.data.game.TrackStopKind
import com.example.viewmodel.FruitBetPopEvent
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val FrBgDark = Color(0xFF1A0A04)
internal val FrBgWarm = Color(0xFF3E1907)
internal val FrGoldLight = Color(0xFFFFE588)
internal val FrGoldPrimary = Color(0xFFF5B727)
internal val FrGoldDark = Color(0xFFA96209)
internal val FrFeltDark = Color(0xFF0E472D)
internal val FrFeltMid = Color(0xFF165F3C)
internal val FrFeltBorder = Color(0xFF2B8054)
internal val FrCyanLuck = Color(0xFF14C2E8)
internal val FrPurpleLuck = Color(0xFFA229E8)
internal val FrCrimsonWin = Color(0xFFE11D48)

@Composable
fun FruitVisualBadge(
    slot: FruitSlotConfig?,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val accent = fruitAccentColor(slot?.id.orEmpty())
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.42f), Color(0xFF0A1F14).copy(alpha = 0.85f))
                )
            )
            .border(1.2.dp, accent.copy(alpha = 0.72f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!slot?.imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = slot?.imageUrl,
                contentDescription = slot?.name ?: "Fruit",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Text(
                text = slot?.emoji?.ifBlank { "\uD83C\uDF53" } ?: "\uD83C\uDF53",
                fontSize = (size.value * 0.56f).sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

fun fruitAccentColor(fruitId: String): Color = when (fruitId) {
    "bell" -> Color(0xFFFFCA28)
    "banana" -> Color(0xFFFFEB3B)
    "apple" -> Color(0xFFFF5252)
    "peach" -> Color(0xFFFFAB91)
    "clown" -> Color(0xFFE040FB)
    "watermelon" -> Color(0xFF4CAF50)
    "orange" -> Color(0xFFFF9800)
    "grapes" -> Color(0xFFAB47BC)
    else -> FrGoldPrimary
}

/**
 * Iconic Oval Gold-Trimmed Fruit Roller Turntable with:
 * - 24 perimeter stops (BIG LUCK at 0, SUPER LUCK at 12, 22 fruit stops)
 * - Chasing warm marquee bulbs along the metallic gold bezel
 * - Glowing crystal bubble pointer(s) supporting 1 / 2 / 3 simultaneous pointers
 * - Center countdown / status badge
 * - Inner 4x2 emerald casino felt grid with HIGH-VISIBILITY bet numbering, stacked chip pills,
 *   animated "+5K" floating chip popups, and glowing WIN wings!
 */
@Composable
fun FruitRollerTurntable(
    config: FruitRollerConfig,
    window: SynchronizedRoundWindow,
    activePointerIndices: List<Int>,
    winningFruitIds: List<String>,
    showWinOverlay: Boolean,
    specialModeBanner: SpecialLuckMode,
    focusedFruitId: String,
    userBetsByFruit: Map<String, Long>,
    tableBetsByFruit: Map<String, Long>,
    lastBetPopEvent: FruitBetPopEvent?,
    onFruitTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fruitMap = config.fruits.associateBy { it.id }
    val infiniteTransition = rememberInfiniteTransition(label = "turntable_lights")
    val bulbTick by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "bulb_tick"
    )
    val winPulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "win_pulse"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(362.dp),
        contentAlignment = Alignment.Center
    ) {
        val totalW = maxWidth
        val totalH = maxHeight
        val isAlternateBulb = bulbTick >= 1f

        // 1. Sculpted Gold Oval Rim + Dark Track + Chasing Marquee Bulbs
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val outerPad = 4.dp.toPx()
            val outerCorner = (h / 2f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(FrGoldLight, FrGoldPrimary, FrGoldDark, FrGoldPrimary, FrGoldLight)
                ),
                topLeft = Offset(outerPad, outerPad),
                size = Size(w - outerPad * 2f, h - outerPad * 2f),
                cornerRadius = CornerRadius(outerCorner, outerCorner)
            )
            val rimThickness = 10.dp.toPx()
            val trackLeft = outerPad + rimThickness
            val trackTop = outerPad + rimThickness
            val trackW = w - (trackLeft * 2f)
            val trackH = h - (trackTop * 2f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A1B12), Color(0xFF07130D), Color(0xFF0B1F14))
                ),
                topLeft = Offset(trackLeft, trackTop),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            val innerInset = 44.dp.toPx()
            val innerW = (w - innerInset * 2f).coerceAtLeast(80f)
            val innerH = (h - innerInset * 2f).coerceAtLeast(80f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFD8D0BA), Color(0xFF9E8D69), Color(0xFFD8D0BA))
                ),
                topLeft = Offset(innerInset, innerInset),
                size = Size(innerW, innerH),
                cornerRadius = CornerRadius(innerH / 2f, innerH / 2f),
                style = Stroke(width = 4.dp.toPx())
            )
            val bulbCount = 24
            val rx = (w / 2f) - outerPad - (rimThickness / 2f)
            val ry = (h / 2f) - outerPad - (rimThickness / 2f)
            for (i in 0 until bulbCount) {
                val pt = stadiumPoint(i, bulbCount, w / 2f, h / 2f, rx, ry)
                val lit = ((i % 2 == 0) == isAlternateBulb)
                drawCircle(
                    color = if (lit) Color(0xFFFFFDE7) else Color(0xFF8A5106),
                    radius = if (lit) 3.6.dp.toPx() else 2.5.dp.toPx(),
                    center = pt
                )
                if (lit) {
                    drawCircle(
                        color = FrGoldLight.copy(alpha = 0.45f),
                        radius = 6.5.dp.toPx(),
                        center = pt
                    )
                }
            }
        }

        // 2. 24 Perimeter Track Stops positioned smoothly along the stadium curve
        val trackRxDp = (totalW / 2f) - 29.dp
        val trackRyDp = (totalH / 2f) - 29.dp
        val centerXDp = totalW / 2f
        val centerYDp = totalH / 2f

        FruitRollerEngine.TRACK_STOPS.forEach { stop ->
            val isHighlighted = stop.index in activePointerIndices
            val pt = stadiumPointDp(
                index = stop.index,
                total = FruitRollerEngine.TRACK_SIZE,
                cx = centerXDp.value,
                cy = centerYDp.value,
                rx = trackRxDp.value,
                ry = trackRyDp.value
            )
            val stopWidth = if (stop.kind == TrackStopKind.FRUIT) 32.dp else 66.dp
            val stopHeight = if (stop.kind == TrackStopKind.FRUIT) 32.dp else 28.dp

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((pt.first - stopWidth.value / 2f).dp).roundToPx(),
                            y = ((pt.second - stopHeight.value / 2f).dp).roundToPx()
                        )
                    }
                    .size(width = stopWidth, height = stopHeight),
                contentAlignment = Alignment.Center
            ) {
                TrackStopNode(
                    stop = stop,
                    slot = fruitMap[stop.fruitId],
                    isPointerHere = isHighlighted,
                    pulseScale = if (isHighlighted) winPulse else 1f
                )
            }
        }

        // 3. Inner Emerald Casino Felt Arena + Top Countdown Pill + 4x2 Fruit Betting Grid
        val innerHorizontalPadding = 46.dp
        val innerVerticalPadding = 44.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = innerHorizontalPadding, vertical = innerVerticalPadding)
                .clip(RoundedCornerShape(46.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(FrFeltMid, FrFeltDark, Color(0xFF092D1D))
                    )
                )
                .border(2.dp, FrGoldPrimary.copy(alpha = 0.85f), RoundedCornerShape(46.dp))
        ) {
            val topRowSlots = config.fruits.filter { it.gridRow == 0 }.sortedBy { it.gridCol }.take(4)
            val bottomRowSlots = config.fruits.filter { it.gridRow == 1 }.sortedBy { it.gridCol }.take(4)
            val gridRows = if (topRowSlots.size == 4 && bottomRowSlots.size == 4) {
                listOf(topRowSlots, bottomRowSlots)
            } else {
                config.fruits.chunked(4)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 24.dp, bottom = 6.dp, start = 5.dp, end = 5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                gridRows.forEach { rowSlots ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        rowSlots.forEach { slot ->
                            val isWinner = showWinOverlay && slot.id in winningFruitIds
                            val isFocused = focusedFruitId == slot.id
                            val userBet = userBetsByFruit[slot.id] ?: 0L
                            val tableBet = tableBetsByFruit[slot.id] ?: 0L
                            val popForCell = if (lastBetPopEvent?.fruitId == slot.id) lastBetPopEvent else null

                            FruitBetCell(
                                slot = slot,
                                userBet = userBet,
                                tableBet = tableBet,
                                isFocused = isFocused,
                                isWinner = isWinner,
                                winPulse = winPulse,
                                betPopEvent = popForCell,
                                bettingOpen = window.phase == FruitRoundPhase.BETTING && config.bettingEnabled && !config.maintenanceMode,
                                onClick = { onFruitTap(slot.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            }

            // Top Center Synchronized Countdown / Phase Banner
            val timerBg = when {
                specialModeBanner == SpecialLuckMode.SUPER_LUCK -> FrPurpleLuck
                specialModeBanner == SpecialLuckMode.BIG_LUCK -> FrCyanLuck
                window.phase == FruitRoundPhase.BETTING && window.bettingSecondsRemaining <= 3 -> FrCrimsonWin
                window.phase == FruitRoundPhase.BETTING -> Color(0xFF9C4212)
                window.phase == FruitRoundPhase.SPINNING -> Color(0xFFB45309)
                else -> Color(0xFF15803D)
            }
            val timerText = when {
                specialModeBanner == SpecialLuckMode.SUPER_LUCK -> "SUPER LUCK x3"
                specialModeBanner == SpecialLuckMode.BIG_LUCK -> "BIG LUCK x2"
                window.phase == FruitRoundPhase.BETTING -> "00:%02d".format(window.bettingSecondsRemaining)
                window.phase == FruitRoundPhase.SPINNING -> "ROLLING..."
                else -> "WINNERS!"
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
                    .testTag("fruit_roller_countdown_pill"),
                color = timerBg,
                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp, topStart = 4.dp, topEnd = 4.dp),
                border = BorderStroke(1.dp, FrGoldLight)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = "Round Timer",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = timerText,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackStopNode(
    stop: FruitRollerTrackStop,
    slot: FruitSlotConfig?,
    isPointerHere: Boolean,
    pulseScale: Float
) {
    when (stop.kind) {
        TrackStopKind.BIG_LUCK -> {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(if (isPointerHere) pulseScale else 1f),
                shape = RoundedCornerShape(14.dp),
                color = FrCyanLuck,
                border = BorderStroke(
                    width = if (isPointerHere) 2.5.dp else 1.2.dp,
                    color = if (isPointerHere) Color.White else FrGoldLight
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "BIG\nLUCK",
                        color = Color.White,
                        fontSize = 8.5.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        TrackStopKind.SUPER_LUCK -> {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(if (isPointerHere) pulseScale else 1f),
                shape = RoundedCornerShape(14.dp),
                color = FrPurpleLuck,
                border = BorderStroke(
                    width = if (isPointerHere) 2.5.dp else 1.2.dp,
                    color = if (isPointerHere) Color.White else FrGoldLight
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Super\nLUCK",
                        color = Color.White,
                        fontSize = 8.5.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        TrackStopKind.FRUIT -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(if (isPointerHere) 1.22f else 1f),
                contentAlignment = Alignment.Center
            ) {
                FruitVisualBadge(slot = slot, size = 26.dp)
                if (isPointerHere) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.55f),
                                        FrCyanLuck.copy(alpha = 0.35f),
                                        FrGoldLight.copy(alpha = 0.25f)
                                    )
                                )
                            )
                            .border(2.2.dp, Color.White, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun FruitBetCell(
    slot: FruitSlotConfig,
    userBet: Long,
    tableBet: Long,
    isFocused: Boolean,
    isWinner: Boolean,
    winPulse: Float,
    betPopEvent: FruitBetPopEvent?,
    bettingOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPopAmount by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(betPopEvent?.nonce) {
        if (betPopEvent != null) {
            showPopAmount = betPopEvent.amount
            delay(850L)
            showPopAmount = null
        }
    }

    val multLabel = if (slot.usePercentReturn) {
        "${FruitRollerEngine.formatDecimal(slot.returnRatePercent)}%"
    } else {
        "x${FruitRollerEngine.formatDecimal(slot.payoutMultiplier)}"
    }
    val hasMyBet = userBet > 0L
    val cellBg = when {
        isWinner -> Brush.verticalGradient(listOf(Color(0xFF288950), Color(0xFF14532D)))
        hasMyBet -> Brush.verticalGradient(listOf(Color(0xFF257A4B), Color(0xFF124D2E)))
        isFocused -> Brush.verticalGradient(listOf(Color(0xFF1F6E44), Color(0xFF104429)))
        else -> Brush.verticalGradient(listOf(FrFeltMid.copy(alpha = 0.72f), FrFeltDark.copy(alpha = 0.92f)))
    }
    val borderColor = when {
        isWinner -> FrGoldLight
        hasMyBet -> FrGoldPrimary
        isFocused -> FrGoldPrimary.copy(alpha = 0.75f)
        else -> FrFeltBorder.copy(alpha = 0.55f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(cellBg)
            .border(
                width = if (isWinner) 2.4.dp else if (hasMyBet) 1.8.dp else if (isFocused) 1.2.dp else 0.8.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(enabled = slot.enabled, onClick = onClick)
            .testTag("fruit_cell_${slot.id}")
            .padding(horizontal = 3.dp, vertical = 3.dp)
    ) {
        // Multiplier badge top-right
        Text(
            text = multLabel,
            color = if (slot.payoutMultiplier >= 15.0) FrGoldLight else Color(0xFFFEF08A),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopEnd)
        )

        // Clean "BET" indicator dot top-left ONLY when user has an active bet in THIS round
        if (hasMyBet) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .testTag("fruit_cell_my_chip_${slot.id}"),
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFDC2626),
                border = BorderStroke(1.dp, FrGoldLight),
                shadowElevation = 2.dp
            ) {
                Text(
                    text = "MY",
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // Fruit visual centerpiece
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FruitVisualBadge(slot = slot, size = 32.dp)
            Text(
                text = slot.name,
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Crisp Single-Source Bottom Numbering Bar: Left = My Bet (Gold), Right = Table Total (Mint)
        // Resets cleanly to 0 / 0 at the start of every new round!
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    if (hasMyBet || tableBet > 0L) Color(0xD9061C11) else Color.Black.copy(alpha = 0.42f),
                    RoundedCornerShape(5.dp)
                )
                .border(
                    width = if (hasMyBet) 0.9.dp else 0.dp,
                    color = if (hasMyBet) FrGoldPrimary.copy(alpha = 0.78f) else Color.Transparent,
                    shape = RoundedCornerShape(5.dp)
                )
                .padding(horizontal = 3.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = FruitRollerEngine.formatCompactCoins(userBet),
                color = if (hasMyBet) FrGoldLight else Color.White.copy(alpha = 0.72f),
                fontSize = 10.sp,
                fontWeight = if (hasMyBet) FontWeight.Black else FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.testTag("fruit_cell_user_bet_${slot.id}")
            )
            Text(
                text = FruitRollerEngine.formatCompactCoins(tableBet),
                color = if (tableBet > 0L) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
                fontWeight = if (tableBet > 0L) FontWeight.ExtraBold else FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.testTag("fruit_cell_table_bet_${slot.id}")
            )
        }

        // Floating "+5K" / "+10K" Chip Pop Animation when tapped!
        AnimatedVisibility(
            visible = showPopAmount != null,
            enter = fadeIn(tween(120)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(260)) + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.Center)
        ) {
            showPopAmount?.let { amt ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = FrGoldPrimary,
                    border = BorderStroke(1.4.dp, Color.White),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = "+${FruitRollerEngine.formatCompactCoins(amt)}",
                        color = Color(0xFF280D04),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Animated Crown WIN Wings Sticker on winning cell!
        if (isWinner) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .scale(winPulse),
                shape = RoundedCornerShape(12.dp),
                color = FrCrimsonWin,
                border = BorderStroke(1.8.dp, FrGoldLight),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = "Winner",
                        tint = FrGoldLight,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "WIN",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        if (!bettingOpen && !isWinner && !hasMyBet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.14f))
            )
        }
    }
}

/**
 * Tactile casino poker chip button with dashed edge inlays and glowing selection halo.
 */
@Composable
fun PokerChipButton(
    amount: Long,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (outerColor, innerColor) = when {
        amount <= 100L -> Color(0xFF16A34A) to Color(0xFF14532D)
        amount <= 1_000L -> Color(0xFF2563EB) to Color(0xFF1E3A8A)
        amount <= 5_000L -> Color(0xFFDC2626) to Color(0xFF7F1D1D)
        amount <= 10_000L -> Color(0xFFD97706) to Color(0xFF78350F)
        else -> Color(0xFF9333EA) to Color(0xFF581C87)
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .scale(if (selected) 1.12f else 0.96f)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("fruit_chip_$amount"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            if (selected) {
                drawCircle(color = FrGoldLight.copy(alpha = 0.55f), radius = radius)
            }
            drawCircle(color = outerColor, radius = radius - 3.dp.toPx())
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = radius - 6.dp.toPx(),
                style = Stroke(
                    width = 3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            )
            drawCircle(color = innerColor, radius = radius - 10.dp.toPx())
            drawCircle(
                color = if (selected) FrGoldLight else Color.White.copy(alpha = 0.6f),
                radius = radius - 10.dp.toPx(),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
        Text(
            text = FruitRollerEngine.formatCompactCoins(amount),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

private fun stadiumPoint(
    index: Int,
    total: Int,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float
): Offset {
    val angle = -PI / 2.0 + (2.0 * PI * index.toDouble() / total.toDouble())
    val cosA = cos(angle).toFloat()
    val sinA = sin(angle).toFloat()
    val sx = kotlin.math.sign(cosA) * Math.pow(kotlin.math.abs(cosA).toDouble(), 0.78).toFloat()
    val sy = kotlin.math.sign(sinA) * Math.pow(kotlin.math.abs(sinA).toDouble(), 0.88).toFloat()
    return Offset(cx + rx * sx, cy + ry * sy)
}

private fun stadiumPointDp(
    index: Int,
    total: Int,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float
): Pair<Float, Float> {
    val angle = -PI / 2.0 + (2.0 * PI * index.toDouble() / total.toDouble())
    val cosA = cos(angle).toFloat()
    val sinA = sin(angle).toFloat()
    val sx = kotlin.math.sign(cosA) * Math.pow(kotlin.math.abs(cosA).toDouble(), 0.78).toFloat()
    val sy = kotlin.math.sign(sinA) * Math.pow(kotlin.math.abs(sinA).toDouble(), 0.88).toFloat()
    return (cx + rx * sx) to (cy + ry * sy)
}

/**
 * Full-width LIVE FRUIT PATTERN Strip rendered directly BELOW the Fruit Roller turntable.
 * Shows the complete chronological line of every landed fruit (Bell, Banana, Apple, Peach,
 * Watermelon, Orange, Grapes, Royal Wild + BIG/SUPER LUCK) with a glowing NEW badge on the
 * latest result, multiplier tags, and quick hit-frequency counters so players can read the live
 * pattern streak at a glance.
 */
@Composable
fun FruitRollerBottomPatternStrip(
    recentRounds: List<FruitRollerRound>,
    config: FruitRollerConfig,
    onOpenFullHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fruitMap = config.fruits.associateBy { it.id }
    val latestRound = recentRounds.firstOrNull()
    val latestLabel = latestRound?.winningFruitIds
        ?.mapNotNull { fid ->
            val slot = fruitMap[fid]
            if (slot != null) "${slot.emoji} ${shortFruitLabel(slot)}" else null
        }
        ?.joinToString(" + ")
        .orEmpty()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenFullHistory)
            .testTag("fruit_bottom_pattern_strip"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF14271E),
        border = BorderStroke(1.4.dp, FrGoldPrimary.copy(alpha = 0.78f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row: PATTERN title + Latest Landed Fruit summary + Tap for Full History
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = FrGoldPrimary
                    ) {
                        Text(
                            text = "PATTERN",
                            color = Color(0xFF280D04),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = if (latestLabel.isNotBlank()) "Last Hit: $latestLabel" else "Waiting for first spin...",
                        color = FrGoldLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${recentRounds.size} Rounds >",
                    color = Color(0xFF6EE7B7),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Full Horizontal Chronological Fruit Pattern Line (Latest on Left)
            if (recentRounds.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Every landed fruit (Bell, Banana, Apple, Peach...) builds the live pattern line here",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    recentRounds.take(20).forEachIndexed { idx, round ->
                        val isNewest = idx == 0
                        val mode = round.parsedSpecialMode
                        val borderCol = when {
                            isNewest -> FrGoldLight
                            mode == SpecialLuckMode.SUPER_LUCK -> FrPurpleLuck
                            mode == SpecialLuckMode.BIG_LUCK -> FrCyanLuck
                            else -> FrFeltBorder.copy(alpha = 0.7f)
                        }
                        val tileBg = when {
                            isNewest -> Color(0xFF3A1A06)
                            mode == SpecialLuckMode.SUPER_LUCK -> Color(0xFF2D1044)
                            mode == SpecialLuckMode.BIG_LUCK -> Color(0xFF0B2F42)
                            else -> Color(0xFF0A1D14)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tileBg,
                            border = BorderStroke(if (isNewest) 1.6.dp else 1.dp, borderCol)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (isNewest) {
                                        Text(
                                            text = "NEW",
                                            color = Color(0xFF280D04),
                                            fontSize = 7.5.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(FrGoldLight)
                                                .padding(horizontal = 3.dp, vertical = 0.5.dp)
                                        )
                                    }
                                    if (mode != SpecialLuckMode.NONE) {
                                        Text(
                                            text = if (mode == SpecialLuckMode.SUPER_LUCK) "x3" else "x2",
                                            color = Color.White,
                                            fontSize = 7.5.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (mode == SpecialLuckMode.SUPER_LUCK) FrPurpleLuck else FrCyanLuck)
                                                .padding(horizontal = 3.dp, vertical = 0.5.dp)
                                        )
                                    } else if (!isNewest) {
                                        Text(
                                            text = "#${round.roundNumber % 1000}",
                                            color = Color.White.copy(alpha = 0.55f),
                                            fontSize = 7.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    round.winningFruitIds.forEach { fid ->
                                        FruitVisualBadge(slot = fruitMap[fid], size = 24.dp)
                                    }
                                }

                                val primarySlot = fruitMap[round.winningFruitIds.firstOrNull().orEmpty()]
                                val nameTag = if (round.winningFruitIds.size > 1) {
                                    "${round.winningFruitIds.size} Hits"
                                } else {
                                    shortFruitLabel(primarySlot)
                                }
                                val mult = primarySlot?.let { FruitRollerEngine.effectiveMultiplier(it) } ?: 4.0
                                Text(
                                    text = "$nameTag x${FruitRollerEngine.formatDecimal(mult)}",
                                    color = if (isNewest) FrGoldLight else Color.White.copy(alpha = 0.85f),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Quick Pattern Frequency Bar across last 20 rounds (shows count per fruit)
                val counts = remember(recentRounds, config.fruits) {
                    val map = linkedMapOf<String, Int>()
                    config.fruits.forEach { map[it.id] = 0 }
                    recentRounds.take(20).forEach { r ->
                        r.winningFruitIds.forEach { fid ->
                            if (fid in map) map[fid] = (map[fid] ?: 0) + 1
                        }
                    }
                    map
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    config.fruits.forEach { slot ->
                        val c = counts[slot.id] ?: 0
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (c > 0) Color(0xFF0B2D1E) else Color.Black.copy(alpha = 0.25f),
                            border = BorderStroke(0.8.dp, if (c >= 3) FrGoldPrimary else Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(text = slot.emoji, fontSize = 10.sp)
                                Text(
                                    text = "$c",
                                    color = if (c >= 3) FrGoldLight else Color.White.copy(alpha = 0.8f),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun shortFruitLabel(slot: FruitSlotConfig?): String {
    if (slot == null) return "Fruit"
    return when (slot.id) {
        "bell" -> "Bell"
        "banana" -> "Banana"
        "apple" -> "Apple"
        "peach" -> "Peach"
        "clown" -> "Wild"
        "watermelon" -> "Melon"
        "orange" -> "Orange"
        "grapes" -> "Grapes"
        else -> slot.name.take(7)
    }
}

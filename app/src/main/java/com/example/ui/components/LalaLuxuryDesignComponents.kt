package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified Royal Luxury Design Tokens for LALA LIVE.
 * Combines Royal Violet, Electric Magenta, Champion Gold, Cosmic Stage Deep,
 * and Luminous Lavender Pearl surfaces for a cohesive, ultra-polished experience.
 */
object LalaLuxuryColors {
    val RoyalDeep = Color(0xFF26065C)
    val RoyalPurple = Color(0xFF5D13E8)
    val ElectricViolet = Color(0xFF8B2CF5)
    val NeonMagenta = Color(0xFFD91BFF)
    val HotPink = Color(0xFFFF2E93)
    val OrchidGlow = Color(0xFFF0A6FF)

    val GoldBright = Color(0xFFFFE78F)
    val GoldChampion = Color(0xFFFFC83D)
    val GoldRich = Color(0xFFE6910A)
    val GoldDeep = Color(0xFF9A5700)

    val LavenderCanvas = Color(0xFFF6F0FF)
    val LavenderCanvasBottom = Color(0xFFFAF6FF)
    val PearlSurface = Color(0xFFFFFFFF)
    val PearlLavenderTint = Color(0xFFFAF5FF)
    val LavenderBorder = Color(0xFFE7D8FF)
    val LavenderBorderStrong = Color(0xFFD2B4FF)

    val InkPrimary = Color(0xFF1A0E33)
    val InkSecondary = Color(0xFF5B4A80)
    val InkMuted = Color(0xFF8F7EB3)

    val StageAbyss = Color(0xFF0E0424)
    val StageMid = Color(0xFF240954)
    val StageGlow = Color(0xFF4C119C)
    val StageGlass = Color(0xB8180838)

    val HeaderGradient = listOf(Color(0xFF2D076E), Color(0xFF6B14EC), Color(0xFFD41FFF))
    val MagentaVioletGradient = listOf(Color(0xFF831CF7), Color(0xFFE01FFF), Color(0xFFFF2E93))
    val GoldGradient = listOf(Color(0xFFFFE58A), Color(0xFFFFC131), Color(0xFFE0870B))
    val LavenderPageBrush = Brush.verticalGradient(
        listOf(Color(0xFFF4EAFF), Color(0xFFF8F3FF), Color(0xFFFDFBFF))
    )
}

/**
 * Bespoke golden royal crown drawn cleanly on Canvas with warm metallic bevel & jewels.
 */
@Composable
fun LalaCrownArtwork(
    modifier: Modifier = Modifier,
    primaryGold: Color = LalaLuxuryColors.GoldChampion,
    highlightGold: Color = LalaLuxuryColors.GoldBright,
    deepGold: Color = LalaLuxuryColors.GoldRich
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val crownPath = Path().apply {
            moveTo(w * 0.10f, h * 0.80f)
            lineTo(w * 0.04f, h * 0.30f)
            lineTo(w * 0.30f, h * 0.54f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.70f, h * 0.54f)
            lineTo(w * 0.96f, h * 0.30f)
            lineTo(w * 0.90f, h * 0.80f)
            close()
        }
        drawPath(
            path = crownPath,
            brush = Brush.verticalGradient(
                listOf(highlightGold, primaryGold, deepGold)
            )
        )
        drawPath(
            path = crownPath,
            color = Color(0xFFFFF5C7).copy(alpha = 0.75f),
            style = Stroke(width = (w * 0.035f).coerceAtLeast(1f), join = StrokeJoin.Round)
        )
        // Crown base band
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(deepGold, highlightGold, deepGold)),
            topLeft = Offset(w * 0.09f, h * 0.76f),
            size = Size(w * 0.82f, h * 0.17f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.08f, h * 0.08f)
        )
        // Crown pearls on tips
        val pearlR = (w * 0.065f).coerceAtLeast(1.8f)
        drawCircle(highlightGold, radius = pearlR, center = Offset(w * 0.05f, h * 0.27f))
        drawCircle(highlightGold, radius = pearlR * 1.15f, center = Offset(w * 0.50f, h * 0.11f))
        drawCircle(highlightGold, radius = pearlR, center = Offset(w * 0.95f, h * 0.27f))
        // Center jewel
        drawCircle(Color(0xFFFF2E93), radius = pearlR * 0.85f, center = Offset(w * 0.50f, h * 0.62f))
    }
}

/**
 * Signature LALA crowned golden-ring emblem used in headers & stage screens.
 */
@Composable
fun LalaCrownedLogoMark(
    modifier: Modifier = Modifier,
    showLiveRibbon: Boolean = false,
    compact: Boolean = false
) {
    val logoWidth = if (compact) 86.dp else 108.dp
    val logoHeight = if (compact) 38.dp else 48.dp

    Box(
        modifier = modifier.wrapContentSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(logoWidth)
                .height(if (showLiveRibbon) logoHeight + 12.dp else logoHeight),
            contentAlignment = Alignment.Center
        ) {
            // Golden orbiting elliptical ring & radial halo
            Canvas(
                modifier = Modifier
                    .width(logoWidth)
                    .height(logoHeight)
                    .align(Alignment.TopCenter)
                    .padding(top = 5.dp)
            ) {
                if (size.width <= 1f || size.height <= 1f) return@Canvas
                val strokeW = if (compact) 2.2.dp.toPx() else 2.8.dp.toPx()
                val glowRadius = (size.maxDimension * 0.62f).coerceAtLeast(1f)
                // Ambient magenta-gold inner glow
                drawOval(
                    brush = Brush.radialGradient(
                        listOf(
                            Color(0xAA4D0CA8),
                            Color(0x66220554),
                            Color.Transparent
                        ),
                        center = center,
                        radius = glowRadius
                    ),
                    topLeft = Offset(size.width * 0.04f, size.height * 0.08f),
                    size = Size(size.width * 0.92f, size.height * 0.84f)
                )
                // Metallic gold oval ring
                drawOval(
                    brush = Brush.linearGradient(
                        listOf(
                            Color(0xFFFFF2AD),
                            Color(0xFFFFC83D),
                            Color(0xFFE07D0B),
                            Color(0xFFFFE78F)
                        )
                    ),
                    topLeft = Offset(size.width * 0.04f, size.height * 0.12f),
                    size = Size(size.width * 0.92f, size.height * 0.78f),
                    style = Stroke(width = strokeW)
                )
            }

            // Crown resting on upper-left of the gold ring
            LalaCrownArtwork(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = if (compact) 2.dp else 4.dp, y = (-2).dp)
                    .size(if (compact) 20.dp else 25.dp)
                    .graphicsLayer { rotationZ = -18f }
            )

            // Crisp italic-bold "LaLa" lettering
            Text(
                text = "LaLa",
                color = Color.White,
                fontSize = if (compact) 19.sp else 23.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                letterSpacing = (-0.5).sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (compact) 8.dp else 10.dp)
            )

            if (showLiveRibbon) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    border = BorderStroke(0.9.dp, Color(0xFFFFF3B0)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(LalaLuxuryColors.GoldGradient))
                ) {
                    Text(
                        text = "LIVE",
                        color = Color(0xFF2A095C),
                        fontSize = if (compact) 9.sp else 10.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.5.dp)
                    )
                }
            }
        }
    }
}

/**
 * Signature Royal Purple → Electric Magenta cosmic wave top header shared across
 * Explore/Live, Party, Moments, Message, and Me screens.
 */
@Composable
fun LalaRoyalWaveHeader(
    modifier: Modifier = Modifier,
    bottomCornerRadius: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shimmerAnim = rememberInfiniteTransition(label = "royal_header_shimmer")
    val wavePhase by shimmerAnim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_phase"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = bottomCornerRadius, bottomEnd = bottomCornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF280668),
                        Color(0xFF6314EB),
                        Color(0xFFB81BF7),
                        Color(0xFFE024CC)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(980f, 340f)
                )
            )
    ) {
        // Flowing silk energy waves & subtle twinkling stars
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val shift = (wavePhase - 0.5f) * w * 0.08f
            val highlightRadius = (w * 0.56f).coerceAtLeast(1f)

            // Glowing radial highlight top-center
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x66FF55E0),
                        Color(0x289B3BFF),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.52f + shift, h * 0.18f),
                    radius = highlightRadius
                ),
                radius = highlightRadius,
                center = Offset(w * 0.52f + shift, h * 0.18f)
            )

            // Flowing magenta-orchid ribbon 1
            val wave1 = Path().apply {
                moveTo(-w * 0.05f, h * 0.84f)
                cubicTo(
                    w * 0.28f + shift, h * 0.42f,
                    w * 0.65f - shift, h * 1.05f,
                    w * 1.08f, h * 0.46f
                )
            }
            drawPath(
                path = wave1,
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        Color(0x88FF7CF5),
                        Color(0xAAFFFFFF),
                        Color(0x66FFD15C),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Secondary lower silk highlight ribbon
            val wave2 = Path().apply {
                moveTo(-w * 0.05f, h * 0.96f)
                cubicTo(
                    w * 0.35f - shift, h * 0.66f,
                    w * 0.72f + shift, h * 1.12f,
                    w * 1.06f, h * 0.72f
                )
            }
            drawPath(
                path = wave2,
                brush = Brush.horizontalGradient(
                    listOf(
                        Color(0x44FFD15C),
                        Color(0x66F3A8FF),
                        Color(0x33FFFFFF)
                    )
                ),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Crisp 4-point decorative star sparkles
            drawFourPointStar(Offset(w * 0.16f, h * 0.32f), 5.dp.toPx(), Color.White.copy(alpha = 0.65f))
            drawFourPointStar(Offset(w * 0.44f, h * 0.24f), 3.5.dp.toPx(), LalaLuxuryColors.GoldBright.copy(alpha = 0.75f))
            drawFourPointStar(Offset(w * 0.72f, h * 0.34f), 4.5.dp.toPx(), Color.White.copy(alpha = 0.55f))
            drawFourPointStar(Offset(w * 0.91f, h * 0.26f), 3.dp.toPx(), LalaLuxuryColors.GoldBright.copy(alpha = 0.65f))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            content()
        }
    }
}

internal fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}

/**
 * Tactile dark-violet/frosted circular icon button with luminous border and 48.dp touch area.
 */
@Composable
fun LalaGlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(0x4A18053B),
    borderColor: Color = Color.White.copy(alpha = 0.34f),
    iconTint: Color = Color.White,
    circleSize: Dp = 36.dp,
    iconSize: Dp = 20.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "glass_icon_scale"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Radiant metallic gold trophy icon button for Ranking entry points.
 */
@Composable
fun LalaGoldTrophyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "gold_trophy_scale"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { contentDescription = "Rankings" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .shadow(6.dp, CircleShape, ambientColor = LalaLuxuryColors.GoldChampion, spotColor = LalaLuxuryColors.GoldChampion)
                .clip(CircleShape)
                .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient))
                .border(1.2.dp, Color(0xFFFFF6C7), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = Color(0xFF4A2200),
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * Glossy gradient pill CTA button with luminous rim & tactile spring scale.
 */
@Composable
fun LalaRoyalGradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gradient: List<Color> = LalaLuxuryColors.MagentaVioletGradient,
    borderColor: Color = Color(0xAAFFE6A3),
    leadingIcon: ImageVector? = null,
    height: Dp = 44.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "royal_pill_scale"
    )

    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 2.dp else 8.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = gradient.last(),
                spotColor = gradient.first()
            )
            .clip(RoundedCornerShape(999.dp))
            .background(
                Brush.horizontalGradient(
                    if (enabled) gradient else listOf(Color(0xFF6B5E82), Color(0xFF554A6A))
                )
            )
            .border(1.1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                color = Color.White,
                fontSize = fontSize,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Deep cosmic royal-purple concert stage backdrop with radial spotlights,
 * light rays, stars, and glowing golden stage platform horizon.
 */
@Composable
fun LalaCosmicStageBackdrop(
    modifier: Modifier = Modifier,
    baseColors: List<Color> = listOf(Color(0xFF1F074D), Color(0xFF340B75), Color(0xFF150436))
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(baseColors))
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val rTop = (w * 0.72f).coerceAtLeast(1f)
        val rMid = (w * 0.58f).coerceAtLeast(1f)
        val rStage = (w * 0.65f).coerceAtLeast(1f)

        // Top twin magenta & violet stage spotlights
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x75D91BFF), Color(0x228B2CF5), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.08f),
                radius = rTop
            ),
            radius = rTop,
            center = Offset(w * 0.5f, h * 0.08f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x4AFFD15C), Color(0x18B5179E), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.52f),
                radius = rMid
            ),
            radius = rMid,
            center = Offset(w * 0.5f, h * 0.52f)
        )

        // Diagonal stage light beams
        val beamLeft = Path().apply {
            moveTo(w * 0.08f, 0f)
            lineTo(w * 0.24f, 0f)
            lineTo(w * 0.55f, h * 0.75f)
            lineTo(w * 0.30f, h * 0.75f)
            close()
        }
        drawPath(
            beamLeft,
            brush = Brush.verticalGradient(listOf(Color(0x28F3A8FF), Color.Transparent))
        )
        val beamRight = Path().apply {
            moveTo(w * 0.76f, 0f)
            lineTo(w * 0.92f, 0f)
            lineTo(w * 0.70f, h * 0.75f)
            lineTo(w * 0.45f, h * 0.75f)
            close()
        }
        drawPath(
            beamRight,
            brush = Brush.verticalGradient(listOf(Color(0x28FF72E0), Color.Transparent))
        )

        // Glowing elliptic concert stage ring near bottom
        drawOval(
            brush = Brush.radialGradient(
                listOf(Color(0x55FF3EC8), Color(0x337B1BF5), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.87f),
                radius = rStage
            ),
            topLeft = Offset(w * 0.04f, h * 0.77f),
            size = Size(w * 0.92f, h * 0.20f)
        )
        drawOval(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Color(0xAAFFE28A), Color(0xAAFF7CF5), Color.Transparent)
            ),
            topLeft = Offset(w * 0.12f, h * 0.81f),
            size = Size(w * 0.76f, h * 0.075f),
            style = Stroke(width = 1.6.dp.toPx())
        )

        // Subtle starfield sparkles
        val starCoords = listOf(
            0.12f to 0.14f, 0.86f to 0.16f, 0.22f to 0.36f,
            0.78f to 0.32f, 0.15f to 0.64f, 0.88f to 0.62f,
            0.34f to 0.22f, 0.68f to 0.20f
        )
        starCoords.forEachIndexed { idx, (rx, ry) ->
            drawFourPointStar(
                center = Offset(w * rx, h * ry),
                radius = (if (idx % 2 == 0) 4.dp else 2.8.dp).toPx(),
                color = if (idx % 3 == 0) LalaLuxuryColors.GoldBright.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.45f)
            )
        }
    }
}

/**
 * Decorative royal-purple and gold crowned wave footer ribbon for profile & stage polish.
 */
@Composable
fun LalaLuxuryFooterWave(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseWave = Path().apply {
                moveTo(0f, h * 0.38f)
                cubicTo(w * 0.28f, h * 0.05f, w * 0.72f, h * 0.82f, w, h * 0.26f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = baseWave,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF5312D8), Color(0xFFA91EF6), Color(0xFF5E14DE))
                )
            )
            val goldRibbon = Path().apply {
                moveTo(0f, h * 0.42f)
                cubicTo(w * 0.28f, h * 0.08f, w * 0.72f, h * 0.84f, w, h * 0.28f)
            }
            drawPath(
                path = goldRibbon,
                brush = Brush.horizontalGradient(
                    listOf(Color(0x55FFD15C), Color(0xFFFFE58A), Color(0x55FFD15C))
                ),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        LalaCrownArtwork(
            modifier = Modifier
                .size(30.dp)
                .offset(y = (-4).dp)
        )
    }
}

/**
 * Unified 5-tab Royal Purple → Electric Magenta glowing Bottom Navigation Bar.
 * Preserves ALL 5 MainTabs (`Live`, `Party`, `Moments`, `Message`, `Me`) with exact testTags
 * while giving the center tab an elevated luminous circular emblem matching the luxury reference.
 */
data class LalaNavTabSpec(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
    val isCenterFeatured: Boolean = false
)

@Composable
fun LalaRoyalBottomNavBar(
    tabs: List<LalaNavTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
    ) {
        // Main glowing Royal Purple → Electric Magenta dock surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    ambientColor = Color(0xFF7B19F0),
                    spotColor = Color(0xFFD91BFF)
                )
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF3E0B9E),
                            Color(0xFF7819F2),
                            Color(0xFFA91DF7),
                            Color(0xFF6B15E8)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color(0x66F3B4FF),
                            Color(0xCCFFE9A3),
                            Color(0x66F3B4FF)
                        )
                    ),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        targetValue = if (pressed) 0.90f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "nav_scale_$idx"
                    )

                    if (tab.isCenterFeatured) {
                        // Reserve center slot space; floating button draws over it cleanly
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onSelect(idx) }
                                )
                                .testTag("nav_tab_${tab.key}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(if (selected) 24.dp else 22.dp)
                                )
                                if (tab.badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 10.dp, y = (-5).dp)
                                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF2B56))
                                            .border(1.dp, Color.White, CircleShape)
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (tab.badgeCount > 99) "99+" else "${tab.badgeCount}",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 10.sp
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.76f),
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 20.dp else 0.dp)
                                    .height(2.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) LalaLuxuryColors.GoldChampion else Color.Transparent
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Elevated glowing center circular button for the middle tab (Moments)
        val centerIdx = tabs.indexOfFirst { it.isCenterFeatured }
        if (centerIdx >= 0) {
            val centerTab = tabs[centerIdx]
            val selected = selectedIndex == centerIdx
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.90f else if (selected) 1.05f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "center_nav_scale"
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .navigationBarsPadding()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onSelect(centerIdx) }
                    )
                    .testTag("nav_tab_${centerTab.key}")
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .drawBehind {
                            val glowRadius = size.maxDimension * 0.72f
                            if (glowRadius <= 1f) return@drawBehind
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Color(0x99F06BFF),
                                        Color(0x448B2CF5),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = glowRadius
                                ),
                                radius = glowRadius
                            )
                        }
                        .shadow(10.dp, CircleShape, ambientColor = Color(0xFFD91BFF), spotColor = Color(0xFF7B19F0))
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (selected) {
                                    listOf(Color(0xFFFF2E93), Color(0xFFB31DFF), Color(0xFF6B15F2))
                                } else {
                                    listOf(Color(0xFF8B2CF5), Color(0xFF5D13E8))
                                }
                            )
                        )
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(
                                if (selected) listOf(Color(0xFFFFF2B0), Color(0xFFFFC83D), Color(0xFFFF96E8))
                                else listOf(Color.White.copy(alpha = 0.85f), Color(0xCCB98CFF))
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selected) centerTab.icon else Icons.Default.Videocam,
                        contentDescription = centerTab.label,
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Text(
                    text = centerTab.label,
                    color = if (selected) LalaLuxuryColors.GoldBright else Color.White.copy(alpha = 0.88f),
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

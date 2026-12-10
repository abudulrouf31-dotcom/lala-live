package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.LalaAsyncImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val AgencyPeriwinkleTop = Color(0xFF7B77FF)
internal val AgencyLavenderMid = Color(0xFFA9A7FF)
internal val AgencySoftBg = Color(0xFFD5D4FF)
internal val AgencyCardFrameBlue = Color(0xFF6B67F7)
internal val AgencyRibbonCream = Color(0xFFFFF1D6)
internal val AgencyMethodAmber = Color(0xFFEF8E1D)
internal val AgencyInkDark = Color(0xFF222436)
internal val AgencyInkSecondary = Color(0xFF5A607A)
internal val AgencyIndigoTitle = Color(0xFF5452D6)
internal val AgencyVioletCtaStart = Color(0xFF6C66FF)
internal val AgencyVioletCtaEnd = Color(0xFF936BFF)
internal val AgencyDisabledCta = Color(0xFFC7C4FF)

/**
 * Maps country names or ISO-2 codes to crisp flag emojis for agency cards & previews.
 */
internal fun countryFlagForName(country: String?): String {
    val c = country?.trim().orEmpty().lowercase()
    return when {
        c.contains("pakistan") || c == "pk" -> "\uD83C\uDDF5\uD83C\uDDF0"
        c.contains("india") || c == "in" -> "\uD83C\uDDEE\uD83C\uDDF3"
        c.contains("bangladesh") || c == "bd" -> "\uD83C\uDDE7\uD83C\uDDE9"
        c.contains("united states") || c.contains("usa") || c == "us" -> "\uD83C\uDDFA\uD83C\uDDF8"
        c.contains("united kingdom") || c.contains("uk") || c == "gb" -> "\uD83C\uDDEC\uD83C\uDDE7"
        c.contains("emirates") || c.contains("uae") || c == "ae" -> "\uD83C\uDDE6\uD83C\uDDEA"
        c.contains("saudi") || c == "sa" -> "\uD83C\uDDF8\uD83C\uDDE6"
        c.contains("philippines") || c == "ph" -> "\uD83C\uDDF5\uD83C\uDDED"
        c.contains("indonesia") || c == "id" -> "\uD83C\uDDEE\uD83C\uDDE9"
        c.contains("turkey") || c == "tr" -> "\uD83C\uDDF9\uD83C\uDDF7"
        c.contains("egypt") || c == "eg" -> "\uD83C\uDDEA\uD83C\uDDEC"
        c.contains("nepal") || c == "np" -> "\uD83C\uDDF3\uD83C\uDDF5"
        c.contains("malaysia") || c == "my" -> "\uD83C\uDDF2\uD83C\uDDFE"
        c.contains("brazil") || c == "br" -> "\uD83C\uDDE7\uD83C\uDDF7"
        c.contains("canada") || c == "ca" -> "\uD83C\uDDE8\uD83C\uDDE6"
        else -> "\uD83C\uDF10"
    }
}

/**
 * Celebratory "Choose Method 1 or Method 2" pastel-indigo hero header with clean vector gift exchange artwork.
 */
@Composable
internal fun MyAgencyHeroBanner(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(
                Brush.verticalGradient(
                    listOf(AgencyPeriwinkleTop, AgencyLavenderMid, AgencySoftBg)
                )
            )
    ) {
        // Ambient soft glowing spheres & stylized handshake gift illustration
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft translucent ambient orbs
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = w * 0.24f,
                center = Offset(w * 0.12f, h * 0.12f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = w * 0.18f,
                center = Offset(w * 0.15f, h * 0.92f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = w * 0.17f,
                center = Offset(w * 0.90f, h * 0.90f)
            )

            // Floating gold micro-coins
            drawCircle(color = Color(0xFFFFD84D), radius = 5.dp.toPx(), center = Offset(w * 0.78f, h * 0.11f))
            drawCircle(color = Color(0xFFFFE26A), radius = 6.dp.toPx(), center = Offset(w * 0.87f, h * 0.56f))

            // Left sleeve (bright cyan-blue) + pastel hand handing gift box
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF00B4FF), Color(0xFF39D2FF)),
                    startX = 0f,
                    endX = w * 0.24f
                ),
                topLeft = Offset(-12f, h * 0.58f),
                size = Size(w * 0.23f, h * 0.22f),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            // White cuff on left sleeve
            drawRoundRect(
                color = Color(0xFFF6F6FF),
                topLeft = Offset(w * 0.19f, h * 0.59f),
                size = Size(w * 0.055f, h * 0.20f),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )
            // Left pastel hand
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFFFD8F0), Color(0xFFF3B8E8))),
                topLeft = Offset(w * 0.23f, h * 0.59f),
                size = Size(w * 0.25f, h * 0.18f),
                cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
            )

            // Right sleeve (warm golden-amber) + pastel receiving hand
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFFF3BA44), Color(0xFFE09722)),
                    startX = w * 0.72f,
                    endX = w
                ),
                topLeft = Offset(w * 0.74f, h * 0.66f),
                size = Size(w * 0.29f, h * 0.21f),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            // White cuff on right sleeve
            drawRoundRect(
                color = Color(0xFFF6F6FF),
                topLeft = Offset(w * 0.70f, h * 0.69f),
                size = Size(w * 0.055f, h * 0.19f),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )
            // Right pastel hand
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFF6C2EE), Color(0xFFFFDEF4))),
                topLeft = Offset(w * 0.48f, h * 0.75f),
                size = Size(w * 0.25f, h * 0.15f),
                cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx())
            )

            // Cute golden gift box with cyan ribbon between hands
            val giftLeft = w * 0.415f
            val giftTop = h * 0.67f
            val giftW = 32.dp.toPx()
            val giftH = 26.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFFFD17B), Color(0xFFE5A446))),
                topLeft = Offset(giftLeft, giftTop),
                size = Size(giftW, giftH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawRect(
                color = Color(0xFF1CC6FF),
                topLeft = Offset(giftLeft + giftW * 0.40f, giftTop),
                size = Size(giftW * 0.20f, giftH)
            )
            drawRect(
                color = Color(0xFF1CC6FF),
                topLeft = Offset(giftLeft, giftTop + giftH * 0.36f),
                size = Size(giftW, giftH * 0.22f)
            )

            // Floating crimson heart
            val hx = w * 0.56f
            val hy = h * 0.55f
            val hs = 11.dp.toPx()
            val heartPath = Path().apply {
                moveTo(hx, hy + hs * 0.85f)
                cubicTo(hx - hs * 1.2f, hy + hs * 0.1f, hx - hs * 0.9f, hy - hs * 0.9f, hx, hy - hs * 0.25f)
                cubicTo(hx + hs * 0.9f, hy - hs * 0.9f, hx + hs * 1.2f, hy + hs * 0.1f, hx, hy + hs * 0.85f)
                close()
            }
            drawPath(heartPath, brush = Brush.linearGradient(listOf(Color(0xFFFF4D67), Color(0xFFD91E36))))

            // Floating golden smiley coin
            val sx = w * 0.64f
            val sy = h * 0.65f
            val sr = 16.dp.toPx()
            drawCircle(
                brush = Brush.linearGradient(listOf(Color(0xFFFFDF6B), Color(0xFFF3A735))),
                radius = sr,
                center = Offset(sx, sy)
            )
            drawCircle(color = Color(0xFFC26C10), radius = 2.dp.toPx(), center = Offset(sx - sr * 0.30f, sy - sr * 0.18f))
            drawCircle(color = Color(0xFFC26C10), radius = 2.dp.toPx(), center = Offset(sx + sr * 0.30f, sy - sr * 0.18f))
            drawArc(
                color = Color(0xFFC26C10),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(sx - sr * 0.45f, sy - sr * 0.15f),
                size = Size(sr * 0.90f, sr * 0.65f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Choose",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    shadow = Shadow(
                        color = Color(0x553B2FA8),
                        offset = Offset(0f, 3f),
                        blurRadius = 8f
                    )
                )
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color(0xFFFFE53B), fontWeight = FontWeight.Black)) {
                        append("Method 1 ")
                    }
                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Black)) {
                        append("or ")
                    }
                    withStyle(SpanStyle(color = Color(0xFFFFE53B), fontWeight = FontWeight.Black)) {
                        append("Method 2")
                    }
                },
                style = TextStyle(
                    fontSize = 27.sp,
                    fontStyle = FontStyle.Italic,
                    shadow = Shadow(
                        color = Color(0x553B2FA8),
                        offset = Offset(0f, 3f),
                        blurRadius = 8f
                    )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Exact reference-matched Scalloped Notebook Card with royal-indigo border,
 * scalloped top notches, warm cream "Method 1 / Method 2" ribbon & pointer notch, and crisp white card body.
 */
@Composable
internal fun ScallopedNotebookCard(
    methodTitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AgencyCardFrameBlue)
            .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 12.dp)
    ) {
        // White paper card inside the indigo notebook frame
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Warm cream header ribbon with centered Method label & subtle bottom pointer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(AgencyRibbonCream),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = methodTitle,
                        color = AgencyMethodAmber,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp
                    )
                }
                // Small downward triangle pointer under ribbon
                Canvas(
                    modifier = Modifier
                        .width(18.dp)
                        .height(7.dp)
                ) {
                    val p = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width / 2f, size.height)
                        close()
                    }
                    drawPath(p, color = AgencyRibbonCream)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }

        // Scalloped notebook binding holes & notches overlapping top edge of white card
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-18).dp)
        ) {
            val w = size.width
            // Corner white punch circles
            drawCircle(color = Color(0xFFE7E6FF), radius = 6.dp.toPx(), center = Offset(14.dp.toPx(), 10.dp.toPx()))
            drawCircle(color = Color(0xFFE7E6FF), radius = 6.dp.toPx(), center = Offset(w - 14.dp.toPx(), 10.dp.toPx()))

            // Smooth scalloped blue semicircles biting into the top of the cream ribbon
            val scallopCount = 10
            val startX = 24.dp.toPx()
            val usableW = (w - startX * 2).coerceAtLeast(60f)
            val step = usableW / (scallopCount - 1)
            val r = 6.5.dp.toPx()
            for (i in 0 until scallopCount) {
                drawCircle(
                    color = AgencyCardFrameBlue,
                    radius = r,
                    center = Offset(startX + i * step, 21.dp.toPx())
                )
            }
        }
    }
}

/**
 * Translucent lavender Note Card matching Screenshot 2.
 */
@Composable
internal fun MyAgencyNoteCard(
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.width(38.dp).height(10.dp)) {
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF8B8EA8))),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width - 7.dp.toPx(), size.height / 2f),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    val cx = size.width - 4.dp.toPx()
                    val cy = size.height / 2f
                    val d = 3.5.dp.toPx()
                    val diamond = Path().apply {
                        moveTo(cx, cy - d)
                        lineTo(cx + d, cy)
                        lineTo(cx, cy + d)
                        lineTo(cx - d, cy)
                        close()
                    }
                    drawPath(diamond, color = Color(0xFF8B8EA8))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Note",
                    color = AgencyInkDark,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Canvas(modifier = Modifier.width(38.dp).height(10.dp)) {
                    val cx = 4.dp.toPx()
                    val cy = size.height / 2f
                    val d = 3.5.dp.toPx()
                    val diamond = Path().apply {
                        moveTo(cx, cy - d)
                        lineTo(cx + d, cy)
                        lineTo(cx, cy + d)
                        lineTo(cx - d, cy)
                        close()
                    }
                    drawPath(diamond, color = Color(0xFF8B8EA8))
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF8B8EA8), Color.Transparent)),
                        start = Offset(7.dp.toPx(), size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.4.dp.toPx()
                    )
                }
            }

            val rules = listOf(
                "1. After joining an agency, the host cannot leave it without valid reasons.",
                "2. A host cannot join multiple agencies.",
                "3. An agency is not allowed to join other agencies."
            )
            rules.forEach { rule ->
                Text(
                    text = rule,
                    color = Color(0xFF34384F),
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal
                )
            }
        }
    }
}

/**
 * Joined-state Congratulations Open Envelope Card matching Screenshot 6:
 * Pastel violet open envelope, crisp double-bordered white welcome letter,
 * agency avatar/name/flag/ID/date row, bottom envelope fold flaps, and golden scalloped checkmark seal.
 */
@Composable
internal fun CongratulationsEnvelopeCard(
    userDisplayName: String,
    agencyName: String,
    agencyIdDisplay: String,
    agencyCountry: String,
    agencyAvatarUri: String?,
    joinedDateText: String,
    modifier: Modifier = Modifier
) {
    val flag = countryFlagForName(agencyCountry)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        // Outer lavender envelope back container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 42.dp)
                .height(310.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFB5AEFF), Color(0xFF9C94FA))
                    )
                )
        )

        // Crisp white double-bordered welcome letter emerging out of the envelope
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            shadowElevation = 6.dp,
            border = BorderStroke(1.5.dp, Color(0xFFE6E3FF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        ) {
            // Inner delicate double-border rectangle
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(0.9.dp, Color(0xFFE4E1FA)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 78.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Congratulations",
                        color = AgencyInkDark,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Dear $userDisplayName",
                        color = Color(0xFF5D5CE6),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "I'm delighted to welcome you to my agency! Moving forward, let's work closely together for mutually-beneficial success.",
                        color = Color(0xFF42465C),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    // Agency identity + joined date row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AgencyCircularAvatar(
                            avatarUri = agencyAvatarUri,
                            agencyName = agencyName,
                            size = 42.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "$agencyName $flag",
                                color = AgencyInkDark,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ID: $agencyIdDisplay",
                                color = AgencyInkSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = joinedDateText,
                            color = AgencyInkSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Front angled envelope fold flaps at the bottom
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
        ) {
            val w = size.width
            val h = size.height

            // Left diagonal flap
            val leftFlap = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.52f, h * 0.62f)
                lineTo(0f, h)
                close()
            }
            drawPath(
                leftFlap,
                brush = Brush.verticalGradient(listOf(Color(0xFFC4BEFF), Color(0xFFB3AAFF)))
            )

            // Right diagonal flap
            val rightFlap = Path().apply {
                moveTo(w, 0f)
                lineTo(w * 0.48f, h * 0.62f)
                lineTo(w, h)
                close()
            }
            drawPath(
                rightFlap,
                brush = Brush.verticalGradient(listOf(Color(0xFFBEB7FF), Color(0xFFAAA0FF)))
            )

            // Bottom center triangle flap
            val bottomFlap = Path().apply {
                moveTo(0f, h)
                lineTo(w * 0.50f, h * 0.36f)
                lineTo(w, h)
                close()
            }
            drawPath(
                bottomFlap,
                brush = Brush.verticalGradient(listOf(Color(0xFFCECBFF), Color(0xFFAFA7FF)))
            )

            // Subtle white fold highlight line
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(0f, h),
                end = Offset(w * 0.50f, h * 0.36f),
                strokeWidth = 1.2.dp.toPx()
            )
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(w, h),
                end = Offset(w * 0.50f, h * 0.36f),
                strokeWidth = 1.2.dp.toPx()
            )
        }

        // Overlapping Golden Scalloped Checkmark Seal centered on the envelope fold
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = (-24).dp)
                .size(58.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension * 0.48f
                val innerR = size.minDimension * 0.40f
                val teeth = 16
                val sealPath = Path()
                for (i in 0 until teeth * 2) {
                    val angle = (i * PI / teeth) - PI / 2.0
                    val r = if (i % 2 == 0) outerR else innerR
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) sealPath.moveTo(x, y) else sealPath.lineTo(x, y)
                }
                sealPath.close()
                drawPath(
                    path = sealPath,
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFFFD86F), Color(0xFFEDA630))
                    )
                )
                drawCircle(
                    color = Color(0xFFFFE699).copy(alpha = 0.7f),
                    radius = innerR * 0.84f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Agency Joined Verified Seal",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
internal fun AgencyCircularAvatar(
    avatarUri: String?,
    agencyName: String,
    size: Dp = 44.dp
) {
    if (!avatarUri.isNullOrBlank()) {
        LalaAsyncImage(
            model = avatarUri,
            contentDescription = agencyName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(Color(0xFF6B66FF), Color(0xFFF067B4)))
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = agencyName.trim().take(2).uppercase().ifBlank { "AG" },
                color = Color.White,
                fontSize = (size.value * 0.34f).sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

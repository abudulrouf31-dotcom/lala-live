package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LalaCatalogs
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLalaBrand
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatTimestamp(ts: Timestamp?): String {
    if (ts == null) return "Just now"
    val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    return sdf.format(Date(ts.seconds * 1000L))
}

fun countryFlag(country: String?): String {
    if (country.isNullOrBlank()) return "🌐"
    return LalaCatalogs.countryFlags[country] ?: "🌐"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LalaTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val brand = LocalLalaBrand.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(brand.headerStart, brand.headerMid, brand.headerEnd)
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("top_bar_back_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Navigate back",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(brand.gold.copy(alpha = 0.22f))
            )
        }
    }
}

@Composable
fun LalaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = LocalLalaBrand.current.cardSurface,
    borderColor: Color = LocalLalaBrand.current.cardBorder,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val brand = LocalLalaBrand.current
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
        shadowElevation = if (brand.isDark) 0.dp else 2.dp,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun LalaGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTagName: String? = null
) {
    val brand = LocalLalaBrand.current
    val primary = MaterialTheme.colorScheme.primary
    val gradient = Brush.horizontalGradient(
        if (enabled) listOf(brand.headerMid, primary, brand.headerEnd)
        else listOf(Color.Gray.copy(alpha = 0.35f), Color.Gray.copy(alpha = 0.35f))
    )
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) brand.gold.copy(alpha = 0.45f) else Color.Transparent
        ),
        shadowElevation = if (enabled) 4.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(gradient)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LalaIdPill(
    lalaId: String,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                clipboard.setText(AnnotatedString(lalaId))
                onCopied("Copied ID: $lalaId")
            }
            .testTag("copy_lala_id_pill"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ID: $lalaId",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(5.dp))
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy Lala Live ID",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun LalaAvatarBadge(
    name: String,
    size: Dp = 48.dp,
    highlightGold: Boolean = false,
    avatarUri: String? = null
) {
    val brand = LocalLalaBrand.current
    val initials = name.trim().split(" ").filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "L" }
    val brush = if (highlightGold) {
        Brush.linearGradient(listOf(brand.gold, brand.rose))
    } else {
        Brush.linearGradient(listOf(brand.heroGradientStart, brand.heroGradientEnd))
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(brush),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.36f).sp
        )
        if (!avatarUri.isNullOrBlank()) {
            coil.compose.AsyncImage(
                model = avatarUri,
                contentDescription = name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

@Composable
fun VerifiedOfficialTag(label: String = "Official") {
    val brand = LocalLalaBrand.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = brand.goldContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Verified,
                contentDescription = "Verified official badge",
                tint = brand.gold,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = brand.gold,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun LalaEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_mascot_1795504701665),
            contentDescription = "Lala Live mascot illustration",
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(28.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            LalaGradientButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun DonutAnalyticsChart(
    segments: List<Pair<Color, Float>>,
    centerLabel: String,
    modifier: Modifier = Modifier
) {
    val total = segments.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1f)
    Box(modifier = modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 22.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            var startAngle = -90f
            segments.forEach { (color, value) ->
                val sweep = (value / total) * 360f
                if (sweep > 0f) {
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }
        }
        Text(
            text = centerLabel,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun LineAnalyticsChart(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val safeValues = if (values.size >= 2) values else listOf(0f, 0f)
    val maxVal = safeValues.maxOrNull()?.coerceAtLeast(1f) ?: 1f
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val pad = 16.dp.toPx()
        val chartW = (size.width - pad * 2).coerceAtLeast(1f)
        val chartH = (size.height - pad * 2).coerceAtLeast(1f)
        val stepX = chartW / (safeValues.size - 1).coerceAtLeast(1)

        // Subtle gridlines
        for (i in 0..3) {
            val y = pad + (chartH * i / 3f)
            drawLine(
                color = Color.Gray.copy(alpha = 0.2f),
                start = Offset(pad, y),
                end = Offset(size.width - pad, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val path = Path()
        safeValues.forEachIndexed { idx, v ->
            val x = pad + idx * stepX
            val y = pad + chartH - (v / maxVal) * chartH
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

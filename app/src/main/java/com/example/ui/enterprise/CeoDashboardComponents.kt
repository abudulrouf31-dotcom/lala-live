package com.example.ui.enterprise

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CeoDashboardKpis
import com.example.data.ReportTimeframe
import com.example.ui.theme.LocalLalaBrand
import java.util.Locale

internal data class TopMetricCardData(
    val title: String,
    val value: String,
    val badge: String,
    val detail: String,
    val progress: Float,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val onClick: () -> Unit
)

internal data class ModuleCardData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val destination: EnterpriseDestination
)

@Composable
internal fun SectionHeaderRow(title: String, trailingLabel: String) {
    val brand = LocalLalaBrand.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = trailingLabel,
            style = MaterialTheme.typography.labelSmall,
            color = brand.gold,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
internal fun CeoExecutiveHeroBanner(
    isCeo: Boolean,
    kpis: CeoDashboardKpis,
    timeframe: ReportTimeframe,
    onOpenWithdrawals: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    val activeRatio = if (kpis.totalUsers > 0) {
        ((kpis.activeUsers * 100f) / kpis.totalUsers).toInt().coerceIn(0, 100)
    } else {
        0
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.48f)),
        modifier = modifier.testTag("ceo_executive_hero_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.primaryContainer.copy(alpha = 0.92f),
                            colors.surfaceVariant,
                            brand.goldContainer.copy(alpha = 0.85f)
                        )
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = brand.gold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isCeo) "EXECUTIVE REVENUE PULSE (${timeframe.label.uppercase()})" else "PLATFORM PULSE (${timeframe.label.uppercase()})",
                            style = MaterialTheme.typography.labelSmall,
                            color = brand.gold,
                            letterSpacing = 0.9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$${formatCompact(kpis.totalRevenueEstimate)}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatCompact(kpis.totalCoinsDistributed)} coins circulated • $activeRatio% active rate",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (kpis.pendingWithdrawalsCount > 0 && onOpenWithdrawals != null) {
                    Surface(
                        onClick = onOpenWithdrawals,
                        shape = RoundedCornerShape(14.dp),
                        color = brand.amber.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, brand.amber.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ceo_pending_withdrawals_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "Pending withdrawals",
                                tint = brand.amber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${kpis.pendingWithdrawalsCount} Payouts",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = brand.amber
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopLevelMetricCard(
    data: TopMetricCardData,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = data.progress.coerceIn(0.08f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "metric_progress_${data.testTag}"
    )

    Card(
        onClick = data.onClick,
        modifier = modifier
            .heightIn(min = 152.dp)
            .testTag(data.testTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, data.accent.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.surfaceVariant.copy(alpha = 0.92f),
                            colors.surface.copy(alpha = 0.96f)
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(data.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = data.icon,
                        contentDescription = data.title,
                        tint = data.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = data.accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = data.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = data.accent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = data.value,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = data.accent,
                trackColor = Color.White.copy(alpha = 0.08f)
            )
            Text(
                text = data.detail,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun RevenueDataSummaryCard(
    kpis: CeoDashboardKpis,
    timeframe: ReportTimeframe,
    onOpenLedger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    val hasTelemetry = (kpis.totalCoinsDistributed + kpis.totalGiftsVolume +
        kpis.totalCommissionsPaid + kpis.totalWithdrawalsPoints) > 0L

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.42f)),
        modifier = modifier.testTag("data_summary_revenue_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.surfaceVariant,
                            colors.primaryContainer.copy(alpha = 0.72f),
                            brand.goldContainer.copy(alpha = 0.8f)
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stringResource(R.string.ceo_summary_financial_title)} (${timeframe.label})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (hasTelemetry) {
                            stringResource(R.string.ceo_summary_financial_subtitle)
                        } else {
                            "Awaiting live transactions — synced in real time"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimaryContainer
                    )
                }
                FilledTonalButton(
                    onClick = onOpenLedger,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("summary_open_ledger_btn")
                ) {
                    Text(
                        text = stringResource(R.string.ceo_summary_ledger_action),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            RevenueTelemetryCanvas(
                coinsDistributed = kpis.totalCoinsDistributed,
                giftsVolume = kpis.totalGiftsVolume,
                commissionsPaid = kpis.totalCommissionsPaid,
                withdrawalsPoints = kpis.totalWithdrawalsPoints,
                goldColor = brand.gold,
                roseColor = brand.rose,
                emeraldColor = brand.emerald,
                violetColor = colors.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Coins", "Gifts", "Comm.", "Payouts").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryPillStat("Coins Flow", formatCompact(kpis.totalCoinsDistributed), brand.gold, Modifier.weight(1f))
                SummaryPillStat("Gifts", formatCompact(kpis.totalGiftsVolume), brand.rose, Modifier.weight(1f))
                SummaryPillStat("Comm.", formatCompact(kpis.totalCommissionsPaid), brand.emerald, Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun OperationsBreakdownCard(
    kpis: CeoDashboardKpis,
    modifier: Modifier = Modifier
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.82f)),
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.testTag("data_summary_operations_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.ceo_summary_operations_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
            val rows = listOf(
                Triple("Online / Active Users", "${kpis.onlineUsers} online • ${kpis.activeUsers} active", brand.cyan),
                Triple("Verified Hosts & Agencies", "${kpis.totalHosts} hosts • ${kpis.totalAgencies} agencies", brand.emerald),
                Triple("Official Coin Sellers", "${kpis.totalCoinSellers} active resellers", brand.gold),
                Triple("Administrators", "${kpis.totalAdmins} active (incl. CEO)", colors.primary),
                Triple("Withdrawal Queue", "${formatCompact(kpis.totalWithdrawalsPoints)} pts (${kpis.pendingWithdrawalsCount} pending)", brand.amber)
            )
            rows.forEachIndexed { idx, (label, value, tint) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(tint)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
                }
            }
        }
    }
}

@Composable
private fun RevenueTelemetryCanvas(
    coinsDistributed: Long,
    giftsVolume: Long,
    commissionsPaid: Long,
    withdrawalsPoints: Long,
    goldColor: Color,
    roseColor: Color,
    emeraldColor: Color,
    violetColor: Color,
    modifier: Modifier = Modifier
) {
    val raw = listOf(
        coinsDistributed.coerceAtLeast(1L).toFloat(),
        giftsVolume.coerceAtLeast(1L).toFloat(),
        commissionsPaid.coerceAtLeast(1L).toFloat(),
        withdrawalsPoints.coerceAtLeast(1L).toFloat()
    )
    val maxVal = (raw.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val animSpec = spring<Float>(stiffness = Spring.StiffnessMediumLow)
    val f0 by animateFloatAsState((raw[0] / maxVal).coerceIn(0.2f, 1f), animSpec, label = "bar0")
    val f1 by animateFloatAsState((raw[1] / maxVal).coerceIn(0.2f, 1f), animSpec, label = "bar1")
    val f2 by animateFloatAsState((raw[2] / maxVal).coerceIn(0.2f, 1f), animSpec, label = "bar2")
    val f3 by animateFloatAsState((raw[3] / maxVal).coerceIn(0.2f, 1f), animSpec, label = "bar3")

    Canvas(modifier = modifier) {
        val normalized = listOf(f0, f1, f2, f3)
        val barColors = listOf(goldColor, roseColor, emeraldColor, violetColor)

        val w = size.width
        val h = size.height
        val gap = 14.dp.toPx()
        val barWidth = ((w - gap * (normalized.size - 1)) / normalized.size).coerceAtLeast(8f)

        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(0f, h - 2f),
            end = Offset(w, h - 2f),
            strokeWidth = 1.dp.toPx()
        )

        val points = mutableListOf<Offset>()
        normalized.forEachIndexed { idx, frac ->
            val left = idx * (barWidth + gap)
            val barH = (h - 10.dp.toPx()) * frac
            val top = h - barH - 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(barColors[idx].copy(alpha = 0.62f), barColors[idx].copy(alpha = 0.12f)),
                    startY = top,
                    endY = h
                ),
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )
            points += Offset(left + barWidth / 2f, top)
        }

        if (points.size >= 2) {
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            drawPath(
                path = path,
                color = goldColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            points.forEach { pt ->
                drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = pt)
                drawCircle(color = goldColor, radius = 2.dp.toPx(), center = pt)
            }
        }
    }
}

@Composable
private fun SummaryPillStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DarkModuleLauncherCard(
    data: ModuleCardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 114.dp)
            .testTag("enterprise_mod_${data.destination.name.lowercase()}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.76f)),
        border = BorderStroke(1.dp, data.tint.copy(alpha = 0.34f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(data.tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(data.icon, contentDescription = data.title, tint = data.tint, modifier = Modifier.size(20.dp))
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = data.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = data.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun formatCompact(value: Long): String = when {
    value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}

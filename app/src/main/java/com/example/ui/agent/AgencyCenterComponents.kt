package com.example.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgencyDateRangePreset
import com.example.data.agent.AgencyLevelProgress
import com.example.data.agent.CommissionChartBucket
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Shared Design Palette matching LALA LIVE Agency Center reference screenshots
internal val AcCanvasBg = Color(0xFFF6F6FB)
internal val AcInkDark = Color(0xFF1F1D2B)
internal val AcInkMuted = Color(0xFF7B7890)
internal val AcPurplePrimary = Color(0xFF9C5BFF)
internal val AcPurpleDeep = Color(0xFF7B3DF5)
internal val AcPurpleSoft = Color(0xFFF1E8FF)
internal val AcPinkNoticeBg = Color(0xFFFFEAEA)
internal val AcPinkNoticeText = Color(0xFFD64545)
internal val AcGoldCreamBg = Color(0xFFFFF8EE)
internal val AcGoldCreamBorder = Color(0xFFF3DEC1)
internal val AcGemPink = Color(0xFFE040FB)
internal val AcCoinGold = Color(0xFFF5A623)
internal val AcEmerald = Color(0xFF1FB57A)
internal val AcRoyalDarkBg = Color(0xFF1A0B2E)
internal val AcRoyalCard = Color(0xFF281247)
internal val AcRoyalGold = Color(0xFFFFD166)

internal fun acFmt(value: Long): String = NumberFormat.getNumberInstance(Locale.US).format(value)
internal fun acFmt(value: Int): String = acFmt(value.toLong())

internal fun acFmtDate(millis: Long): String {
    if (millis <= 0L) return "--"
    return SimpleDateFormat("MM/dd/yyyy", Locale.US).format(Date(millis))
}

internal fun acFmtLongDate(millis: Long): String {
    if (millis <= 0L) return "--"
    return SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(millis))
}

@Composable
internal fun AcAvatar(
    uri: String?,
    name: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF9C5BFF), Color(0xFFE066FF)))
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!uri.isNullOrBlank()) {
            AsyncImage(
                model = uri,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Text(
                text = name.trim().take(1).uppercase(Locale.US).ifBlank { "L" },
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

@Composable
internal fun AgencyBadgeChip(
    text: String,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF2B1C06),
        border = BorderStroke(1.dp, Color(0xFFFFD166))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "Agency Badge",
                tint = Color(0xFFFFD166),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                color = Color(0xFFFFE7A3),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Interactive Compose Canvas Commission Analytics Graph (Host vs Agent vs Total Agency Income).
 */
@Composable
internal fun AgencyCommissionCanvasChart(
    buckets: List<CommissionChartBucket>,
    mode: String, // "total" | "host_vs_agent"
    modifier: Modifier = Modifier
) {
    val maxVal = remember(buckets) {
        buckets.maxOfOrNull { maxOf(it.totalAgencyIncome, it.hostCommission, it.agentCommission) }
            ?.coerceAtLeast(1L) ?: 1L
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (mode == "total") "Total Agency Income Trend" else "Host vs Agent Commission",
                color = AcInkDark,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendDot(color = AcPurplePrimary, label = "Host")
                ChartLegendDot(color = AcCoinGold, label = "Agent")
            }
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
        ) {
            val w = size.width
            val h = size.height
            val gridLines = 3
            for (i in 0..gridLines) {
                val y = h * (i.toFloat() / gridLines.toFloat())
                drawLine(
                    color = Color(0xFFEBE8F5),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f
                )
            }
            if (buckets.isEmpty()) return@Canvas
            val groupW = w / buckets.size.toFloat()
            val barPad = groupW * 0.18f
            buckets.forEachIndexed { idx, bucket ->
                val xStart = idx * groupW + barPad
                val availW = (groupW - barPad * 2f).coerceAtLeast(8f)
                if (mode == "total") {
                    val ratio = (bucket.totalAgencyIncome.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val barH = (h * ratio).coerceAtLeast(if (bucket.totalAgencyIncome > 0L) 6f else 2f)
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(AcPurplePrimary, Color(0xFFC89EFF))),
                        topLeft = Offset(xStart, h - barH),
                        size = Size(availW, barH),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                } else {
                    val halfW = (availW * 0.45f).coerceAtLeast(4f)
                    val hRatio = (bucket.hostCommission.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val aRatio = (bucket.agentCommission.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val hBar = (h * hRatio).coerceAtLeast(if (bucket.hostCommission > 0L) 6f else 2f)
                    val aBar = (h * aRatio).coerceAtLeast(if (bucket.agentCommission > 0L) 6f else 2f)
                    drawRoundRect(
                        color = AcPurplePrimary,
                        topLeft = Offset(xStart, h - hBar),
                        size = Size(halfW, hBar),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = AcCoinGold,
                        topLeft = Offset(xStart + halfW + 4f, h - aBar),
                        size = Size(halfW, aBar),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            buckets.forEach { b ->
                Text(
                    text = b.label,
                    color = AcInkMuted,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text = label, color = AcInkMuted, fontSize = 11.sp)
    }
}

/**
 * Agency Level Details & Progress Modal (L1=4% through L5=20%, exact 70% × Agency % formula breakdown).
 */
@Composable
internal fun AgencyLevelDetailsDialog(
    agencyName: String,
    progress: AgencyLevelProgress,
    onDismiss: () -> Unit
) {
    val sample100k = remember(progress.commissionPercent) {
        AgencyCenterEngine.calculateAgencyCommissionFromGift(
            totalGiftCoins = 100_000L,
            hostReceivePercent = 70,
            agencyRatePercent = progress.commissionPercent
        )
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = AcCoinGold)
                        Text("Agency Level Details", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = AcInkDark)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).testTag("close_agency_level_dialog")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AcInkMuted)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AcPurpleSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(agencyName, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 14.sp)
                            Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFF1F1D2B)) {
                                Text(
                                    text = "L${progress.levelNumber} (${progress.levelCode}) • ${progress.commissionPercent}%",
                                    color = AcRoyalGold,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress.progressFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                            color = AcPurplePrimary,
                            trackColor = Color.White
                        )
                        Text(
                            text = if (progress.nextLevelCode != null) {
                                "Monthly Income: ${acFmt(progress.currentMonthlyIncome)} gems • ${acFmt(progress.remainingToNext)} to ${progress.nextLevelCode} (${progress.nextLevelPercent}%)"
                            } else {
                                "Max Agency Tier Reached (20% Commission Cap)"
                            },
                            color = AcInkMuted,
                            fontSize = 11.5.sp
                        )
                    }
                }

                // Exact 70% x Agency % Commission Formula Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AcGoldCreamBg,
                    border = BorderStroke(1.dp, AcGoldCreamBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Commission Formula (70% Host Base)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AcInkDark)
                        Text(
                            text = "100,000 coins gift → Host receives ${acFmt(sample100k.hostReceivingAmount)} (70%) → Agency (${progress.commissionPercent}%) earns ${acFmt(sample100k.agencyCommissionAmount)} gems.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF6B532C)
                        )
                    }
                }

                // All 5 Commission Tiers Table
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    progress.allLevels.forEachIndexed { idx, lvl ->
                        val isCurrent = (idx + 1) == progress.levelNumber
                        val sampleAmt = AgencyCenterEngine.calculateAgencyCommissionFromGift(
                            totalGiftCoins = 100_000L,
                            agencyRatePercent = lvl.commissionPercent.toInt()
                        ).agencyCommissionAmount
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrent) AcPurpleSoft else Color(0xFFF9F9FC),
                            border = if (isCurrent) BorderStroke(1.dp, AcPurplePrimary) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isCurrent) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(16.dp))
                                    }
                                    Text("Level ${idx + 1} (${lvl.levelCode})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = AcInkDark)
                                }
                                Text("${lvl.commissionPercent.toInt()}% • ${acFmt(sampleAmt)}/100k", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AcPurpleDeep)
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary)
                ) {
                    Text("Got it", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Date Range Selector + Interactive Calendar Grid Modal (matching Screenshot 18).
 */
@Composable
internal fun AgencyDateRangePickerDialog(
    currentPreset: AgencyDateRangePreset,
    customStartMillis: Long,
    customEndMillis: Long,
    onSelect: (AgencyDateRangePreset, Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPreset by remember { mutableStateOf(currentPreset) }
    val initCal = remember { Calendar.getInstance() }
    var viewYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var viewMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var pickedStart by remember { mutableStateOf(if (customStartMillis > 0L) customStartMillis else System.currentTimeMillis() - 6L * 86_400_000L) }
    var pickedEnd by remember { mutableStateOf(if (customEndMillis > 0L) customEndMillis else System.currentTimeMillis()) }
    var awaitingSecondTap by remember { mutableStateOf(false) }

    val monthLabel = remember(viewYear, viewMonth) {
        val c = Calendar.getInstance().apply { set(viewYear, viewMonth, 1) }
        SimpleDateFormat("MMMM yyyy", Locale.US).format(c.time)
    }

    val daysInMonthGrid = remember(viewYear, viewMonth) {
        val c = Calendar.getInstance().apply {
            set(viewYear, viewMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDow = c.get(Calendar.DAY_OF_WEEK) - 1
        val maxDay = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = mutableListOf<Long?>()
        repeat(firstDow) { cells.add(null) }
        for (d in 1..maxDay) {
            val dc = Calendar.getInstance().apply {
                set(viewYear, viewMonth, d, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            cells.add(dc.timeInMillis)
        }
        cells
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = AcPurplePrimary)
                        Text("Select Date Range", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AcInkDark)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AcInkMuted)
                    }
                }

                // Quick Preset Chips
                val presets = AgencyDateRangePreset.entries
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.chunked(3).forEach { rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { preset ->
                                val active = selectedPreset == preset
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) AcPurplePrimary else Color(0xFFF3F2F8),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            selectedPreset = preset
                                            if (preset != AgencyDateRangePreset.CUSTOM) {
                                                val (s, e) = AgencyCenterEngine.resolveDateWindowMillis(preset)
                                                onSelect(preset, s, e)
                                            }
                                        }
                                        .testTag("date_preset_${preset.name.lowercase()}")
                                ) {
                                    Text(
                                        text = preset.label,
                                        color = if (active) Color.White else AcInkDark,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFEEEBF6))

                // Interactive Calendar Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (viewMonth == 0) { viewMonth = 11; viewYear -= 1 } else viewMonth -= 1
                    }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Prev month") }
                    Text(monthLabel, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 14.sp)
                    IconButton(onClick = {
                        if (viewMonth == 11) { viewMonth = 0; viewYear += 1 } else viewMonth += 1
                    }) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month") }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                        Text(d, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = AcInkMuted, fontWeight = FontWeight.Bold)
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(7),
                    modifier = Modifier.fillMaxWidth().height(195.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(daysInMonthGrid) { dayMillis ->
                        if (dayMillis == null) {
                            Spacer(Modifier.size(30.dp))
                        } else {
                            val dNum = remember(dayMillis) {
                                Calendar.getInstance().apply { timeInMillis = dayMillis }.get(Calendar.DAY_OF_MONTH)
                            }
                            val inRange = dayMillis in pickedStart..pickedEnd
                            val isEdge = dayMillis == pickedStart || dayMillis == pickedEnd
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isEdge -> AcPurplePrimary
                                            inRange -> AcPurpleSoft
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable {
                                        selectedPreset = AgencyDateRangePreset.CUSTOM
                                        if (!awaitingSecondTap) {
                                            pickedStart = dayMillis
                                            pickedEnd = dayMillis + 86_399_999L
                                            awaitingSecondTap = true
                                        } else {
                                            if (dayMillis < pickedStart) {
                                                pickedEnd = pickedStart + 86_399_999L
                                                pickedStart = dayMillis
                                            } else {
                                                pickedEnd = dayMillis + 86_399_999L
                                            }
                                            awaitingSecondTap = false
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$dNum",
                                    fontSize = 12.sp,
                                    color = if (isEdge) Color.White else AcInkDark,
                                    fontWeight = if (isEdge) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${acFmtDate(pickedStart)} - ${acFmtDate(pickedEnd)}",
                        color = AcInkMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onDismiss) { Text("Cancel", color = AcInkMuted) }
                        Button(
                            onClick = { onSelect(AgencyDateRangePreset.CUSTOM, pickedStart, pickedEnd) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary)
                        ) {
                            Text("Apply", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

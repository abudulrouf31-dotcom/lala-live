package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.WalletTransaction
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DetailsPurple = Color(0xFF9333EA)
private val DetailsPink = Color(0xFFD946EF)
private val DetailsInk = Color(0xFF161822)
private val DetailsMuted = Color(0xFF8C909E)

private val ALL_TRANSACTION_FILTER_TYPES = listOf(
    "All types",
    "Recharge",
    "Video call",
    "Gift in Livestream",
    "Party gifts",
    "Gift in Video Call",
    "Chat gifts",
    "Sending gifts in group chat",
    "Exchange",
    "Task",
    "Agency commission",
    "Lucky gift",
    "Game",
    "Level-up treasure",
    "Payroll",
    "Official Rewards",
    "Withdraw",
    "Buy dress",
    "Send dress",
    "Privilege",
    "Bullet comment",
    "Register Rewards",
    "Party room background",
    "Event & Rank Rewards",
    "Chat",
    "Magic Eggs Gift",
    "Guardian",
    "Coin Storm Pack",
    "Lucky Gift Compensation",
    "Send Gifts in Fan Group Chat",
    "Rename Fan Club",
    "Support fund",
    "Lucky Honey Pot"
)

private enum class DetailsCurrencyFilter(val label: String) {
    ALL("Currency"),
    GOLD("Gold"),
    GEM("Gem"),
    FROZEN_GEMS("Frozen gems")
}

/**
 * Full Wallet & Recharge History ("Details") screen matching Reference Screenshots 13–17:
 * - Header: < back + centered "Details"
 * - 3 Pill Filter Dropdowns:
 *     1) All types (32 exact categories bottom sheet)
 *     2) Currency (Currency / Gold / Gem / Frozen gems)
 *     3) Date Range (Custom UTC+8 interactive calendar picker with Last 30 days / Last 7 days)
 * - Clean chronological transaction rows with Gem/Gold icon, signed amount, exact timestamp, and Balance after.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RechargeHistoryScreen(
    transactions: List<WalletTransaction>,
    pendingFrozenGems: Long = 0L,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedType by remember { mutableStateOf("All types") }
    var selectedCurrency by remember { mutableStateOf(DetailsCurrencyFilter.ALL) }

    val defaultEndMillis = remember { endOfDayMillis(System.currentTimeMillis()) }
    val defaultStartMillis = remember { startOfDayMillis(System.currentTimeMillis() - 6L * 86_400_000L) }
    var rangeStartMillis by remember { mutableStateOf(defaultStartMillis) }
    var rangeEndMillis by remember { mutableStateOf(defaultEndMillis) }

    var showTypeSheet by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var showDateSheet by remember { mutableStateOf(false) }
    var inspectedTx by remember { mutableStateOf<WalletTransaction?>(null) }

    val dateLabel = remember(rangeStartMillis, rangeEndMillis) {
        val fmt = SimpleDateFormat("MM/dd", Locale.US)
        "${fmt.format(Date(rangeStartMillis))} to ${fmt.format(Date(rangeEndMillis))}"
    }
    val rowDateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val filteredTransactions = remember(transactions, selectedType, selectedCurrency, rangeStartMillis, rangeEndMillis) {
        transactions.filter { tx ->
            val tsMillis = tx.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            val inRange = tsMillis in rangeStartMillis..rangeEndMillis
            val matchesType = matchesFilterType(tx, selectedType)
            val matchesCurrency = matchesCurrencyFilter(tx, selectedCurrency)
            inRange && matchesType && matchesCurrency
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("recharge_details_history_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar: < + centered "Details"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("details_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = DetailsInk,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "Details",
                    color = DetailsInk,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // 3 Pill Filter Dropdowns row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailsFilterPill(
                    label = selectedType,
                    active = selectedType != "All types",
                    onClick = { showTypeSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("details_filter_type")
                )
                DetailsFilterPill(
                    label = selectedCurrency.label,
                    active = selectedCurrency != DetailsCurrencyFilter.ALL,
                    onClick = { showCurrencySheet = true },
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("details_filter_currency")
                )
                DetailsFilterPill(
                    label = dateLabel,
                    active = false,
                    onClick = { showDateSheet = true },
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("details_filter_date")
                )
            }

            if (selectedCurrency == DetailsCurrencyFilter.FROZEN_GEMS && pendingFrozenGems > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8F1FF),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Pending / Frozen Gems (Verification Hold)",
                            color = Color(0xFF6B21A8),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = numFmt.format(pendingFrozenGems),
                            color = DetailsPurple,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFF2F3F7), thickness = 1.dp)

            if (filteredTransactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No transactions found",
                            color = DetailsInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Adjust the type, currency, or date range filters above to inspect older records.",
                            color = DetailsMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(filteredTransactions, key = { it.id.ifBlank { "${it.title}_${it.amount}_${it.createdAt}" } }) { tx ->
                        val isGem = isGemTransaction(tx)
                        val isGain = !tx.direction.equals("spend", ignoreCase = true) &&
                            !tx.direction.equals("deduct", ignoreCase = true) &&
                            !tx.direction.equals("out", ignoreCase = true) &&
                            tx.amount >= 0L
                        val sign = if (isGain) "+" else "-"
                        val absAmount = kotlin.math.abs(tx.amount)
                        val formattedTime = tx.createdAt?.toDate()?.let { rowDateFmt.format(it) } ?: "Just now"

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inspectedTx = tx }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = tx.title.ifBlank { prettifyTxType(tx.type) },
                                        color = DetailsInk,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formattedTime,
                                        color = DetailsMuted,
                                        fontSize = 12.5.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isGem) {
                                            Icon(
                                                imageVector = Icons.Rounded.Diamond,
                                                contentDescription = "Gem",
                                                tint = DetailsPink,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.MonetizationOn,
                                                contentDescription = "Coin",
                                                tint = Color(0xFFF5A623),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = "$sign${numFmt.format(absAmount)}",
                                            color = DetailsInk,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "Balance: ${numFmt.format(tx.balanceAfter)}",
                                        color = DetailsMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            color = Color(0xFFF3F4F8),
                            thickness = 0.8.dp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }

    // Sheet 1: All types (32 exact categories from Refs 14–15)
    if (showTypeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTypeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    Text(
                        text = "Transaction Type",
                        color = DetailsInk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = { showTypeSheet = false },
                        modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = DetailsMuted)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ALL_TRANSACTION_FILTER_TYPES.forEach { typeLabel ->
                            val isSelected = selectedType == typeLabel
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFFF6EEFF) else Color(0xFFF3F4F8),
                                border = if (isSelected) BorderStroke(1.2.dp, DetailsPurple) else null,
                                modifier = Modifier.clickable {
                                    selectedType = typeLabel
                                    showTypeSheet = false
                                }
                            ) {
                                Text(
                                    text = typeLabel,
                                    color = if (isSelected) DetailsPurple else DetailsInk,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sheet 2: Currency filter (Ref 16: Currency, Gold, Gem, Frozen gems)
    if (showCurrencySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCurrencySheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    Text(
                        text = "Select Currency",
                        color = DetailsInk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = { showCurrencySheet = false },
                        modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = DetailsMuted)
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DetailsCurrencyFilter.entries.forEach { filter ->
                        val isSelected = selectedCurrency == filter
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFFF6EEFF) else Color(0xFFF3F4F8),
                            border = if (isSelected) BorderStroke(1.2.dp, DetailsPurple) else null,
                            modifier = Modifier.clickable {
                                selectedCurrency = filter
                                showCurrencySheet = false
                            }
                        ) {
                            Text(
                                text = filter.label,
                                color = if (isSelected) DetailsPurple else DetailsInk,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Sheet 3: Custom (UTC+8) interactive Date Range calendar picker (Ref 17)
    if (showDateSheet) {
        DateRangeCalendarSheet(
            initialStartMillis = rangeStartMillis,
            initialEndMillis = rangeEndMillis,
            onDismiss = { showDateSheet = false },
            onConfirm = { startMs, endMs ->
                rangeStartMillis = startMs
                rangeEndMillis = endMs
                showDateSheet = false
            }
        )
    }

    // Transaction Detail Inspection Dialog (tapping any transaction row)
    inspectedTx?.let { tx ->
        val isGem = isGemTransaction(tx)
        val formattedTime = tx.createdAt?.toDate()?.let { rowDateFmt.format(it) } ?: "Just now"
        AlertDialog(
            onDismissRequest = { inspectedTx = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = tx.title.ifBlank { prettifyTxType(tx.type) },
                    color = DetailsInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TxInfoRow("Currency", if (isGem) "Gem / Points" else "Gold Coins")
                    TxInfoRow("Amount", "${if (tx.direction == "spend") "-" else "+"}${numFmt.format(kotlin.math.abs(tx.amount))}")
                    TxInfoRow("Balance After", numFmt.format(tx.balanceAfter))
                    TxInfoRow("Category", prettifyTxType(tx.type))
                    TxInfoRow("Account", tx.accountType.ifBlank { "Wallet" })
                    if (!tx.targetId.isNullOrBlank()) {
                        TxInfoRow("Reference / Source ID", tx.targetId)
                    }
                    TxInfoRow("Status", tx.status.replaceFirstChar { it.uppercase() })
                    TxInfoRow("Time", formattedTime)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedTx = null }) {
                    Text("Close", color = DetailsPurple, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun TxInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = DetailsMuted, fontSize = 13.sp)
        Text(value, color = DetailsInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailsFilterPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) Color(0xFFF6EEFF) else Color(0xFFF2F3F7),
        border = if (active) BorderStroke(1.dp, DetailsPurple.copy(alpha = 0.45f)) else null,
        modifier = modifier
            .height(36.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                color = if (active) DetailsPurple else DetailsInk,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = if (active) DetailsPurple else DetailsInk,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeCalendarSheet(
    initialStartMillis: Long,
    initialEndMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit
) {
    var startMillis by remember { mutableStateOf(initialStartMillis) }
    var endMillis by remember { mutableStateOf(initialEndMillis) }
    var pickingEnd by remember { mutableStateOf(false) }

    val initCal = remember(initialEndMillis) {
        Calendar.getInstance().apply { timeInMillis = initialEndMillis }
    }
    var displayedYear by remember { mutableStateOf(initCal.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableStateOf(initCal.get(Calendar.MONTH)) }

    val monthTitle = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply { set(displayedYear, displayedMonth, 1) }
        SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
    }

    val daysGrid = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        buildList<Int?> {
            repeat(firstDow) { add(null) }
            for (d in 1..maxDay) add(d)
            while (size % 7 != 0) add(null)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Custom (UTC+8)",
                    color = DetailsInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = DetailsMuted)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick presets: Last 30 days & Last 7 days (Ref 17)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val now = System.currentTimeMillis()
                QuickRangeButton(
                    text = "Last 30 days",
                    onClick = {
                        startMillis = startOfDayMillis(now - 29L * 86_400_000L)
                        endMillis = endOfDayMillis(now)
                        pickingEnd = false
                    }
                )
                QuickRangeButton(
                    text = "Last 7 days",
                    onClick = {
                        startMillis = startOfDayMillis(now - 6L * 86_400_000L)
                        endMillis = endOfDayMillis(now)
                        pickingEnd = false
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Month navigation header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = {
                    if (displayedMonth == 0) {
                        displayedMonth = 11
                        displayedYear -= 1
                    } else {
                        displayedMonth -= 1
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = DetailsInk)
                }
                Text(
                    text = monthTitle,
                    color = DetailsInk,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = {
                    if (displayedMonth == 11) {
                        displayedMonth = 0
                        displayedYear += 1
                    } else {
                        displayedMonth += 1
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = DetailsInk)
                }
            }

            // Weekday Labels
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { dayName ->
                    Text(
                        text = dayName,
                        color = DetailsMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Calendar Grid
            daysGrid.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1.1f))
                        } else {
                            val cellStart = dayMillis(displayedYear, displayedMonth, day, endOfDay = false)
                            val cellEnd = dayMillis(displayedYear, displayedMonth, day, endOfDay = true)
                            val isEdge = cellStart == startOfDayMillis(startMillis) || cellStart == startOfDayMillis(endMillis)
                            val inBetween = cellStart > startOfDayMillis(startMillis) && cellStart < startOfDayMillis(endMillis)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.1f)
                                    .padding(1.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isEdge -> DetailsPurple
                                            inBetween -> Color(0xFFF2E7FE)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable {
                                        if (!pickingEnd) {
                                            startMillis = cellStart
                                            endMillis = cellEnd
                                            pickingEnd = true
                                        } else {
                                            if (cellStart < startMillis) {
                                                endMillis = endOfDayMillis(startMillis)
                                                startMillis = cellStart
                                            } else {
                                                endMillis = cellEnd
                                            }
                                            pickingEnd = false
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$day",
                                    color = when {
                                        isEdge -> Color.White
                                        inBetween -> DetailsPurple
                                        else -> DetailsInk
                                    },
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isEdge) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Purple-Magenta Gradient Confirm Button (Ref 17)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF9B4DFF), Color(0xFFD63AF9))))
                    .clickable { onConfirm(startMillis, endMillis) }
                    .testTag("details_date_confirm_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Confirm",
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun QuickRangeButton(text: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFFF3F4F8),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            color = DetailsInk,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

private fun isGemTransaction(tx: WalletTransaction): Boolean {
    val acct = tx.accountType.lowercase()
    val t = tx.type.lowercase()
    return acct.contains("point") || acct.contains("gem") || acct.contains("diamond") ||
        t.contains("commission") || t.contains("withdraw") || t.contains("payroll") ||
        t.contains("gift_received") || t.contains("host_income")
}

private fun matchesCurrencyFilter(tx: WalletTransaction, filter: DetailsCurrencyFilter): Boolean = when (filter) {
    DetailsCurrencyFilter.ALL -> true
    DetailsCurrencyFilter.GOLD -> !isGemTransaction(tx)
    DetailsCurrencyFilter.GEM -> isGemTransaction(tx) && !tx.status.equals("frozen", ignoreCase = true)
    DetailsCurrencyFilter.FROZEN_GEMS -> isGemTransaction(tx) &&
        (tx.status.equals("frozen", ignoreCase = true) || tx.status.equals("pending", ignoreCase = true))
}

private fun matchesFilterType(tx: WalletTransaction, filterLabel: String): Boolean {
    if (filterLabel == "All types") return true
    val combined = "${tx.type} ${tx.title} ${tx.accountType}".lowercase()
    return when (filterLabel) {
        "Recharge" -> combined.contains("recharge") || combined.contains("topup") || combined.contains("top_up") || combined.contains("card") || combined.contains("coin_seller")
        "Video call" -> combined.contains("video") && combined.contains("call")
        "Gift in Livestream" -> combined.contains("live") && combined.contains("gift")
        "Party gifts" -> combined.contains("party") && combined.contains("gift")
        "Gift in Video Call" -> combined.contains("call") && combined.contains("gift")
        "Chat gifts" -> combined.contains("chat") && combined.contains("gift")
        "Sending gifts in group chat" -> combined.contains("group") && combined.contains("gift")
        "Exchange" -> combined.contains("exchange") || combined.contains("convert")
        "Task" -> combined.contains("task") || combined.contains("mission") || combined.contains("checkin")
        "Agency commission" -> combined.contains("agency") || combined.contains("commission") || combined.contains("agent")
        "Lucky gift" -> combined.contains("lucky")
        "Game" -> combined.contains("game")
        "Level-up treasure" -> combined.contains("level") || combined.contains("treasure")
        "Payroll" -> combined.contains("payroll") || combined.contains("salary")
        "Official Rewards" -> combined.contains("official") || combined.contains("reward")
        "Withdraw" -> combined.contains("withdraw")
        "Buy dress" -> combined.contains("dress") || combined.contains("store") || combined.contains("frame")
        "Send dress" -> combined.contains("send_dress")
        "Privilege" -> combined.contains("vip") || combined.contains("privilege")
        "Bullet comment" -> combined.contains("bullet") || combined.contains("megaphone")
        "Register Rewards" -> combined.contains("register") || combined.contains("welcome")
        "Party room background" -> combined.contains("background") || combined.contains("theme")
        "Event & Rank Rewards" -> combined.contains("event") || combined.contains("rank")
        "Chat" -> combined.contains("chat")
        "Magic Eggs Gift" -> combined.contains("egg")
        "Guardian" -> combined.contains("guardian")
        "Coin Storm Pack" -> combined.contains("storm")
        "Lucky Gift Compensation" -> combined.contains("compensation")
        "Send Gifts in Fan Group Chat" -> combined.contains("fan") && combined.contains("gift")
        "Rename Fan Club" -> combined.contains("fan") && combined.contains("rename")
        "Support fund" -> combined.contains("support_fund") || combined.contains("support fund")
        "Lucky Honey Pot" -> combined.contains("honey")
        else -> combined.contains(filterLabel.lowercase())
    }
}

private fun prettifyTxType(raw: String): String =
    raw.replace('_', ' ')
        .trim()
        .ifBlank { "Wallet Record" }
        .replaceFirstChar { it.uppercase() }

private fun startOfDayMillis(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun endOfDayMillis(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
}.timeInMillis

private fun dayMillis(year: Int, month: Int, day: Int, endOfDay: Boolean): Long =
    Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, if (endOfDay) 23 else 0)
        set(Calendar.MINUTE, if (endOfDay) 59 else 0)
        set(Calendar.SECOND, if (endOfDay) 59 else 0)
        set(Calendar.MILLISECOND, if (endOfDay) 999 else 0)
    }.timeInMillis

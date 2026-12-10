package com.example.ui.payroll

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.UserProfile
import com.example.data.payroll.PayrollAgentRecord
import com.example.data.payroll.PayrollCalculator
import com.example.data.payroll.PayrollConfig
import com.example.data.payroll.PayrollOrder
import com.example.data.payroll.PayrollPaymentMethodCatalog
import com.example.ui.components.LalaAsyncImage
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PayrollBg = Color(0xFFF6F6FA)
private val PayrollWhite = Color(0xFFFFFFFF)
private val PayrollInk = Color(0xFF1A1A26)
private val PayrollMuted = Color(0xFF88889A)
private val PayrollBorder = Color(0xFFE7E7F0)
private val PayrollGreen = Color(0xFF14C14B)
private val PayrollGreenSoft = Color(0xFFEAFBF0)
private val PayrollRed = Color(0xFFE53935)
private val PayrollPurple = Color(0xFF7B3FF2)
private val PayrollYellowFab = Color(0xFFFFD84D)

/**
 * Full-screen Payroll Agent Workspace:
 * - Screen 1: "Payroll orders" (Method filter, Sort filter, Green Online Grabbing toggle,
 *   Country-scoped live withdrawal orders pool, bottom-right yellow "My order" FAB)
 * - Screen 2: "My order" (Date selector, Total Income gem card, Search Order Number,
 *   All | To Pay | Issue | Host Confirming tabs, full receipt/payout breakdown cards)
 */
@Composable
fun PayrollOrdersWorkspace(
    profile: UserProfile?,
    isCeo: Boolean,
    myAgent: PayrollAgentRecord?,
    payrollConfig: PayrollConfig,
    availableOrders: List<PayrollOrder>,
    myOrders: List<PayrollOrder>,
    busy: Boolean,
    statusMessage: Pair<Boolean, String>?,
    onClearStatus: () -> Unit,
    onToggleOnline: (Boolean) -> Unit,
    onGrabOrder: (PayrollOrder) -> Unit,
    onMarkOrderPaid: (PayrollOrder, Uri?, String) -> Unit,
    onReportIssue: (PayrollOrder, String) -> Unit,
    onRefresh: () -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    var showMyOrderScreen by remember { mutableStateOf(false) }

    BackHandler {
        if (showMyOrderScreen) showMyOrderScreen = false else onBack()
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { (_, msg) ->
            onNotify(msg)
            onClearStatus()
        }
    }

    val isAuthorized = isCeo || myAgent?.active == true
    if (!isAuthorized) {
        Scaffold(
            containerColor = PayrollBg,
            topBar = {
                PayrollTopBar(title = "Payroll orders", onBack = onBack)
            }
        ) { pad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PayrollWhite,
                    border = BorderStroke(1.dp, PayrollBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReportProblem,
                            contentDescription = null,
                            tint = PayrollRed,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Payroll Access Required",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = PayrollInk
                        )
                        Text(
                            text = "Only CEO-authorized Payroll Agents can view and process live withdrawal orders.",
                            fontSize = 13.sp,
                            color = PayrollMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        return
    }

    if (showMyOrderScreen) {
        PayrollMyOrderScreen(
            myAgent = myAgent,
            myOrders = myOrders,
            busy = busy,
            onMarkOrderPaid = onMarkOrderPaid,
            onReportIssue = onReportIssue,
            onCopyMessage = onNotify,
            onBack = { showMyOrderScreen = false }
        )
    } else {
        PayrollPoolScreen(
            isCeo = isCeo,
            myAgent = myAgent,
            payrollConfig = payrollConfig,
            availableOrders = availableOrders,
            myToPayCount = myOrders.count { it.status == "to_pay" },
            busy = busy,
            onToggleOnline = onToggleOnline,
            onGrabOrder = onGrabOrder,
            onRefresh = onRefresh,
            onOpenMyOrders = { showMyOrderScreen = true },
            onCopyMessage = onNotify,
            onBack = onBack
        )
    }
}

@Composable
private fun PayrollTopBar(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(color = PayrollWhite, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("payroll_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = PayrollInk,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                color = PayrollInk,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                trailing()
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }
    }
}

@Composable
private fun PayrollPoolScreen(
    isCeo: Boolean,
    myAgent: PayrollAgentRecord?,
    payrollConfig: PayrollConfig,
    availableOrders: List<PayrollOrder>,
    myToPayCount: Int,
    busy: Boolean,
    onToggleOnline: (Boolean) -> Unit,
    onGrabOrder: (PayrollOrder) -> Unit,
    onRefresh: () -> Unit,
    onOpenMyOrders: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedMethod by remember { mutableStateOf("All") }
    var methodMenuOpen by remember { mutableStateOf(false) }
    var selectedSort by remember { mutableStateOf("Amount") }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var confirmGrabOrder by remember { mutableStateOf<PayrollOrder?>(null) }

    val onlineGrabbing = myAgent?.onlineGrabbing ?: true

    // Strictly filter orders by CEO-assigned country flags (unless CEO or ALL)
    val filteredOrders = remember(availableOrders, selectedMethod, selectedSort, myAgent, isCeo, onlineGrabbing) {
        if (!onlineGrabbing) {
            emptyList()
        } else {
            val countryFiltered = availableOrders.filter { order ->
                if (isCeo && myAgent == null) true
                else myAgent?.canHandleCountry(order.countryCode) == true
            }.filter { order ->
                PayrollPaymentMethodCatalog.matchesFilter(order.payoutMethod, selectedMethod)
            }
            when (selectedSort) {
                "Platform reward priority" -> countryFiltered.sortedByDescending { it.platformRewardGems }
                "Total payroll income priority" -> countryFiltered.sortedByDescending { it.grossGems }
                else -> countryFiltered.sortedByDescending { it.grossUsd }
            }
        }
    }

    Scaffold(
        containerColor = PayrollBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            PayrollTopBar(
                title = "Payroll orders",
                onBack = onBack,
                trailing = {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(48.dp).testTag("payroll_pool_refresh")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh orders",
                            tint = PayrollInk
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter)
            ) {
                // Filter Row matching screenshot ("All ▾" | "Amount ▾")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PayrollWhite)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        PayrollDropdownPill(
                            label = if (selectedMethod == "All") "All" else selectedMethod.take(18),
                            expanded = methodMenuOpen,
                            testTag = "payroll_method_filter_pill",
                            onClick = { methodMenuOpen = true }
                        )
                        DropdownMenu(
                            expanded = methodMenuOpen,
                            onDismissRequest = { methodMenuOpen = false },
                            containerColor = PayrollWhite
                        ) {
                            PayrollPaymentMethodCatalog.filterMethods.forEach { method ->
                                val isSelected = method.equals(selectedMethod, ignoreCase = true)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = method,
                                            color = if (isSelected) PayrollPurple else PayrollInk,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = {
                                        selectedMethod = method
                                        methodMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        PayrollDropdownPill(
                            label = when (selectedSort) {
                                "Platform reward priority" -> "Reward priority"
                                "Total payroll income priority" -> "Income priority"
                                else -> "Amount"
                            },
                            expanded = sortMenuOpen,
                            testTag = "payroll_sort_filter_pill",
                            onClick = { sortMenuOpen = true }
                        )
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                            containerColor = PayrollWhite
                        ) {
                            PayrollPaymentMethodCatalog.sortOptions.forEach { opt ->
                                val isSelected = opt == selectedSort
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = opt,
                                            color = if (isSelected) PayrollPurple else PayrollInk,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = {
                                        selectedSort = opt
                                        sortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Country routing indicator badge
                    val flagsLabel = remember(myAgent, isCeo) {
                        val flags = myAgent?.allowedCountryFlags.orEmpty()
                        when {
                            flags.isNotEmpty() -> flags.take(3).joinToString(" ")
                            isCeo -> "🌍 ALL"
                            else -> "🌍"
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFF2EEFF),
                        border = BorderStroke(1.dp, PayrollPurple.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = flagsLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = PayrollPurple,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Signature Green "Grabbing Orders Online ON" Card matching screenshot
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PayrollWhite,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, if (onlineGrabbing) PayrollGreen.copy(alpha = 0.28f) else PayrollBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    if (onlineGrabbing) listOf(Color(0xFFF2FFF6), PayrollWhite)
                                    else listOf(Color(0xFFF5F5F8), PayrollWhite)
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (onlineGrabbing) PayrollGreen else Color(0xFFB5B7C5)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = "Grabbing Orders",
                                    color = PayrollInk,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (onlineGrabbing) PayrollGreenSoft else Color(0xFFEEEEF3)
                                ) {
                                    Text(
                                        text = if (onlineGrabbing) "Online" else "Offline",
                                        color = if (onlineGrabbing) PayrollGreen else PayrollMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (onlineGrabbing) PayrollGreen else PayrollMuted)
                                )
                                Text(
                                    text = if (onlineGrabbing) {
                                        "Accepting Orders • Fee ${payrollConfig.withdrawalFeePercent}% Reward"
                                    } else {
                                        "Paused • Turn ON to grab live withdrawals"
                                    },
                                    color = PayrollInk.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Custom Green "ON" / Grey "OFF" Pill Switch matching screenshot
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (onlineGrabbing) PayrollGreen else Color(0xFFD0D3DF),
                            modifier = Modifier
                                .width(66.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !busy) { onToggleOnline(!onlineGrabbing) }
                                .testTag("payroll_online_toggle")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = if (onlineGrabbing) Arrangement.SpaceBetween else Arrangement.SpaceBetween
                            ) {
                                if (onlineGrabbing) {
                                    Text(
                                        text = "ON",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(start = 7.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                    Text(
                                        text = "OFF",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredOrders.isEmpty()) {
                    PayrollEmptyState(
                        message = if (!onlineGrabbing) "Turn Online ON to receive live orders" else "No record yet",
                        subMessage = if (onlineGrabbing) "New user withdrawals for your assigned countries will appear here instantly." else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredOrders, key = { it.id }) { order ->
                            AvailablePayrollOrderCard(
                                order = order,
                                busy = busy,
                                onGrabClick = { confirmGrabOrder = order },
                                onCopyMessage = onCopyMessage
                            )
                        }
                    }
                }
            }

            // Bottom-right signature Yellow Circular "My order" FAB matching screenshot
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 26.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PayrollYellowFab,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenMyOrders)
                        .testTag("payroll_my_order_fab")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = "My order",
                            tint = Color(0xFF1E1E24),
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "My order",
                            color = Color(0xFF1E1E24),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                if (myToPayCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = PayrollRed,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = myToPayCount.coerceAtMost(99).toString(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }

    confirmGrabOrder?.let { target ->
        val payAmt = PayrollCalculator.formatPayoutAmount(target.currencyCode, target.netLocalAmount)
        AlertDialog(
            onDismissRequest = { confirmGrabOrder = null },
            containerColor = PayrollWhite,
            title = {
                Text("Grab Payroll Order?", fontWeight = FontWeight.ExtraBold, color = PayrollInk)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Order #${target.orderNumber}",
                        fontWeight = FontWeight.Bold,
                        color = PayrollPurple,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Method: ${target.payoutMethod} (${target.countryFlag} ${target.countryName})",
                        fontSize = 13.sp,
                        color = PayrollInk
                    )
                    Text(
                        text = "You pay Host: $payAmt",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PayrollRed
                    )
                    Text(
                        text = "You receive 100% Gems on Host Confirmation: ${formatPayrollInt(target.grossGems)} Gems (includes +${formatPayrollInt(target.platformRewardGems)} Platform Reward)",
                        fontSize = 12.5.sp,
                        color = PayrollGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ord = target
                        confirmGrabOrder = null
                        onGrabOrder(ord)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PayrollGreen),
                    modifier = Modifier.testTag("payroll_confirm_grab_btn")
                ) {
                    Text("Grab Order", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmGrabOrder = null }) {
                    Text("Cancel", color = PayrollMuted)
                }
            }
        )
    }
}

@Composable
private fun AvailablePayrollOrderCard(
    order: PayrollOrder,
    busy: Boolean,
    onGrabClick: () -> Unit,
    onCopyMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val payAmountLabel = PayrollCalculator.formatPayoutAmount(order.currencyCode, order.netLocalAmount)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PayrollWhite,
        border = BorderStroke(1.dp, PayrollBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payroll_available_card_${order.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(order.countryFlag, fontSize = 18.sp)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF3EEFF)
                    ) {
                        Text(
                            text = order.payoutMethod,
                            color = PayrollPurple,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = order.countryName,
                        color = PayrollMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = formatPayrollTime(order.createdAtMillis),
                    color = PayrollMuted,
                    fontSize = 11.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Pay Host (Net after ${order.feePercent}% fee)",
                        color = PayrollMuted,
                        fontSize = 11.5.sp
                    )
                    Text(
                        text = payAmountLabel,
                        color = PayrollRed,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "You Receive (100% Gems)",
                        color = PayrollMuted,
                        fontSize = 11.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PayrollPurpleGemIcon(size = 18.dp)
                        Text(
                            text = formatPayrollInt(order.grossGems),
                            color = PayrollInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            HorizontalDivider(color = PayrollBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Host: ${order.hostName} • ID: ${order.hostLalaId.ifBlank { order.hostUid.take(8) }}",
                        color = PayrollInk,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable {
                            clipboard.setText(AnnotatedString(order.orderNumber))
                            onCopyMessage("Copied Order #${order.orderNumber}")
                        }
                    ) {
                        Text(
                            text = "Order #${order.orderNumber}",
                            color = PayrollMuted,
                            fontSize = 11.5.sp
                        )
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy Order Number",
                            tint = PayrollMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Button(
                    onClick = onGrabClick,
                    enabled = !busy,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PayrollGreen),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("payroll_grab_btn_${order.id}")
                ) {
                    Text("Grab Order", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * Screen 2: "My order" faithfully styled to match the user's attached screenshots:
 * - Date selector pill
 * - Total Income card (Total gem income + Platform Rewards + faceted gem watermark)
 * - Search Order Number field
 * - Tabs: All | To Pay (n) | Issue (n) | Host Confirming (n)
 * - Rich breakdown cards with copyable fields, receipt photo upload/preview, and 100% gem breakdown!
 */
@Composable
private fun PayrollMyOrderScreen(
    myAgent: PayrollAgentRecord?,
    myOrders: List<PayrollOrder>,
    busy: Boolean,
    onMarkOrderPaid: (PayrollOrder, Uri?, String) -> Unit,
    onReportIssue: (PayrollOrder, String) -> Unit,
    onCopyMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedDateRange by remember { mutableStateOf("All Dates") }
    var dateMenuOpen by remember { mutableStateOf(false) }
    var searchOrderQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableIntStateOf(0) } // 0=All, 1=To Pay, 2=Issue, 3=Host Confirming
    var issueDialogOrder by remember { mutableStateOf<PayrollOrder?>(null) }
    var zoomReceiptDataUrl by remember { mutableStateOf<String?>(null) }

    val dateFiltered = remember(myOrders, selectedDateRange) {
        val now = System.currentTimeMillis()
        val cutoff = when (selectedDateRange) {
            "Today" -> now - 24L * 3600L * 1000L
            "Last 7 Days" -> now - 7L * 24L * 3600L * 1000L
            "Last 30 Days" -> now - 30L * 24L * 3600L * 1000L
            else -> 0L
        }
        if (cutoff == 0L) myOrders else myOrders.filter { it.createdAtMillis >= cutoff }
    }

    val totalGemIncome = remember(dateFiltered, myAgent, selectedDateRange) {
        val fromOrders = dateFiltered.filter { it.status == "completed" }.sumOf { it.grossGems }
        if (selectedDateRange == "All Dates") maxOf(fromOrders, myAgent?.totalGemIncome ?: 0L) else fromOrders
    }
    val totalPlatformRewards = remember(dateFiltered, myAgent, selectedDateRange) {
        val fromOrders = dateFiltered.filter { it.status == "completed" }.sumOf { it.platformRewardGems }
        if (selectedDateRange == "All Dates") maxOf(fromOrders, myAgent?.totalPlatformRewards ?: 0L) else fromOrders
    }

    val toPayCount = remember(dateFiltered) { dateFiltered.count { it.status == "to_pay" } }
    val issueCount = remember(dateFiltered) { dateFiltered.count { it.status == "issue" } }
    val confirmingCount = remember(dateFiltered) { dateFiltered.count { it.status == "host_confirming" } }

    val visibleOrders = remember(dateFiltered, activeTab, searchOrderQuery) {
        val q = searchOrderQuery.trim().lowercase(Locale.US)
        dateFiltered.filter { order ->
            when (activeTab) {
                1 -> order.status == "to_pay"
                2 -> order.status == "issue"
                3 -> order.status == "host_confirming"
                else -> true
            }
        }.filter { order ->
            if (q.isBlank()) true
            else order.orderNumber.lowercase(Locale.US).contains(q) ||
                order.hostName.lowercase(Locale.US).contains(q) ||
                order.hostLalaId.lowercase(Locale.US).contains(q) ||
                order.accountNumber.lowercase(Locale.US).contains(q)
        }
    }

    Scaffold(
        containerColor = PayrollBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            PayrollTopBar(title = "My order", onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // 1. Select Date Pill
            item(key = "my_order_date") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = PayrollWhite,
                        border = BorderStroke(1.dp, PayrollBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { dateMenuOpen = true }
                            .testTag("payroll_select_date_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = PayrollInk,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (selectedDateRange == "All Dates") "Select Date" else selectedDateRange,
                                color = if (selectedDateRange == "All Dates") PayrollMuted else PayrollInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = PayrollInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = dateMenuOpen,
                        onDismissRequest = { dateMenuOpen = false },
                        containerColor = PayrollWhite
                    ) {
                        listOf("All Dates", "Today", "Last 7 Days", "Last 30 Days").forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = opt,
                                        color = if (opt == selectedDateRange) PayrollPurple else PayrollInk,
                                        fontWeight = if (opt == selectedDateRange) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                onClick = {
                                    selectedDateRange = opt
                                    dateMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            // 2. Signature "Total Income" Card matching screenshot
            item(key = "my_order_total_income") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PayrollWhite,
                    border = BorderStroke(1.dp, PayrollBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Subtle translucent purple gem watermark on bottom-right
                        PayrollPurpleGemIcon(
                            size = 96.dp,
                            alpha = 0.12f,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 12.dp, y = 14.dp)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                PayrollPurpleGemIcon(size = 20.dp)
                                Text(
                                    text = "Total Income",
                                    color = PayrollInk,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Total gem income", color = PayrollMuted, fontSize = 13.5.sp)
                                Text(
                                    text = formatPayrollInt(totalGemIncome),
                                    color = PayrollInk,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            HorizontalDivider(color = PayrollBorder.copy(alpha = 0.7f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Platform Rewards", color = PayrollMuted, fontSize = 13.5.sp)
                                Text(
                                    text = formatPayrollInt(totalPlatformRewards),
                                    color = PayrollInk,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            // 3. Search Order Number Bar
            item(key = "my_order_search") {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PayrollWhite,
                    border = BorderStroke(1.dp, PayrollBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search",
                            tint = PayrollMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchOrderQuery.isEmpty()) {
                                Text(
                                    text = "Search Order Number",
                                    color = PayrollMuted,
                                    fontSize = 13.5.sp
                                )
                            }
                            BasicTextField(
                                value = searchOrderQuery,
                                onValueChange = { searchOrderQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = PayrollInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("payroll_search_order_input")
                            )
                        }
                        if (searchOrderQuery.isNotEmpty()) {
                            IconButton(onClick = { searchOrderQuery = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = PayrollMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 4. Tabs Row: All | To Pay (n) | Issue (n) | Host Confirming (n)
            item(key = "my_order_tabs") {
                val tabLabels = listOf(
                    "All",
                    "To Pay ($toPayCount)",
                    "Issue ($issueCount)",
                    "Host Confirming ($confirmingCount)"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    tabLabels.forEachIndexed { idx, label ->
                        val selected = activeTab == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { activeTab = idx }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("payroll_my_order_tab_$idx")
                        ) {
                            Text(
                                text = label,
                                color = if (selected) PayrollPurple else PayrollInk.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 24.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) PayrollPurple else Color.Transparent)
                            )
                        }
                    }
                }
            }

            if (visibleOrders.isEmpty()) {
                item(key = "my_order_empty") {
                    PayrollEmptyState(
                        message = "No record yet",
                        subMessage = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    )
                }
            } else {
                items(visibleOrders, key = { it.id }) { order ->
                    PayrollMyOrderDetailCard(
                        order = order,
                        busy = busy,
                        onMarkPaid = onMarkOrderPaid,
                        onOpenIssueDialog = { issueDialogOrder = order },
                        onZoomReceipt = { dataUrl -> zoomReceiptDataUrl = dataUrl },
                        onCopyMessage = onCopyMessage
                    )
                }
            }
        }
    }

    issueDialogOrder?.let { target ->
        var reasonText by remember(target.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { issueDialogOrder = null },
            containerColor = PayrollWhite,
            title = { Text("Report Payout Issue", fontWeight = FontWeight.ExtraBold, color = PayrollInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Order #${target.orderNumber} will be sent straight to the CEO Admin Panel for resolution.",
                        fontSize = 12.5.sp,
                        color = PayrollMuted
                    )
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = { Text("Issue reason (e.g., Wrong account number)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ord = target
                        val msg = reasonText.trim().ifBlank { "Wrong or unreachable account number" }
                        issueDialogOrder = null
                        onReportIssue(ord, msg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PayrollRed)
                ) {
                    Text("Submit to CEO", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { issueDialogOrder = null }) {
                    Text("Cancel", color = PayrollMuted)
                }
            }
        )
    }

    zoomReceiptDataUrl?.let { dataUrl ->
        ReceiptZoomDialog(dataUrl = dataUrl, onDismiss = { zoomReceiptDataUrl = null })
    }
}

@Composable
private fun PayrollMyOrderDetailCard(
    order: PayrollOrder,
    busy: Boolean,
    onMarkPaid: (PayrollOrder, Uri?, String) -> Unit,
    onOpenIssueDialog: () -> Unit,
    onZoomReceipt: (String) -> Unit,
    onCopyMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var pickedReceiptUri by remember(order.id) { mutableStateOf<Uri?>(null) }
    var txRefInput by remember(order.id) { mutableStateOf(order.paymentTxRef) }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pickedReceiptUri = uri
    }

    val (bannerBg, bannerInk, bannerText) = when (order.status) {
        "completed" -> Triple(Color(0xFFDFF7E6), Color(0xFF147A3A), "The gems have been sent to your account")
        "to_pay" -> Triple(Color(0xFFFFF4DC), Color(0xFF9A5B00), "Pay the Host account below & upload receipt")
        "host_confirming" -> Triple(Color(0xFFEDE7FF), PayrollPurple, "Paid — Waiting for Host confirmation")
        "issue" -> Triple(Color(0xFFFFE5E5), PayrollRed, "Issue Reported (${order.issueReportedBy.uppercase(Locale.US)}) — CEO Reviewing")
        "rejected" -> Triple(Color(0xFFFFE5E5), PayrollRed, "Rejected by CEO — Refunded to Host")
        else -> Triple(Color(0xFFF1F1F7), PayrollMuted, "Status: ${order.status}")
    }

    val paidAmtStr = PayrollCalculator.formatPayoutAmount(order.currencyCode, order.netLocalAmount)
    val grossLocalEquiv = PayrollCalculator.formatPayoutAmount(order.currencyCode, order.grossLocalAmount)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PayrollWhite,
        border = BorderStroke(1.dp, PayrollBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("payroll_my_order_card_${order.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Colored Status Banner matching reference screenshot
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerBg)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = bannerText,
                    color = bannerInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Section 1: Payment Made / To Pay
                Text(
                    text = if (order.status == "to_pay") "1. Amount to pay Host" else "1. You have already paid",
                    color = PayrollInk,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.clickable {
                        clipboard.setText(AnnotatedString(String.format(Locale.US, "%.2f", order.netLocalAmount)))
                        onCopyMessage("Copied amount: $paidAmtStr")
                    }
                ) {
                    Text(
                        text = paidAmtStr,
                        color = PayrollRed,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy Amount",
                        tint = PayrollMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }

                PayrollKeyValueRow(
                    label = "Host ID",
                    value = "${order.hostName} (${order.hostLalaId.ifBlank { order.hostUid.take(8) }})",
                    copyValue = order.hostLalaId.ifBlank { order.hostUid },
                    onCopyMessage = onCopyMessage
                )
                PayrollKeyValueRow(label = "Paying method", value = order.payoutMethod)
                PayrollKeyValueRow(label = "Country", value = "${order.countryFlag} ${order.countryName}")
                PayrollKeyValueRow(
                    label = "Account holder name",
                    value = order.accountHolderName,
                    copyValue = order.accountHolderName,
                    onCopyMessage = onCopyMessage
                )
                PayrollKeyValueRow(
                    label = "Account number",
                    value = order.accountNumber,
                    copyValue = order.accountNumber,
                    onCopyMessage = onCopyMessage
                )

                // Dashed Payment Receipt Box matching screenshot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFAFAFD))
                        .padding(1.dp)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRoundRect(
                            color = Color(0xFFD5D5E2),
                            style = Stroke(
                                width = 2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Payment receipt", color = PayrollMuted, fontSize = 13.sp)
                                if (order.paidAtMillis > 0L) {
                                    Text("Payment time", color = PayrollMuted, fontSize = 12.sp)
                                    Text(
                                        text = formatPayrollTime(order.paidAtMillis),
                                        color = PayrollInk,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            val existingReceipt = order.paymentReceiptDataUrl
                            when {
                                pickedReceiptUri != null -> {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 74.dp, height = 92.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, PayrollPurple, RoundedCornerShape(10.dp))
                                            .clickable {
                                                receiptPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                    ) {
                                        LalaAsyncImage(
                                            model = pickedReceiptUri.toString(),
                                            contentDescription = "Selected receipt",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                !existingReceipt.isNullOrBlank() -> {
                                    ReceiptThumbnailView(
                                        dataUrl = existingReceipt,
                                        modifier = Modifier
                                            .size(width = 74.dp, height = 92.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onZoomReceipt(existingReceipt) }
                                    )
                                }
                                order.status == "to_pay" -> {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF1ECFF),
                                        border = BorderStroke(1.dp, PayrollPurple.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                receiptPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                            .testTag("payroll_pick_receipt_${order.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                                contentDescription = "Upload receipt",
                                                tint = PayrollPurple,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Text(
                                                text = "Add Receipt",
                                                color = PayrollPurple,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Text("No photo", color = PayrollMuted, fontSize = 12.sp)
                                }
                            }
                        }

                        if (order.status == "to_pay") {
                            OutlinedTextField(
                                value = txRefInput,
                                onValueChange = { txRefInput = it },
                                label = { Text("Transaction ID / Reference (optional)", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenIssueDialog,
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, PayrollRed),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PayrollRed),
                                    modifier = Modifier
                                        .weight(0.42f)
                                        .testTag("payroll_report_issue_${order.id}")
                                ) {
                                    Text("Report Issue", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onMarkPaid(order, pickedReceiptUri, txRefInput) },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = PayrollGreen),
                                    modifier = Modifier
                                        .weight(0.58f)
                                        .testTag("payroll_mark_paid_${order.id}")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Mark Paid", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                }
                            }
                        }
                    }
                }

                if (order.issueReason.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFF1F2),
                        border = BorderStroke(1.dp, Color(0xFFFDA4AF))
                    ) {
                        Text(
                            text = "Issue (${order.issueReportedBy}): ${order.issueReason}",
                            color = PayrollRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (order.ceoResolutionNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF2EEFF)
                    ) {
                        Text(
                            text = "CEO Note: ${order.ceoResolutionNote}",
                            color = PayrollPurple,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider(color = PayrollBorder)

                // Section 2: Gems Received (100% full withdrawal gems!)
                Text(
                    text = if (order.status == "completed") "2. You have received" else "2. You will receive (100% Gems)",
                    color = PayrollInk,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PayrollPurpleGemIcon(size = 24.dp)
                    Text(
                        text = formatPayrollInt(order.grossGems),
                        color = PayrollInk,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "≈ $grossLocalEquiv",
                        color = PayrollMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                PayrollKeyValueRow(
                    label = "Order income",
                    value = "💎 ${formatPayrollInt(order.orderIncomeGems)}"
                )
                PayrollKeyValueRow(
                    label = "Platform reward (${order.feePercent}%)",
                    value = "💎 ${formatPayrollInt(order.platformRewardGems)}"
                )
                PayrollKeyValueRow(
                    label = "Order number",
                    value = order.orderNumber,
                    copyValue = order.orderNumber,
                    onCopyMessage = onCopyMessage
                )
            }
        }
    }
}

@Composable
private fun PayrollKeyValueRow(
    label: String,
    value: String,
    copyValue: String? = null,
    onCopyMessage: ((String) -> Unit)? = null
) {
    val clipboard = LocalClipboardManager.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = PayrollMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(end = 10.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = if (copyValue != null) {
                Modifier.clickable {
                    clipboard.setText(AnnotatedString(copyValue))
                    onCopyMessage?.invoke("Copied $label: $copyValue")
                }
            } else Modifier
        ) {
            Text(
                text = value,
                color = PayrollInk,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (copyValue != null) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = PayrollMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun PayrollDropdownPill(
    label: String,
    expanded: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = PayrollWhite,
        border = BorderStroke(1.dp, if (expanded) PayrollPurple else Color(0xFFD2D2DF)),
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = PayrollInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = PayrollInk,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun PayrollEmptyState(
    message: String,
    subMessage: String?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFFECEBF5),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = Color(0xFFB3B0C9),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Text(
                text = message,
                color = PayrollMuted,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            if (!subMessage.isNullOrBlank()) {
                Text(
                    text = subMessage,
                    color = PayrollMuted.copy(alpha = 0.8f),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
internal fun PayrollPurpleGemIcon(
    size: Dp = 20.dp,
    alpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val outer = Path().apply {
            moveTo(w * 0.50f, h * 0.05f)
            lineTo(w * 0.90f, h * 0.28f)
            lineTo(w * 0.95f, h * 0.56f)
            lineTo(w * 0.76f, h * 0.86f)
            lineTo(w * 0.50f, h * 0.96f)
            lineTo(w * 0.24f, h * 0.86f)
            lineTo(w * 0.05f, h * 0.56f)
            lineTo(w * 0.10f, h * 0.28f)
            close()
        }
        drawPath(
            path = outer,
            brush = Brush.linearGradient(
                listOf(
                    Color(0xFFFFC1F5).copy(alpha = alpha),
                    Color(0xFFE032DF).copy(alpha = alpha),
                    Color(0xFF8E14D8).copy(alpha = alpha)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        val inner = Path().apply {
            moveTo(w * 0.50f, h * 0.22f)
            lineTo(w * 0.74f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.78f)
            lineTo(w * 0.26f, h * 0.50f)
            close()
        }
        drawPath(
            path = inner,
            color = Color.White.copy(alpha = 0.34f * alpha)
        )
    }
}

@Composable
internal fun ReceiptThumbnailView(
    dataUrl: String,
    modifier: Modifier = Modifier
) {
    val bmp: ImageBitmap? = remember(dataUrl) { decodeDataUrlBitmap(dataUrl) }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = "Payment receipt",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        LalaAsyncImage(
            model = dataUrl,
            contentDescription = "Payment receipt",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@Composable
internal fun ReceiptZoomDialog(
    dataUrl: String,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141220)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Payment Receipt Proof", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                ReceiptThumbnailView(
                    dataUrl = dataUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 460.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    }
}

internal fun decodeDataUrlBitmap(dataUrl: String): ImageBitmap? {
    val commaIdx = dataUrl.indexOf(',')
    if (!dataUrl.startsWith("data:image") || commaIdx < 0) return null
    return runCatching {
        val raw = Base64.decode(dataUrl.substring(commaIdx + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(raw, 0, raw.size)?.asImageBitmap()
    }.getOrNull()
}

internal fun formatPayrollInt(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)

internal fun formatPayrollTime(millis: Long): String {
    if (millis <= 0L) return "Just now"
    return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))
}

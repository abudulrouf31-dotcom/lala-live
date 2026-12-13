package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.policy.ExchangeTransactionRecord
import com.example.data.policy.PaymentMethodPolicyConfig
import com.example.data.policy.PlatformPolicyConfig
import com.example.data.policy.WithdrawalPolicyConfig
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val IncomeBgWhite = Color(0xFFFFFFFF)
internal val IncomeSoftBlush = Color(0xFFFFF5FA)
internal val IncomeSoftLavender = Color(0xFFF6F1FF)
internal val IncomeCardBorder = Color(0xFFECE6F6)
internal val IncomePurple = Color(0xFF7B3FE4)
internal val IncomePurpleLight = Color(0xFFB57CFF)
internal val IncomePinkAccent = Color(0xFFF37EE0)
internal val IncomeTextPrimary = Color(0xFF1A1526)
internal val IncomeTextSecondary = Color(0xFF6B647A)
internal val IncomeTextMuted = Color(0xFF9C94AC)
internal val IncomeGreen = Color(0xFF16A34A)
internal val IncomeAmber = Color(0xFFD97706)
internal val IncomeDanger = Color(0xFFDC2626)

internal fun formatIncomeComma(value: Long): String =
    NumberFormat.getNumberInstance(Locale.US).format(value)

internal fun formatIncomeDate(millis: Long): String {
    if (millis <= 0L) return "Just now"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))
}

internal fun effectivePaymentMethods(policy: PlatformPolicyConfig): List<PaymentMethodPolicyConfig> {
    val active = policy.withdrawalPolicy.paymentMethods.filter { it.enabled }
    val defaults = WithdrawalPolicyConfig.defaultPaymentMethods()
    val byId = LinkedHashMap<String, PaymentMethodPolicyConfig>()
    // Guarantee USDT (Binance) & USDT Binance Pay are always available up front even if older Firestore doc predates them
    defaults.filter { it.methodId == "usdt_binance" || it.methodId == "usdt_binance_pay" }
        .forEach { d -> byId[d.methodId] = active.firstOrNull { it.methodId == d.methodId } ?: d }
    active.forEach { byId[it.methodId] = it }
    if (byId.isEmpty()) defaults.forEach { byId[it.methodId] = it }
    return byId.values.toList()
}

/**
 * Crisp HD Tether (USDT) emerald-green vector emblem.
 */
@Composable
internal fun UsdtTetherLogo(size: Dp = 28.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = minOf(w, h) / 2f
        drawCircle(
            brush = Brush.linearGradient(
                listOf(Color(0xFF2EC492), Color(0xFF26A17B), Color(0xFF1B8061)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            radius = r
        )
        // Top horizontal bar of T
        val stroke = w * 0.115f
        drawLine(
            color = Color.White,
            start = Offset(w * 0.25f, h * 0.30f),
            end = Offset(w * 0.75f, h * 0.30f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Vertical stem of T
        drawLine(
            color = Color.White,
            start = Offset(w * 0.50f, h * 0.30f),
            end = Offset(w * 0.50f, h * 0.78f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Characteristic Tether horizontal ellipse ring
        drawOval(
            color = Color.White,
            topLeft = Offset(w * 0.20f, h * 0.43f),
            size = androidx.compose.ui.geometry.Size(w * 0.60f, h * 0.19f),
            style = Stroke(width = w * 0.07f)
        )
    }
}

/**
 * Crisp HD Binance gold diamond vector emblem.
 */
@Composable
internal fun BinanceDiamondLogo(size: Dp = 28.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = minOf(w, h) / 2f
        drawCircle(color = Color(0xFF181A20), radius = r)
        val gold = Color(0xFFF3BA2F)
        // Center small diamond
        val centerD = Path().apply {
            moveTo(w * 0.50f, h * 0.41f)
            lineTo(w * 0.59f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.59f)
            lineTo(w * 0.41f, h * 0.50f)
            close()
        }
        drawPath(centerD, color = gold)
        // Top chevron
        val topChevron = Path().apply {
            moveTo(w * 0.31f, h * 0.41f)
            lineTo(w * 0.50f, h * 0.22f)
            lineTo(w * 0.69f, h * 0.41f)
            lineTo(w * 0.61f, h * 0.41f)
            lineTo(w * 0.50f, h * 0.30f)
            lineTo(w * 0.39f, h * 0.41f)
            close()
        }
        drawPath(topChevron, color = gold)
        // Bottom chevron
        val botChevron = Path().apply {
            moveTo(w * 0.31f, h * 0.59f)
            lineTo(w * 0.50f, h * 0.78f)
            lineTo(w * 0.69f, h * 0.59f)
            lineTo(w * 0.61f, h * 0.59f)
            lineTo(w * 0.50f, h * 0.70f)
            lineTo(w * 0.39f, h * 0.59f)
            close()
        }
        drawPath(botChevron, color = gold)
        // Left & right wing diamonds
        val leftD = Path().apply {
            moveTo(w * 0.25f, h * 0.44f)
            lineTo(w * 0.31f, h * 0.50f)
            lineTo(w * 0.25f, h * 0.56f)
            lineTo(w * 0.19f, h * 0.50f)
            close()
        }
        val rightD = Path().apply {
            moveTo(w * 0.75f, h * 0.44f)
            lineTo(w * 0.81f, h * 0.50f)
            lineTo(w * 0.75f, h * 0.56f)
            lineTo(w * 0.69f, h * 0.50f)
            close()
        }
        drawPath(leftD, color = gold)
        drawPath(rightD, color = gold)
    }
}

/**
 * Payment rail logo badge supporting USDT (Binance), USDT Binance Pay, USDT TRC20 & local rails.
 */
@Composable
internal fun PaymentRailLogo(methodId: String, size: Dp = 32.dp) {
    when {
        methodId == "usdt_binance_pay" -> {
            Box(modifier = Modifier.width(size + 12.dp).height(size), contentAlignment = Alignment.CenterStart) {
                UsdtTetherLogo(size = size * 0.90f)
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    BinanceDiamondLogo(size = size * 0.82f)
                }
            }
        }
        methodId == "usdt_binance" -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                UsdtTetherLogo(size = size)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(size * 0.48f)
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(1.dp)
                ) {
                    BinanceDiamondLogo(size = size * 0.44f)
                }
            }
        }
        methodId.startsWith("usdt") -> UsdtTetherLogo(size = size)
        else -> {
            val bg = when (methodId) {
                "jazzcash" -> Color(0xFFDC2626)
                "easypaisa" -> Color(0xFF16A34A)
                "gcash" -> Color(0xFF007DFF)
                "upi_india" -> Color(0xFFEA580C)
                "momo_vn" -> Color(0xFFA50064)
                "pix_br" -> Color(0xFF00B4A6)
                "epay" -> Color(0xFF2563EB)
                else -> IncomePurple
            }
            Surface(shape = CircleShape, color = bg.copy(alpha = 0.14f), modifier = Modifier.size(size)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = methodId,
                        tint = bg,
                        modifier = Modifier.size(size * 0.56f)
                    )
                }
            }
        }
    }
}

/**
 * Full-HD Country & Withdrawal Account Binding Bottom Sheet.
 * Supports ALL countries + USDT (Binance) & USDT Binance Pay logos + local country rails.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BindWithdrawalAccountSheet(
    policy: PlatformPolicyConfig,
    selectedCountry: CountryInfo,
    initialMethodId: String,
    initialAccount: String,
    initialHolder: String,
    onSelectCountry: (CountryInfo) -> Unit,
    onSaveAccount: (country: CountryInfo, method: PaymentMethodPolicyConfig, account: String, holder: String) -> Unit,
    onDismiss: () -> Unit
) {
    val allMethods = remember(policy) { effectivePaymentMethods(policy) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var countrySearch by remember { mutableStateOf("") }
    var chosenMethodId by remember(initialMethodId, allMethods) {
        mutableStateOf(
            allMethods.firstOrNull { it.methodId == initialMethodId }?.methodId
                ?: allMethods.firstOrNull()?.methodId
                ?: "usdt_binance"
        )
    }
    var accountInput by remember(initialAccount) { mutableStateOf(initialAccount) }
    var holderInput by remember(initialHolder) { mutableStateOf(initialHolder) }

    val filteredCountries = remember(countrySearch) {
        val q = countrySearch.trim().lowercase()
        if (q.isEmpty()) CountryCatalog.allCountries
        else CountryCatalog.allCountries.filter {
            it.name.lowercase().contains(q) || it.isoCode.lowercase().contains(q) || it.currencyCode.lowercase().contains(q)
        }
    }

    val methodsForCountry = remember(allMethods, selectedCountry) {
        val cName = selectedCountry.name.lowercase()
        val cCur = selectedCountry.currencyCode.uppercase()
        allMethods.sortedByDescending { m ->
            when {
                m.methodId == "usdt_binance" -> 100
                m.methodId == "usdt_binance_pay" -> 95
                m.region.lowercase() == cName || m.currencyCode.uppercase() == cCur -> 80
                m.region.equals("Global", ignoreCase = true) -> 50
                else -> 10
            }
        }
    }
    val chosenMethod = methodsForCountry.firstOrNull { it.methodId == chosenMethodId } ?: methodsForCountry.first()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = IncomeBgWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showCountryPicker) "Select Country / Region" else "Bind Withdrawal Method",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = IncomeTextPrimary
                )
                IconButton(onClick = { if (showCountryPicker) showCountryPicker = false else onDismiss() }) {
                    Icon(
                        imageVector = if (showCountryPicker) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = IncomeTextSecondary
                    )
                }
            }

            if (showCountryPicker) {
                OutlinedTextField(
                    value = countrySearch,
                    onValueChange = { countrySearch = it },
                    modifier = Modifier.fillMaxWidth().testTag("withdrawal_country_search"),
                    placeholder = { Text("Search any country or currency (e.g. Pakistan, UAE, US)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = IncomePurple) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IncomePurple,
                        unfocusedBorderColor = IncomeCardBorder
                    )
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredCountries, key = { it.isoCode }) { country ->
                        val isSel = country.isoCode == selectedCountry.isoCode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) IncomeSoftLavender else Color(0xFFFAFAFC),
                            border = BorderStroke(1.dp, if (isSel) IncomePurple else IncomeCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCountry(country)
                                    showCountryPicker = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(country.flag, fontSize = 20.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(country.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = IncomeTextPrimary)
                                    Text("${country.isoCode} • ${country.currencyCode}", fontSize = 11.sp, color = IncomeTextSecondary)
                                }
                                if (isSel) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = IncomePurple)
                                }
                            }
                        }
                    }
                }
            } else {
                // Country Selector Row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeSoftBlush,
                    border = BorderStroke(1.dp, IncomePinkAccent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_country_picker_row")
                        .clickable { showCountryPicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(selectedCountry.flag, fontSize = 22.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Country / Region", fontSize = 11.sp, color = IncomeTextSecondary)
                            Text(
                                "${selectedCountry.name} (${selectedCountry.currencyCode})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = IncomeTextPrimary
                            )
                        }
                        Text("Change >", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IncomePurple)
                    }
                }

                Text("Choose Payout Channel", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary)

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(methodsForCountry, key = { it.methodId }) { method ->
                        val isSel = method.methodId == chosenMethod.methodId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSel) IncomeSoftLavender else Color(0xFFFAF9FC),
                            border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) IncomePurple else IncomeCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payout_method_${method.methodId}")
                                .clickable { chosenMethodId = method.methodId }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PaymentRailLogo(method.methodId, size = 32.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(method.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IncomeTextPrimary)
                                        if (method.methodId == "usdt_binance" || method.methodId == "usdt_binance_pay") {
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
                                                Text(
                                                    "Recommended",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFB45309),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "Fee ${method.feePercent}% (min ${method.minFeeUsd}u) • Tax ${method.taxPercent}% • ${method.slaLabel}",
                                        fontSize = 11.sp,
                                        color = IncomeTextSecondary
                                    )
                                }
                                RadioButton(
                                    selected = isSel,
                                    onClick = { chosenMethodId = method.methodId },
                                    colors = RadioButtonDefaults.colors(selectedColor = IncomePurple)
                                )
                            }
                        }
                    }
                }

                val accountPlaceholder = when (chosenMethod.methodId) {
                    "usdt_binance" -> "Enter Binance USDT TRC20 / BEP20 Address"
                    "usdt_binance_pay" -> "Enter Binance Pay ID or Binance Email"
                    "usdt_trc20" -> "Enter TRC20 Wallet Address (starts with T...)"
                    else -> "Enter ${chosenMethod.displayName} Account / IBAN / Number"
                }

                OutlinedTextField(
                    value = accountInput,
                    onValueChange = { accountInput = it },
                    modifier = Modifier.fillMaxWidth().testTag("bind_account_input"),
                    label = { Text(accountPlaceholder, fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IncomePurple,
                        unfocusedBorderColor = IncomeCardBorder
                    )
                )

                OutlinedTextField(
                    value = holderInput,
                    onValueChange = { holderInput = it },
                    modifier = Modifier.fillMaxWidth().testTag("bind_holder_input"),
                    label = { Text("Account Holder / Beneficiary Name (Optional)", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IncomePurple,
                        unfocusedBorderColor = IncomeCardBorder
                    )
                )

                val valid = accountInput.trim().length >= 3
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(
                            if (valid) Brush.horizontalGradient(listOf(IncomePinkAccent, IncomePurple))
                            else Brush.horizontalGradient(listOf(Color(0xFFE7C7F7), Color(0xFFD4C6F7)))
                        )
                        .testTag("save_bound_withdrawal_button")
                        .clickable(enabled = valid) {
                            onSaveAccount(selectedCountry, chosenMethod, accountInput.trim(), holderInput.trim())
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Save & Bind Account", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

/**
 * Withdrawal Progress Modal Bottom Sheet showing all submitted withdrawals with live 6-status badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WithdrawalProgressSheet(
    withdrawals: List<WithdrawalRequest>,
    gemsPerUsd: Long,
    onOpenCustomerService: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = IncomeBgWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Withdrawal Progress", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)
                TextButton(onClick = { onDismiss(); onOpenCustomerService() }) {
                    Text("Customer Service", color = IncomePurple, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }

            if (withdrawals.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = IncomeSoftLavender,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = IncomePurple, modifier = Modifier.size(34.dp))
                        Text("No withdrawal requests yet", fontWeight = FontWeight.Bold, color = IncomeTextPrimary)
                        Text("Your cash withdrawals will appear here with real-time payout status.", fontSize = 12.sp, color = IncomeTextSecondary)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(withdrawals, key = { it.id.ifBlank { "${it.createdAtMillis}_${it.amountPoints}" } }) { w ->
                        val usdGross = if (w.grossUsd > 0.0) w.grossUsd else w.amountPoints.toDouble() / gemsPerUsd.coerceAtLeast(1L)
                        val usdNet = if (w.netUsd > 0.0) w.netUsd else usdGross
                        val ts = w.createdAt?.toDate()?.time ?: w.createdAtMillis
                        val (badgeBg, badgeFg, statusLabel) = when (w.status.lowercase()) {
                            "paid", "completed" -> Triple(Color(0xFFDCFCE7), IncomeGreen, "Paid")
                            "rejected" -> Triple(Color(0xFFFEE2E2), IncomeDanger, "Rejected (Refunded)")
                            "processing" -> Triple(Color(0xFFDBEAFE), Color(0xFF1D4ED8), "Processing")
                            "approved" -> Triple(Color(0xFFEDE9FE), IncomePurple, "Approved")
                            "under_review" -> Triple(Color(0xFFFEF3C7), IncomeAmber, "Under Review")
                            else -> Triple(Color(0xFFFEF3C7), IncomeAmber, "Pending")
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFAF9FC),
                            border = BorderStroke(1.dp, IncomeCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PaymentRailLogo(w.methodId.ifBlank { w.payoutMethod.lowercase() }, size = 26.dp)
                                        Text(w.payoutMethod, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IncomeTextPrimary)
                                    }
                                    Surface(shape = RoundedCornerShape(99.dp), color = badgeBg) {
                                        Text(
                                            statusLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${formatIncomeComma(w.amountPoints)} Gems ($${"%.2f".format(usdGross)})",
                                        fontSize = 12.sp,
                                        color = IncomeTextSecondary
                                    )
                                    Text(
                                        "Arrived $${"%.2f".format(usdNet)} USD",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IncomeTextPrimary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        listOfNotNull(w.countryName.takeIf { it.isNotBlank() }, w.accountHint.takeIf { it.isNotBlank() }).joinToString(" • "),
                                        fontSize = 11.sp,
                                        color = IncomeTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(formatIncomeDate(ts), fontSize = 11.sp, color = IncomeTextMuted)
                                }
                                if (!w.reviewNote.isNullOrBlank()) {
                                    Text("Note: ${w.reviewNote}", fontSize = 11.sp, color = IncomePurple)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal enum class IncomeHistoryCategory(val label: String) {
    ALL("All Types"),
    GIFTING("Gifting"),
    RECHARGE("Recharge"),
    VIDEO_CALLS("Video calls"),
    TASKS("Tasks"),
    AGENCY_COMMISSION("Agency commission"),
    REWARDS("Rewards"),
    EXCHANGE("Exchange"),
    WITHDRAW("Withdraw")
}

private data class UnifiedIncomeRecord(
    val id: String,
    val category: IncomeHistoryCategory,
    val title: String,
    val subtitle: String,
    val amountDisplay: String,
    val currencyLine: String,
    val isPositive: Boolean,
    val timestampMillis: Long,
    val statusBadge: String
)

/**
 * Full-HD Income, Gifting, Exchange & Coin Details History Screen
 * Opened via top-right History icon or "See details >" on the My Income card.
 */
@Composable
internal fun MyIncomeHistoryOverlay(
    profile: UserProfile?,
    policy: PlatformPolicyConfig,
    diamondLedger: List<DiamondLedgerEntry>,
    exchangeHistory: List<ExchangeTransactionRecord>,
    withdrawals: List<WithdrawalRequest>,
    walletTransactions: List<WalletTransaction>,
    initialCategory: IncomeHistoryCategory = IncomeHistoryCategory.ALL,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val gemsPerUsd = policy.withdrawalPolicy.gemsPerUsd.coerceAtLeast(1L)
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }

    val totalAvailableGems = (profile?.withdrawalDiamonds ?: 0L)
        .coerceAtLeast(profile?.rewardPointsBalance ?: 0L)
        .coerceAtLeast(profile?.pointsBalance ?: 0L)
    val totalIncomeGems = (profile?.totalEarnedDiamonds ?: 0L).coerceAtLeast(totalAvailableGems)
    val totalIncomeUsd = totalIncomeGems.toDouble() / gemsPerUsd.toDouble()
    val totalGiftingGems = remember(diamondLedger) { diamondLedger.sumOf { it.diamondsAwarded } }
    val totalGiftingCoins = remember(diamondLedger) { diamondLedger.sumOf { it.coinsSpent } }
    val totalGiftingUsd = totalGiftingGems.toDouble() / gemsPerUsd.toDouble()

    val unifiedRows = remember(diamondLedger, exchangeHistory, withdrawals, walletTransactions, gemsPerUsd) {
        val list = mutableListOf<UnifiedIncomeRecord>()
        val coveredGiftIds = HashSet<String>()
        val coveredExIds = HashSet<String>()
        val coveredWdIds = HashSet<String>()

        diamondLedger.forEach { d ->
            if (d.giftTxId.isNotBlank()) coveredGiftIds.add(d.giftTxId)
            val usdVal = d.diamondsAwarded.toDouble() / gemsPerUsd.toDouble()
            val ts = d.createdAt?.toDate()?.time ?: d.createdAtMillis
            list.add(
                UnifiedIncomeRecord(
                    id = "dl_${d.id}",
                    category = IncomeHistoryCategory.GIFTING,
                    title = "${d.giftEmoji} ${d.quantity}× ${d.giftName.ifBlank { "Gift" }} from ${d.senderName.ifBlank { "Supporter" }}",
                    subtitle = "Coin value: ${formatIncomeComma(d.coinsSpent)} Coins • Host share ${d.receiverRewardPercent}%",
                    amountDisplay = "+${formatIncomeComma(d.diamondsAwarded)} Gems",
                    currencyLine = "≈ $${"%.2f".format(usdVal)} USD",
                    isPositive = true,
                    timestampMillis = ts,
                    statusBadge = "Gifting"
                )
            )
        }

        exchangeHistory.forEach { ex ->
            coveredExIds.add(ex.id)
            val destLabel = if (ex.targetWalletType == "agency_tradable_coins") "Agent wallet (Tradable)" else "User wallet"
            list.add(
                UnifiedIncomeRecord(
                    id = "ex_${ex.id}",
                    category = IncomeHistoryCategory.EXCHANGE,
                    title = "Exchanged to $destLabel",
                    subtitle = "Spent ${formatIncomeComma(ex.gemsSpent)} Gems • Ratio 1:${"%.2f".format(ex.appliedMultiplier)}",
                    amountDisplay = "+${formatIncomeComma(ex.coinsCredited)} Coins",
                    currencyLine = "≈ $${"%.2f".format(ex.gemsSpent.toDouble() / gemsPerUsd)} USD",
                    isPositive = true,
                    timestampMillis = ex.createdAtMillis,
                    statusBadge = "Exchange"
                )
            )
        }

        withdrawals.forEach { w ->
            coveredWdIds.add(w.id)
            val grossUsd = if (w.grossUsd > 0.0) w.grossUsd else w.amountPoints.toDouble() / gemsPerUsd.toDouble()
            val netUsd = if (w.netUsd > 0.0) w.netUsd else grossUsd
            val ts = w.createdAt?.toDate()?.time ?: w.createdAtMillis
            list.add(
                UnifiedIncomeRecord(
                    id = "wd_${w.id}",
                    category = IncomeHistoryCategory.WITHDRAW,
                    title = "Withdraw via ${w.payoutMethod}",
                    subtitle = listOfNotNull(
                        w.countryName.takeIf { it.isNotBlank() },
                        w.accountHint.takeIf { it.isNotBlank() },
                        "Arrived $${"%.2f".format(netUsd)} USD"
                    ).joinToString(" • "),
                    amountDisplay = "-${formatIncomeComma(w.amountPoints)} Gems",
                    currencyLine = "$${"%.2f".format(grossUsd)} USD • ${w.status.replace('_', ' ').uppercase()}",
                    isPositive = false,
                    timestampMillis = ts,
                    statusBadge = "Withdraw"
                )
            )
        }

        walletTransactions.forEach { tx ->
            if (tx.type == "gift_received" && tx.targetId != null && coveredGiftIds.contains(tx.targetId)) return@forEach
            if (tx.type == "point_exchange" && (coveredExIds.contains(tx.id) || (tx.targetId != null && coveredExIds.contains(tx.targetId)))) return@forEach
            if (tx.type == "withdrawal" && (coveredWdIds.contains(tx.id) || (tx.targetId != null && coveredWdIds.contains(tx.targetId)))) return@forEach

            val cat = when (tx.type.lowercase()) {
                "gift_received", "gift_sent" -> IncomeHistoryCategory.GIFTING
                "coin_topup", "coin_recharge", "admin_adjust" -> IncomeHistoryCategory.RECHARGE
                "video_call" -> IncomeHistoryCategory.VIDEO_CALLS
                "task_reward" -> IncomeHistoryCategory.TASKS
                "agency_commission", "salary_payout" -> IncomeHistoryCategory.AGENCY_COMMISSION
                "reward_claim", "event_reward", "redeem_code" -> IncomeHistoryCategory.REWARDS
                "point_exchange" -> IncomeHistoryCategory.EXCHANGE
                "withdrawal" -> IncomeHistoryCategory.WITHDRAW
                else -> IncomeHistoryCategory.REWARDS
            }
            val positive = tx.direction.equals("gain", ignoreCase = true)
            val unit = if (tx.accountType.contains("Coin", ignoreCase = true) || tx.accountType.contains("Agent", ignoreCase = true)) "Coins" else "Gems"
            val usdEq = tx.amount.toDouble() / gemsPerUsd.toDouble()
            list.add(
                UnifiedIncomeRecord(
                    id = "wt_${tx.id}",
                    category = cat,
                    title = tx.title.ifBlank { cat.label },
                    subtitle = "${tx.accountType} • Balance after: ${formatIncomeComma(tx.balanceAfter)}",
                    amountDisplay = "${if (positive) "+" else "-"}${formatIncomeComma(tx.amount)} $unit",
                    currencyLine = "≈ $${"%.2f".format(usdEq)} USD",
                    isPositive = positive,
                    timestampMillis = tx.createdAt?.toDate()?.time ?: 0L,
                    statusBadge = cat.label
                )
            )
        }

        list.sortedByDescending { it.timestampMillis }
    }

    val visibleRows = remember(unifiedRows, selectedCategory) {
        if (selectedCategory == IncomeHistoryCategory.ALL) unifiedRows
        else unifiedRows.filter { it.category == selectedCategory }
    }

    Scaffold(
        containerColor = IncomeBgWhite,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = IncomeBgWhite) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("income_history_back")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = IncomeTextPrimary)
                    }
                    Text(
                        text = "Income & Coin Details",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = IncomeTextPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.size(48.dp))
                }
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item {
                // Total Income + Gifting Received in Dollars Summary Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFFFF1FA), Color(0xFFF3EBFF), Color(0xFFFFF7FB))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeFacetedGemIcon(size = 20.dp)
                            Text("Total Income", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextSecondary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "$${"%.2f".format(totalIncomeUsd)} USD",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    color = IncomeTextPrimary
                                )
                                Text(
                                    text = "${formatIncomeComma(totalIncomeGems)} Gems earned total",
                                    fontSize = 12.sp,
                                    color = IncomeTextSecondary
                                )
                            }
                            Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.85f)) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text("Gifting Received", fontSize = 11.sp, color = IncomeTextSecondary)
                                    Text(
                                        "$${"%.2f".format(totalGiftingUsd)} USD",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IncomePurple
                                    )
                                    Text(
                                        "${formatIncomeComma(totalGiftingCoins)} Coins gifted",
                                        fontSize = 10.sp,
                                        color = IncomeTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                // "All Types" Filter Strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(IncomeHistoryCategory.entries, key = { it.name }) { cat ->
                        val active = cat == selectedCategory
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (active) IncomePurple else Color(0xFFF5F3F9),
                            border = BorderStroke(1.dp, if (active) IncomePurple else IncomeCardBorder),
                            modifier = Modifier
                                .testTag("history_filter_${cat.name.lowercase()}")
                                .clickable { selectedCategory = cat }
                        ) {
                            Text(
                                text = cat.label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else IncomeTextPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (visibleRows.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFAF9FC),
                        border = BorderStroke(1.dp, IncomeCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = IncomeTextMuted, modifier = Modifier.size(34.dp))
                            Text("No ${selectedCategory.label.lowercase()} records yet", fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary)
                            Text("Received gifts, agency commissions, exchanges, and withdrawals appear here automatically.", fontSize = 12.sp, color = IncomeTextSecondary)
                        }
                    }
                }
            } else {
                items(visibleRows, key = { it.id }) { row ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFCFBFE),
                        border = BorderStroke(1.dp, IncomeCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = IncomeSoftLavender) {
                                        Text(
                                            row.statusBadge,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = IncomePurple,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(formatIncomeDate(row.timestampMillis), fontSize = 11.sp, color = IncomeTextMuted)
                                }
                                Text(
                                    row.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = IncomeTextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    row.subtitle,
                                    fontSize = 11.sp,
                                    color = IncomeTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    row.amountDisplay,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (row.isPositive) IncomeGreen else IncomeTextPrimary
                                )
                                Text(
                                    row.currencyLine,
                                    fontSize = 11.sp,
                                    color = IncomeTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

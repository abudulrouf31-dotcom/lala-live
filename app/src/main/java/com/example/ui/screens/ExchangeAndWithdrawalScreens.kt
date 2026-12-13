package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserProfile
import com.example.data.WalletTransaction
import com.example.data.WithdrawalRequest
import com.example.data.policy.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ExObsidian = Color(0xFF0A0912)
private val ExCard = Color(0xFF151221)
private val ExGold = Color(0xFFF5C451)
private val ExGoldSoft = Color(0xFFFFE6A3)
private val ExPurple = Color(0xFF8B5CF6)
private val ExEmerald = Color(0xFF22C55E)
private val ExAmber = Color(0xFFF59E0B)
private val ExCrimson = Color(0xFFEF4444)
private val ExMuted = Color(0xFFA8A3BA)

private fun fmtPolicyNum(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

/**
 * Tiered Coins & Gems Exchange Center + Role-Based Top-Up Rates + Income Details Filter Sheet.
 * Supports converting Gems into either:
 * 1) User Wallet Coins, or
 * 2) Agency Wallet Tradable Coins
 * using CEO-configured tiered exchange multipliers (e.g. 1:0.94, 1:0.96, 1:0.99).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TieredExchangeCenterScreen(
    profile: UserProfile?,
    availableGems: Long,
    availableCoins: Long,
    policy: PlatformPolicyConfig,
    exchangeHistory: List<ExchangeTransactionRecord>,
    walletTransactions: List<WalletTransaction>,
    onExecuteExchange: (gemsAmount: Long, targetWalletType: String) -> Unit,
    onOpenDiamondWallet: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var targetWallet by remember { mutableStateOf("user_coins") } // user_coins | agency_tradable_coins
    var gemsInput by remember { mutableStateOf("") }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showIncomeDetailsSheet by remember { mutableStateOf(false) }

    val parsedGems = gemsInput.toLongOrNull() ?: 0L
    val liveQuoteResult = remember(parsedGems, availableGems, targetWallet, policy) {
        if (parsedGems <= 0L) null
        else PlatformPolicyEngine.computeTieredGemToCoinExchange(
            gemsToExchange = parsedGems,
            availableGems = availableGems,
            targetWalletType = targetWallet,
            config = policy
        )
    }

    Scaffold(
        containerColor = ExObsidian,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF120F1E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = ExGold
                ),
                title = { Text("LALA Exchange & Top-Up Rates", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("exchange_center_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { showIncomeDetailsSheet = true },
                        modifier = Modifier.testTag("exchange_open_income_details")
                    ) {
                        Text("Income Details", color = ExGold, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Balances Card (Coins vs Gems)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF2E1256), Color(0xFF1A1032), Color(0xFF3A270B))))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("AVAILABLE GEMS", fontSize = 10.sp, color = ExGoldSoft, fontWeight = FontWeight.Bold)
                                Text("${fmtPolicyNum(availableGems)} 💎", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("SPENDABLE COINS", fontSize = 10.sp, color = ExGoldSoft, fontWeight = FontWeight.Bold)
                                Text("${fmtPolicyNum(availableCoins)} 🪙", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = ExGold)
                            }
                        }
                        Text(
                            text = "Policy v${policy.version} • Min Exchange: ${fmtPolicyNum(policy.exchangePolicy.minExchangeGems)} Gems • Fee: ${policy.exchangePolicy.exchangeFeePercent}%",
                            fontSize = 11.sp,
                            color = ExMuted
                        )
                    }
                }
            }

            // 2. Destination Wallet Picker + Input + Live Breakdown
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ExCard,
                    border = BorderStroke(1.dp, ExGold.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Convert Gems to Coins", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = ExGold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = targetWallet == "user_coins",
                                onClick = { targetWallet = "user_coins" },
                                label = { Text("User Wallet Coins", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).testTag("exchange_target_user_coins")
                            )
                            FilterChip(
                                selected = targetWallet == "agency_tradable_coins",
                                onClick = { targetWallet = "agency_tradable_coins" },
                                label = { Text("Agency Tradable", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f).testTag("exchange_target_agency_coins")
                            )
                        }

                        // Quick preset chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(10_000L, 100_000L, 500_000L, 1_000_000L, 10_000_000L)) { preset ->
                                AssistChip(
                                    onClick = { gemsInput = preset.toString() },
                                    label = { Text(fmtPolicyNum(preset), fontSize = 11.sp, color = ExGoldSoft) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = gemsInput,
                            onValueChange = { gemsInput = it.filter(Char::isDigit) },
                            label = { Text("Gems to Convert (Avail: ${fmtPolicyNum(availableGems)})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ExGold,
                                unfocusedBorderColor = ExGold.copy(alpha = 0.35f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("exchange_gems_input")
                        )

                        // Live Quote Preview
                        liveQuoteResult?.onSuccess { quote ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ExEmerald.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, ExEmerald.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("LIVE EXCHANGE PREVIEW", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ExEmerald)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Matched Tier", fontSize = 12.sp, color = ExMuted)
                                        Text("${quote.tierLabel} (1 : ${quote.appliedMultiplier})", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Exchange Fee", fontSize = 12.sp, color = ExMuted)
                                        Text("${fmtPolicyNum(quote.feeGems)} Gems", fontSize = 12.sp, color = ExAmber)
                                    }
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("You Will Receive", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text("+${fmtPolicyNum(quote.coinsOutput)} Coins", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = ExGold)
                                    }
                                }
                            }
                        }?.onFailure { err ->
                            Text(err.message ?: "Invalid exchange amount", fontSize = 11.5.sp, color = ExCrimson)
                        }

                        Button(
                            onClick = { showConfirmDialog = true },
                            enabled = liveQuoteResult?.isSuccess == true,
                            colors = ButtonDefaults.buttonColors(containerColor = ExGold, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("exchange_confirm_btn")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Convert Gems Now", fontWeight = FontWeight.ExtraBold)
                        }

                        OutlinedButton(
                            onClick = onOpenDiamondWallet,
                            border = BorderStroke(1.dp, ExPurple),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Withdrawal Calculator & Cash Out", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 3. CEO-Configured Tiered Exchange Rates Table
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = ExCard, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Official Tiered Gem-to-Coin Exchange Rates", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ExGold)
                        policy.exchangePolicy.tiers.filter { it.enabled }.forEach { tier ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(tier.label, fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (tier.maxGems > 0L) "${fmtPolicyNum(tier.minGems)} – ${fmtPolicyNum(tier.maxGems)} Gems"
                                        else "${fmtPolicyNum(tier.minGems)}+ Gems",
                                        fontSize = 10.5.sp,
                                        color = ExMuted
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = ExGold.copy(alpha = 0.16f)) {
                                    Text(
                                        text = "1 : ${tier.coinMultiplier}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ExGold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Role-Based Coin Top-Up Rates (Regular User / Agent / Coin Seller)
            item {
                val rev = policy.revenueTopUpPolicy
                Surface(shape = RoundedCornerShape(16.dp), color = ExCard, border = BorderStroke(1.dp, ExPurple.copy(alpha = 0.35f))) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("LALA LIVE Official Coin Top-Up Rates", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ExGold)
                        TopUpRateRow("Official Coin Seller", "1 USD = ${fmtPolicyNum(rev.coinSellerMinCoinsPerUsd)} ~ ${fmtPolicyNum(rev.coinSellerMaxCoinsPerUsd)} Coins", "BEST RATE", ExGold)
                        TopUpRateRow("Regular Agent", "1 USD = ${fmtPolicyNum(rev.regularAgentCoinsPerUsd)} Coins", "AGENT", ExPurple)
                        TopUpRateRow("Regular User", "1 USD = ${fmtPolicyNum(rev.regularUserCoinsPerUsd)} Coins", "STANDARD", ExEmerald)
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        Text(
                            text = "Coin Seller Qualification: Single top-up over $${"%.0f".format(rev.coinSellerSingleTopUpThresholdUsd)} USD unlocks Official Coin Seller status and wholesale rates.",
                            fontSize = 11.sp,
                            color = ExGoldSoft
                        )
                    }
                }
            }

            // 5. Exchange History Ledger
            item {
                Text("Exchange Transaction History (${exchangeHistory.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            if (exchangeHistory.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = ExCard) {
                        Text(
                            text = "No Gem-to-Coin exchanges recorded yet. Every exchange is recorded atomically with the active CEO policy version.",
                            fontSize = 12.sp,
                            color = ExMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(exchangeHistory, key = { it.id }) { rec ->
                    val dateStr = if (rec.createdAtMillis > 0L) SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(rec.createdAtMillis)) else "Just now"
                    Surface(shape = RoundedCornerShape(14.dp), color = ExCard) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.tierLabel} • ${if (rec.targetWalletType == "agency_tradable_coins") "Agency Tradable" else "User Wallet"}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("Spent ${fmtPolicyNum(rec.gemsSpent)} Gems @ 1:${rec.appliedMultiplier} • $dateStr", fontSize = 10.5.sp, color = ExMuted)
                            }
                            Text("+${fmtPolicyNum(rec.coinsCredited)} 🪙", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = ExGold)
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog && liveQuoteResult?.isSuccess == true) {
        val q = liveQuoteResult.getOrThrow()
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = ExCard,
            title = { Text("Confirm Gem Exchange", color = ExGold, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Convert ${fmtPolicyNum(q.gemsInput)} Gems into +${fmtPolicyNum(q.coinsOutput)} Coins (${if (targetWallet == "agency_tradable_coins") "Agency Tradable Wallet" else "User Wallet"})?\n\nTier: ${q.tierLabel}\nRate: 1 : ${q.appliedMultiplier}\nFee: ${fmtPolicyNum(q.feeGems)} Gems\nPolicy Version: v${q.policyVersion}",
                    color = Color.White
                )
            },
            dismissButton = { TextButton(onClick = { showConfirmDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onExecuteExchange(q.gemsInput, targetWallet)
                        gemsInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExGold, contentColor = Color.Black)
                ) { Text("Confirm", fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showIncomeDetailsSheet) {
        IncomeDetailsFilterSheet(
            transactions = walletTransactions,
            onDismiss = { showIncomeDetailsSheet = false }
        )
    }
}

@Composable
private fun TopUpRateRow(title: String, rateLabel: String, badge: String, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(rateLabel, fontSize = 11.5.sp, color = accent, fontWeight = FontWeight.SemiBold)
        }
        Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.16f)) {
            Text(badge, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = accent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        }
    }
}

/**
 * Country-Filtered Transparent Withdrawal Point Calculator & Multi-Region Payment Selector.
 * Automatically detects the user's selected country & flag, restricts payout methods to those
 * supported in that country (e.g., Pakistan: JazzCash / EasyPaisa / Bank; India: UPI / Paytm / Bank;
 * Bangladesh: bKash / Nagad / Bank), shows local currency conversion & fees, and saves payout account.
 */
@Composable
fun PolicyWithdrawalCalculatorCard(
    availableGems: Long,
    policy: PlatformPolicyConfig,
    roleType: String = "host",
    userCountryCodeOrName: String = "PK",
    onSubmitPolicyWithdrawal: (gemsAmount: Long, paymentMethodId: String, currencyCode: String, accountDetails: String, roleType: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resolvedCountry = remember(userCountryCodeOrName) {
        com.example.data.CountryCatalog.findByCodeOrName(userCountryCodeOrName)
            ?: com.example.data.CountryCatalog.findByCodeOrName("PK")!!
    }

    val countryMethods = remember(policy, resolvedCountry) {
        val allEnabled = policy.withdrawalPolicy.paymentMethods.filter { it.enabled }
            .ifEmpty { WithdrawalPolicyConfig.defaultPaymentMethods() }
        val matchingPolicy = allEnabled.filter { m ->
            m.region.equals(resolvedCountry.name, ignoreCase = true) ||
                m.region.equals(resolvedCountry.isoCode, ignoreCase = true) ||
                m.currencyCode.equals(resolvedCountry.currencyCode, ignoreCase = true) ||
                m.region.equals("Global", ignoreCase = true)
        }
        val extraLocalFromCatalog = resolvedCountry.defaultPayoutMethods.mapNotNull { label ->
            val exists = matchingPolicy.any { it.displayName.equals(label, ignoreCase = true) }
            if (exists) null
            else PaymentMethodPolicyConfig(
                methodId = "${resolvedCountry.isoCode.lowercase()}_${label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                displayName = label,
                region = resolvedCountry.name,
                currencyCode = resolvedCountry.currencyCode,
                feePercent = 2.0,
                slaLabel = "Instant – 24h",
                enabled = true
            )
        }
        (matchingPolicy + extraLocalFromCatalog).distinctBy { it.displayName.lowercase() }
    }

    var selectedMethodId by remember(countryMethods) { mutableStateOf(countryMethods.first().methodId) }
    val selectedMethod = countryMethods.firstOrNull { it.methodId == selectedMethodId } ?: countryMethods.first()
    var selectedCurrency by remember(selectedMethod.methodId, resolvedCountry.currencyCode) {
        mutableStateOf(
            if (selectedMethod.region.equals("Global", ignoreCase = true)) selectedMethod.currencyCode
            else resolvedCountry.currencyCode
        )
    }
    var gemsText by remember { mutableStateOf("") }
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences("lala_saved_payout_accounts", android.content.Context.MODE_PRIVATE)
    }
    var accountDetails by remember(selectedMethod.methodId) {
        mutableStateOf(prefs.getString("acct_${resolvedCountry.isoCode}_${selectedMethod.methodId}", "").orEmpty())
    }

    val parsedGems = gemsText.toLongOrNull() ?: 0L
    val quoteResult = remember(parsedGems, availableGems, selectedMethodId, selectedCurrency, policy, resolvedCountry) {
        if (parsedGems <= 0L) null
        else {
            // Ensure local FX rate exists in policy map for user's country currency
            val augmentedPolicy = if (policy.withdrawalPolicy.currencyRatesPerUsd.containsKey(selectedCurrency)) {
                policy
            } else {
                policy.copy(
                    withdrawalPolicy = policy.withdrawalPolicy.copy(
                        currencyRatesPerUsd = policy.withdrawalPolicy.currencyRatesPerUsd + (selectedCurrency to resolvedCountry.defaultUsdRate),
                        paymentMethods = (policy.withdrawalPolicy.paymentMethods + selectedMethod).distinctBy { it.methodId }
                    )
                )
            }
            PlatformPolicyEngine.computeWithdrawalQuote(
                gemsAmount = parsedGems,
                availableGems = availableGems,
                paymentMethodId = selectedMethodId,
                currencyOverride = selectedCurrency,
                config = augmentedPolicy
            )
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("policy_withdrawal_calculator_card"),
        shape = RoundedCornerShape(18.dp),
        color = ExCard,
        border = BorderStroke(1.dp, ExGold.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Withdrawal Point Calculator", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = ExGold)
                Surface(shape = RoundedCornerShape(8.dp), color = ExPurple.copy(alpha = 0.22f)) {
                    Text(
                        "${fmtPolicyNum(policy.withdrawalPolicy.gemsPerUsd)} Gems = $1",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExGoldSoft,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Auto-detected User Country & Flag Banner (strictly follows user's selected profile country)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ExObsidian,
                border = BorderStroke(1.dp, ExGold.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().testTag("withdrawal_country_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(resolvedCountry.flag, fontSize = 20.sp)
                        Column {
                            Text(
                                "${resolvedCountry.name} (${resolvedCountry.isoCode}) • ${resolvedCountry.currencyCode}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Showing payout methods authorized for ${resolvedCountry.name}",
                                color = ExMuted,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                    Text("1 USD ≈ ${resolvedCountry.defaultUsdRate} ${resolvedCountry.currencyCode}", color = ExGold, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "Chain: Eligible Gems → Withdrawal Points → Local Payout • Limits: $${"%.0f".format(policy.withdrawalPolicy.minWithdrawalUsd)}–$${"%.0f".format(policy.withdrawalPolicy.maxWithdrawalUsd)}/tx",
                fontSize = 10.5.sp,
                color = ExMuted
            )

            // Country-Filtered Payment Methods (blocks unsupported countries automatically)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(countryMethods, key = { it.methodId }) { method ->
                    FilterChip(
                        selected = method.methodId == selectedMethodId,
                        onClick = {
                            selectedMethodId = method.methodId
                            selectedCurrency = if (method.region.equals("Global", true)) method.currencyCode else resolvedCountry.currencyCode
                        },
                        label = { Text("${method.displayName} (${method.currencyCode})", fontSize = 11.sp) },
                        modifier = Modifier.testTag("withdraw_method_${method.methodId}")
                    )
                }
            }

            OutlinedTextField(
                value = gemsText,
                onValueChange = { gemsText = it.filter(Char::isDigit) },
                label = { Text("Gems / Withdrawal Points (Avail: ${fmtPolicyNum(availableGems)})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ExGold,
                    unfocusedBorderColor = ExGold.copy(alpha = 0.35f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth().testTag("policy_withdraw_gems_input")
            )

            OutlinedTextField(
                value = accountDetails,
                onValueChange = { accountDetails = it },
                label = { Text("${selectedMethod.displayName} Account / Mobile / IBAN") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ExGold,
                    unfocusedBorderColor = ExGold.copy(alpha = 0.35f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth().testTag("policy_withdraw_account_input")
            )

            quoteResult?.onSuccess { q ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, ExEmerald.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CalcLine("Withdrawal Points", "${fmtPolicyNum(q.withdrawalPoints)} pts", Color.White)
                        CalcLine("Gross USD Value", "$${"%.2f".format(q.grossUsd)} USD", Color.White)
                        CalcLine("Gross Local (${q.currencyCode})", "${"%.2f".format(q.grossLocalAmount)} ${q.currencyCode}", Color.White)
                        CalcLine("Method Fee (${q.feePercent}%)", "-${"%.2f".format(q.feeLocalAmount)} ${q.currencyCode}", ExAmber)
                        if (q.taxPercent > 0.0) {
                            CalcLine("Tax (${q.taxPercent}%)", "-${"%.2f".format(q.taxLocalAmount)} ${q.currencyCode}", ExAmber)
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        CalcLine("Net Payable (${q.slaLabel})", "${"%.2f".format(q.netLocalPayout)} ${q.currencyCode}", ExEmerald, bold = true)
                    }
                }
            }?.onFailure { err ->
                Text(err.message ?: "Check withdrawal limits", fontSize = 11.5.sp, color = ExCrimson)
            }

            Button(
                onClick = {
                    val q = quoteResult?.getOrNull()
                    if (q != null && accountDetails.trim().length >= 3) {
                        prefs.edit().putString("acct_${resolvedCountry.isoCode}_${selectedMethod.methodId}", accountDetails.trim()).apply()
                        onSubmitPolicyWithdrawal(q.gemsAmount, selectedMethodId, selectedCurrency, accountDetails.trim(), roleType)
                        gemsText = ""
                    }
                },
                enabled = quoteResult?.isSuccess == true && accountDetails.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = ExGold, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("policy_withdraw_submit_btn")
            ) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Withdraw via ${selectedMethod.displayName}", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun CalcLine(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = if (bold) 12.5.sp else 11.5.sp, color = if (bold) Color.White else ExMuted, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontSize = if (bold) 14.sp else 12.sp, color = color, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold)
    }
}

/**
 * Filterable Income Details Modal Bottom Sheet covering all LALA LIVE transaction categories.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeDetailsFilterSheet(
    transactions: List<WalletTransaction>,
    onDismiss: () -> Unit
) {
    val categories = listOf(
        "All types", "Top-up", "Live gifts", "Party gifts", "Video call",
        "Chat gifts", "Exchange coins", "Tasks", "Agency commission",
        "Lucky gifts", "Game", "Monthly salary", "Events & rankings", "Guardian", "Withdrawal"
    )
    var selectedCategory by remember { mutableStateOf("All types") }

    val filtered = remember(transactions, selectedCategory) {
        if (selectedCategory == "All types") transactions
        else {
            val token = selectedCategory.lowercase(Locale.US)
            transactions.filter { tx ->
                val haystack = "${tx.type} ${tx.title} ${tx.accountType}".lowercase(Locale.US)
                when (token) {
                    "top-up" -> haystack.contains("topup") || haystack.contains("recharge")
                    "exchange coins" -> haystack.contains("exchange")
                    "tasks" -> haystack.contains("reward") || haystack.contains("task")
                    "agency commission" -> haystack.contains("agency") || haystack.contains("commission")
                    "monthly salary" -> haystack.contains("salary")
                    "withdrawal" -> haystack.contains("withdraw")
                    else -> haystack.contains(token.split(" ").first())
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ExCard,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Income & Ledger Details", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ExGold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontSize = 11.sp) }
                    )
                }
            }
            if (filtered.isEmpty()) {
                Text(
                    text = "No transactions matching '$selectedCategory' yet.",
                    fontSize = 12.sp,
                    color = ExMuted,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(filtered.take(50), key = { it.id }) { tx ->
                        val isGain = tx.direction.equals("gain", ignoreCase = true)
                        Surface(shape = RoundedCornerShape(12.dp), color = ExObsidian) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${tx.accountType} • ${tx.status.uppercase()}", fontSize = 10.5.sp, color = ExMuted)
                                }
                                Text(
                                    text = "${if (isGain) "+" else "-"}${fmtPolicyNum(tx.amount.toLong())}",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isGain) ExEmerald else ExCrimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 6-Status Withdrawal Badge helper (`Pending`, `Under Review`, `Approved`, `Rejected`, `Processing`, `Paid`).
 */
@Composable
fun WithdrawalStatusPill(status: String) {
    val clean = status.trim().lowercase(Locale.US)
    val (label, color) = when (clean) {
        "under_review" -> "UNDER REVIEW" to ExPurple
        "approved" -> "APPROVED" to Color(0xFF38BDF8)
        "processing" -> "PROCESSING" to ExGold
        "paid" -> "PAID" to ExEmerald
        "rejected" -> "REJECTED" to ExCrimson
        else -> "PENDING" to ExAmber
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

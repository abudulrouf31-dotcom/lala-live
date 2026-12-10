package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.policy.*
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Full-HD "My income" screen (Withdraw to cash + Exchange to coins + Income & Gifting History).
 * All rates, min/max limits, fees, taxes, and exchange ratios sync live from the CEO Admin Panel.
 */
@Composable
fun HostDiamondWalletScreen(
    profile: UserProfile?,
    diamondLedger: List<DiamondLedgerEntry>,
    withdrawals: List<WithdrawalRequest>,
    minWithdrawalDiamonds: Long,
    onRequestWithdrawal: (amount: Long, method: String, accountHint: String) -> Unit,
    onBack: () -> Unit,
    policy: PlatformPolicyConfig = PlatformPolicyConfig(),
    walletTransactions: List<WalletTransaction> = emptyList(),
    exchangeHistory: List<ExchangeTransactionRecord> = emptyList(),
    sellerCoinBalance: Long = 0L,
    onSubmitPolicyWithdrawal: ((gemsAmount: Long, methodId: String, currencyCode: String, accountDetails: String, roleType: String, countryCode: String, countryName: String) -> Unit)? = null,
    onExecuteExchange: ((gemsAmount: Long, targetWalletType: String) -> Unit)? = null,
    onSaveBoundWithdrawal: ((countryName: String, methodId: String, methodName: String, account: String, holder: String) -> Unit)? = null,
    onOpenCustomerService: () -> Unit = {},
    onOpenExchangeCenter: () -> Unit = {},
    myHostPayrollOrders: List<com.example.data.payroll.PayrollOrder> = emptyList(),
    payrollBusy: Boolean = false,
    onConfirmPayrollReceived: (com.example.data.payroll.PayrollOrder) -> Unit = {},
    onReportPayrollNotReceived: (com.example.data.payroll.PayrollOrder, String) -> Unit = { _, _ -> },
    onCopyMessage: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    val wp = policy.withdrawalPolicy
    val ep = policy.exchangePolicy
    val gemsPerUsd = wp.gemsPerUsd.coerceAtLeast(1L)
    val availableGems = (profile?.withdrawalDiamonds ?: 0L)
        .coerceAtLeast(profile?.rewardPointsBalance ?: 0L)
        .coerceAtLeast(profile?.pointsBalance ?: 0L)
    val securityFrozenGems = maxOf(
        (profile?.frozenDiamonds ?: 0L).coerceAtLeast(0L),
        (profile?.frozenWithdrawalDiamonds ?: 0L).coerceAtLeast(0L)
    )
    val diamondSecurityFrozen = profile?.completeFinancialFreeze == true ||
        profile?.diamondFreezeActive == true ||
        profile?.financialFreezeMode in setOf("freeze_withdraw_diamonds", "freeze_all_diamonds", "complete_financial_freeze")
    val exchangeSecurityFrozen = diamondSecurityFrozen ||
        profile?.coinFreezeActive == true ||
        profile?.financialFreezeMode in setOf("freeze_recharge_coins", "freeze_all_coins")
    val frozenGems = (profile?.pendingWithdrawalDiamonds ?: 0L).coerceAtLeast(0L) + securityFrozenGems
    val availableUsd = availableGems.toDouble() / gemsPerUsd.toDouble()
    val userWalletCoins = (profile?.coinsBalance ?: 0L).coerceAtLeast(0L)
    val tradableAgentCoins = (profile?.tradableCoinsBalance ?: 0L).coerceAtLeast(0L) + sellerCoinBalance.coerceAtLeast(0L)

    val allMethods = remember(policy) { effectivePaymentMethods(policy) }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Withdraw to cash, 1 = Exchange to coins
    var showBindSheet by remember { mutableStateOf(false) }
    var bindInitialMethodId by remember { mutableStateOf("usdt_binance") }
    var showProgressSheet by remember { mutableStateOf(false) }
    var showFrozenInfoDialog by remember { mutableStateOf(false) }
    var historyOverlayCategory by remember { mutableStateOf<IncomeHistoryCategory?>(null) }

    // Country selection (supports all world countries from CountryCatalog)
    var selectedCountry by remember(profile?.boundWithdrawalCountry, profile?.countryCode) {
        val boundName = profile?.boundWithdrawalCountry.orEmpty()
        val found = CountryCatalog.allCountries.firstOrNull {
            it.name.equals(boundName, ignoreCase = true) || it.isoCode.equals(profile?.countryCode.orEmpty(), ignoreCase = true)
        } ?: CountryCatalog.allCountries.first()
        mutableStateOf(found)
    }

    // Bound method & account state (hydrated live from Firestore user profile)
    var boundMethodId by remember(profile?.boundWithdrawalMethodId) {
        mutableStateOf(profile?.boundWithdrawalMethodId.orEmpty())
    }
    var boundMethodName by remember(profile?.boundWithdrawalMethodName) {
        mutableStateOf(profile?.boundWithdrawalMethodName.orEmpty())
    }
    var boundAccount by remember(profile?.boundWithdrawalAccount) {
        mutableStateOf(profile?.boundWithdrawalAccount.orEmpty())
    }
    var boundHolder by remember(profile?.boundWithdrawalHolder) {
        mutableStateOf(profile?.boundWithdrawalHolder.orEmpty())
    }

    val isAccountBound = boundAccount.isNotBlank() && boundMethodId.isNotBlank()
    val activeMethod = remember(allMethods, boundMethodId) {
        allMethods.firstOrNull { it.methodId == boundMethodId } ?: allMethods.first()
    }
    val displayFxRate = remember(wp.currencyRatesPerUsd, selectedCountry) {
        wp.currencyRatesPerUsd[selectedCountry.currencyCode] ?: selectedCountry.defaultUsdRate
    }

    // Withdraw to cash input
    var usdAmountText by remember { mutableStateOf("") }
    val parsedUsd = usdAmountText.trim().toDoubleOrNull() ?: 0.0
    val requestedGems = (parsedUsd * gemsPerUsd.toDouble()).roundToLong()
    val minUsd = (if (activeMethod.minUsdOverride > 0.0) activeMethod.minUsdOverride else wp.minWithdrawalUsd).coerceAtLeast(1.0)
    val maxUsd = (if (activeMethod.maxUsdOverride > 0.0) activeMethod.maxUsdOverride else wp.maxWithdrawalUsd).coerceAtLeast(minUsd)
    val minGems = (minUsd * gemsPerUsd.toDouble()).roundToLong().coerceAtLeast(minWithdrawalDiamonds)
    val maxGems = (maxUsd * gemsPerUsd.toDouble()).roundToLong()

    val feePct = activeMethod.feePercent.coerceIn(0.0, 30.0)
    val minFeeUsd = activeMethod.minFeeUsd.coerceIn(0.0, 50.0)
    val taxPct = activeMethod.taxPercent.coerceIn(0.0, 30.0)
    val liveFeeUsd = if (parsedUsd > 0.0) maxOf(parsedUsd * (feePct / 100.0), minFeeUsd).coerceAtMost(parsedUsd) else 0.0
    val liveTaxUsd = if (parsedUsd > 0.0) (parsedUsd * (taxPct / 100.0)).coerceAtMost((parsedUsd - liveFeeUsd).coerceAtLeast(0.0)) else 0.0
    val liveTotalDeductionUsd = liveFeeUsd + liveTaxUsd
    val liveArrivedUsd = (parsedUsd - liveTotalDeductionUsd).coerceAtLeast(0.0)
    val liveArrivedLocal = liveArrivedUsd * displayFxRate
    val canSubmitWithdraw = !diamondSecurityFrozen && isAccountBound && parsedUsd >= minUsd && parsedUsd <= maxUsd && requestedGems in 1L..availableGems

    // Exchange to coins state (default Agent wallet = Coin Trading Wallet)
    var targetWalletType by remember { mutableStateOf("agency_tradable_coins") }
    var exchangeGemsText by remember { mutableStateOf("") }
    val parsedExchangeGems = exchangeGemsText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val exchangeQuote = remember(parsedExchangeGems, targetWalletType, policy) {
        if (parsedExchangeGems > 0L) {
            PlatformPolicyEngine.computeTieredGemToCoinExchange(
                gemsToExchange = parsedExchangeGems,
                availableGems = maxOf(availableGems, parsedExchangeGems),
                targetWalletType = targetWalletType,
                config = policy
            ).getOrNull()
        } else null
    }
    val minExchangeGems = ep.minExchangeGems.coerceAtLeast(1L)
    val canConfirmExchange = !exchangeSecurityFrozen && parsedExchangeGems >= minExchangeGems && parsedExchangeGems <= availableGems && exchangeQuote != null

    // Full-screen Income & Coin Details History overlay
    if (historyOverlayCategory != null) {
        MyIncomeHistoryOverlay(
            profile = profile,
            policy = policy,
            diamondLedger = diamondLedger,
            exchangeHistory = exchangeHistory,
            withdrawals = withdrawals,
            walletTransactions = walletTransactions,
            initialCategory = historyOverlayCategory ?: IncomeHistoryCategory.ALL,
            onBack = { historyOverlayCategory = null }
        )
        return
    }

    Scaffold(
        containerColor = IncomeBgWhite,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = IncomeBgWhite) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("my_income_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = IncomeTextPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "My income",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = IncomeTextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { historyOverlayCategory = IncomeHistoryCategory.ALL },
                        modifier = Modifier.size(48.dp).testTag("my_income_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = "Income History",
                            tint = IncomeTextPrimary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Segmented Pill Switcher: Withdraw to cash | Exchange to coins
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFFF3F3F8),
                border = BorderStroke(1.dp, Color(0xFFEAE7F2)),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedIncomeTab(
                        label = "Withdraw to cash",
                        selected = activeTab == 0,
                        modifier = Modifier.weight(1f).testTag("tab_withdraw_to_cash"),
                        onClick = { activeTab = 0 }
                    )
                    SegmentedIncomeTab(
                        label = "Exchange to coins",
                        selected = activeTab == 1,
                        modifier = Modifier.weight(1f).testTag("tab_exchange_to_coins"),
                        onClick = { activeTab = 1 }
                    )
                }
            }

            if (securityFrozenGems > 0L || diamondSecurityFrozen || profile?.financialFreezeActive == true) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF1F2),
                    border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                    modifier = Modifier.fillMaxWidth().testTag("diamond_wallet_freeze_banner")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Financial Security Hold Active (${com.example.data.security.FinancialFreezeMode.fromWire(profile?.financialFreezeMode).label})",
                            color = Color(0xFFBE123C),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (securityFrozenGems > 0L) {
                            Text(
                                text = "Security-Frozen Diamonds: $securityFrozenGems • Available: $availableGems",
                                color = Color(0xFF881337),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val fReason = profile?.financialFreezeReason.orEmpty()
                        if (fReason.isNotBlank()) {
                            Text(text = "Reason: $fReason", color = Color(0xFF9F1239), fontSize = 11.sp)
                        }
                    }
                }
            }

            if (activeTab == 0) {
                // ==================== TAB 1: WITHDRAW TO CASH ====================
                IncomeHeroBalanceCard(
                    availableGems = availableGems,
                    availableUsd = availableUsd,
                    frozenGems = frozenGems,
                    onClickProgress = { showProgressSheet = true },
                    onClickFrozenInfo = { showFrozenInfoDialog = true },
                    onClickSeeDetails = { historyOverlayCategory = IncomeHistoryCategory.ALL }
                )

                com.example.ui.payroll.HostPayrollConfirmSection(
                    myHostOrders = myHostPayrollOrders,
                    busy = payrollBusy,
                    onConfirmReceived = onConfirmPayrollReceived,
                    onReportNotReceived = onReportPayrollNotReceived,
                    onCopyMessage = onCopyMessage
                )

                // Withdrawal Methods Header + Country Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Withdrawal Methods",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = IncomeTextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = IncomeSoftBlush,
                        border = BorderStroke(1.dp, IncomePinkAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .testTag("withdrawal_country_pill")
                            .clickable {
                                bindInitialMethodId = activeMethod.methodId
                                showBindSheet = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(selectedCountry.flag, fontSize = 14.sp)
                            Text(
                                selectedCountry.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = IncomeTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("▾", fontSize = 11.sp, color = IncomePurple)
                        }
                    }
                }

                // Bind / Bound Withdrawal Account Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isAccountBound) Color(0xFFFAF7FF) else Color(0xFFF3F3F6),
                    border = BorderStroke(1.dp, if (isAccountBound) IncomePurple.copy(alpha = 0.35f) else Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bind_withdrawal_account_card")
                        .clickable {
                            bindInitialMethodId = activeMethod.methodId
                            showBindSheet = true
                        }
                ) {
                    if (!isAccountBound) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Please bind your withdrawal account first",
                                fontSize = 13.sp,
                                color = IncomeTextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Added", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary)
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Add",
                                    tint = IncomeTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PaymentRailLogo(activeMethod.methodId, size = 36.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = boundMethodName.ifBlank { activeMethod.displayName },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IncomeTextPrimary
                                )
                                Text(
                                    text = "${selectedCountry.flag} $boundAccount",
                                    fontSize = 12.sp,
                                    color = IncomeTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Change", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = IncomePurple)
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Change",
                                    tint = IncomePurple,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Quick-Access Featured USDT Binance & USDT Binance Pay Logo Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FeaturedCryptoRailChip(
                        methodId = "usdt_binance",
                        title = "USDT (Binance)",
                        subtitle = "Fee ${allMethods.firstOrNull { it.methodId == "usdt_binance" }?.feePercent ?: 1.5}%",
                        selected = isAccountBound && activeMethod.methodId == "usdt_binance",
                        modifier = Modifier.weight(1f).testTag("quick_rail_usdt_binance"),
                        onClick = {
                            bindInitialMethodId = "usdt_binance"
                            showBindSheet = true
                        }
                    )
                    FeaturedCryptoRailChip(
                        methodId = "usdt_binance_pay",
                        title = "USDT Binance Pay",
                        subtitle = "Fast Payout",
                        selected = isAccountBound && activeMethod.methodId == "usdt_binance_pay",
                        modifier = Modifier.weight(1f).testTag("quick_rail_usdt_binance_pay"),
                        onClick = {
                            bindInitialMethodId = "usdt_binance_pay"
                            showBindSheet = true
                        }
                    )
                }

                // USD withdrawal amount input + All
                Text(
                    text = "USD withdrawal amount",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = IncomeTextPrimary
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeBgWhite,
                    border = BorderStroke(1.dp, Color(0xFFDAD5E4)),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (usdAmountText.isEmpty()) {
                                Text(
                                    text = "Enter the withdrawal amount in ≥ $${minUsd.toInt()} USD",
                                    fontSize = 13.sp,
                                    color = IncomeTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = usdAmountText,
                                onValueChange = { raw ->
                                    val filtered = raw.filter { it.isDigit() || it == '.' }
                                    if (filtered.count { it == '.' } <= 1) usdAmountText = filtered
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = TextStyle(
                                    color = IncomeTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                cursorBrush = SolidColor(IncomePurple),
                                modifier = Modifier.fillMaxWidth().testTag("withdraw_usd_input")
                            )
                        }
                        Text(
                            text = "All",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = IncomePurple,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .testTag("withdraw_all_button")
                                .clickable {
                                    val maxAllowed = minOf(availableUsd, maxUsd)
                                    val floored = floor(maxAllowed * 100.0) / 100.0
                                    usdAmountText = if (floored > 0.0) "%.2f".format(floored) else ""
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // 3-Column Live Breakdown: Withdraw | Fees | Arrived
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeSoftLavender,
                    border = BorderStroke(1.dp, Color(0xFFEEE8FA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BreakdownColumn(
                            title = "Withdraw",
                            primary = if (parsedUsd > 0.0) "$${"%.2f".format(parsedUsd)}" else "-",
                            secondary = if (parsedUsd > 0.0) "≈ ${formatIncomeComma(requestedGems)} 💎" else "≈ -",
                            modifier = Modifier.weight(1f)
                        )
                        VerticalHairline()
                        BreakdownColumn(
                            title = "Fees",
                            primary = if (parsedUsd > 0.0) "$${"%.2f".format(liveTotalDeductionUsd)}" else "-",
                            secondary = if (parsedUsd > 0.0) {
                                if (taxPct > 0.0) "Fee $${"%.2f".format(liveFeeUsd)} + Tax ${taxPct}%" else "≈ ${"%.1f".format(feePct)}% (min ${minFeeUsd}u)"
                            } else "≈ -",
                            modifier = Modifier.weight(1f)
                        )
                        VerticalHairline()
                        BreakdownColumn(
                            title = "Arrived",
                            primary = if (parsedUsd > 0.0) "$${"%.2f".format(liveArrivedUsd)}" else "-",
                            secondary = if (parsedUsd > 0.0) {
                                if (selectedCountry.currencyCode == "USD") "≈ $${"%.2f".format(liveArrivedUsd)} USD"
                                else "≈ ${"%.1f".format(liveArrivedLocal)} ${selectedCountry.currencyCode}"
                            } else "≈ -",
                            primaryColor = if (parsedUsd > 0.0) IncomePurple else IncomeTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Validation helper message
                if (parsedUsd > 0.0 && parsedUsd < minUsd) {
                    Text(
                        text = "Minimum withdrawal is $${minUsd.toInt()} USD (${formatIncomeComma(minGems)} Gems).",
                        fontSize = 12.sp,
                        color = IncomeDanger
                    )
                } else if (parsedUsd > availableUsd) {
                    Text(
                        text = "Insufficient Gems balance (max $${"%.2f".format(availableUsd)} USD available).",
                        fontSize = 12.sp,
                        color = IncomeDanger
                    )
                }

                // Gradient Withdraw Pill Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            if (canSubmitWithdraw) Brush.horizontalGradient(listOf(Color(0xFFF37EE0), Color(0xFF9F67FF)))
                            else Brush.horizontalGradient(listOf(Color(0xFFF8BFE9), Color(0xFFD5C4FA)))
                        )
                        .testTag("submit_withdraw_button")
                        .clickable {
                            if (!isAccountBound) {
                                bindInitialMethodId = activeMethod.methodId
                                showBindSheet = true
                            } else if (canSubmitWithdraw) {
                                val accountSummary = if (boundHolder.isNotBlank()) "$boundAccount ($boundHolder)" else boundAccount
                                if (onSubmitPolicyWithdrawal != null) {
                                    onSubmitPolicyWithdrawal(
                                        requestedGems,
                                        activeMethod.methodId,
                                        selectedCountry.currencyCode,
                                        accountSummary,
                                        if (profile?.agentActive == true) "agent" else "host",
                                        selectedCountry.isoCode,
                                        selectedCountry.name
                                    )
                                } else {
                                    onRequestWithdrawal(requestedGems, activeMethod.displayName, accountSummary)
                                }
                                usdAmountText = ""
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (!isAccountBound) "Bind Account & Withdraw" else "Withdraw",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Clean Bordered Fee & Tax Schedule Table (Admin-Controlled)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IncomeBgWhite,
                    border = BorderStroke(1.dp, Color(0xFFD7D2E2)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFFAF8FE))
                                .padding(vertical = 11.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Withdrawal amount", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1.7f))
                            Text("Fees", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
                            Text("Min fee", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.85f))
                            Text("Tax", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.7f))
                        }
                        HorizontalDivider(color = Color(0xFFE4E0EE))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1.7f),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("0 < ", fontSize = 11.sp, color = IncomeTextPrimary)
                                MeFacetedGemIcon(size = 13.dp)
                                Text(" ≤ ${formatIncomeComma(maxGems)}", fontSize = 11.sp, color = IncomeTextPrimary)
                            }
                            Text("${feePct}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
                            Text("${minFeeUsd}u", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.85f))
                            Text("${taxPct}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(0.7f))
                        }
                    }
                }

                // Withdrawal Instructions (matching reference screenshot copy)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Withdrawal Instructions", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("1. Withdrawal ratio:", fontSize = 13.sp, color = IncomeTextSecondary)
                        MeFacetedGemIcon(size = 14.dp)
                        Text(
                            text = "${formatIncomeComma(gemsPerUsd)} = $1 ≈ ${"%.1f".format(displayFxRate)} ${selectedCountry.currencyCode}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = IncomeTextPrimary
                        )
                    }
                    Text(
                        text = "2. The minimum withdrawal amount for this channel is: ${minUsd.toInt()} USD (${formatIncomeComma(minGems)} Gems).",
                        fontSize = 13.sp,
                        color = IncomeTextSecondary,
                        lineHeight = 19.sp
                    )
                    Text(
                        text = "3. The withdrawal will be credited to your account within 24 hours. If it has not been credited, please contact customer service;",
                        fontSize = 13.sp,
                        color = IncomeTextSecondary,
                        lineHeight = 19.sp
                    )
                    Text(
                        text = "4. The transfer fee (${feePct}%, min ${minFeeUsd}u) and tax (${taxPct}%) are charged and automatically deducted from the transfer amount.",
                        fontSize = 13.sp,
                        color = IncomeTextSecondary,
                        lineHeight = 19.sp
                    )
                }

                // Dedicated 24/7 Customer Service Support Row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeSoftBlush,
                    border = BorderStroke(1.dp, IncomePinkAccent.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("withdrawal_customer_service_button")
                        .clickable { onOpenCustomerService() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(shape = CircleShape, color = IncomePurple.copy(alpha = 0.12f), modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.SupportAgent, contentDescription = "Customer Service", tint = IncomePurple, modifier = Modifier.size(20.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Customer Service", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)
                            Text("Need help with a payout or Binance USDT binding?", fontSize = 11.sp, color = IncomeTextSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open", tint = IncomePurple)
                    }
                }
            } else {
                // ==================== TAB 2: EXCHANGE TO COINS ====================
                Text("Exchange to", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExchangeDestinationCard(
                        title = "User wallet",
                        subtitle = "Personal coins",
                        selected = targetWalletType == "user_coins",
                        modifier = Modifier.weight(1f).testTag("exchange_dest_user"),
                        onClick = { targetWalletType = "user_coins" }
                    )
                    ExchangeDestinationCard(
                        title = "Agent wallet",
                        subtitle = "Coin trading wallet",
                        selected = targetWalletType == "agency_tradable_coins",
                        modifier = Modifier.weight(1f).testTag("exchange_dest_agent"),
                        onClick = { targetWalletType = "agency_tradable_coins" }
                    )
                }

                // Your Balance 3-Column Card
                Text("Your balance", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = IncomeBgWhite,
                    border = BorderStroke(1.dp, Color(0xFFE7E2F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MeFacetedGemIcon(size = 24.dp)
                            Text("Gems", fontSize = 12.sp, color = IncomeTextSecondary)
                            Text(formatIncomeComma(availableGems), fontSize = 16.sp, fontWeight = FontWeight.Black, color = IncomeTextPrimary)
                        }
                        VerticalHairline(height = 54.dp)
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MeGoldCoinIcon(size = 24.dp)
                            Text("User wallet", fontSize = 12.sp, color = IncomeTextSecondary)
                            Text(formatIncomeComma(userWalletCoins), fontSize = 16.sp, fontWeight = FontWeight.Black, color = IncomeTextPrimary)
                        }
                        VerticalHairline(height = 54.dp)
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MeGoldCoinIcon(size = 24.dp)
                            Text("Agent wallet", fontSize = 12.sp, color = IncomeTextSecondary)
                            Text(formatIncomeComma(tradableAgentCoins), fontSize = 16.sp, fontWeight = FontWeight.Black, color = IncomeTextPrimary)
                            Text("Tradable coins", fontSize = 10.sp, color = IncomeTextMuted)
                        }
                    }
                }

                // Coin exchange input + All
                Text("Coin exchange", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeBgWhite,
                    border = BorderStroke(1.dp, Color(0xFFDAD5E4)),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MeFacetedGemIcon(size = 20.dp)
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (exchangeGemsText.isEmpty()) {
                                Text("Please enter gems amount", fontSize = 14.sp, color = IncomeTextMuted)
                            }
                            BasicTextField(
                                value = exchangeGemsText,
                                onValueChange = { raw -> exchangeGemsText = raw.filter { it.isDigit() }.take(12) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = TextStyle(color = IncomeTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                cursorBrush = SolidColor(IncomePurple),
                                modifier = Modifier.fillMaxWidth().testTag("exchange_gems_input")
                            )
                        }
                        Text(
                            text = "All",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = IncomePurple,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .testTag("exchange_all_button")
                                .clickable { exchangeGemsText = if (availableGems > 0L) availableGems.toString() else "" }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Quick Preset Chips (100K / 500K / 1M)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100_000L to "100,000", 500_000L to "500,000", 1_000_000L to "1,000,000").forEach { (amt, lbl) ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (parsedExchangeGems == amt) IncomeSoftLavender else Color(0xFFF6F5FA),
                            border = BorderStroke(1.dp, if (parsedExchangeGems == amt) IncomePurple else IncomeCardBorder),
                            modifier = Modifier.clickable { exchangeGemsText = amt.toString() }
                        ) {
                            Text(
                                text = lbl,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (parsedExchangeGems == amt) IncomePurple else IncomeTextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 3-Column Live Exchange Preview Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeSoftLavender,
                    border = BorderStroke(1.dp, Color(0xFFEEE8FA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(IncomePurple),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("%", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                            Text("Exchange ratio", fontSize = 11.sp, color = IncomeTextSecondary)
                            Text(
                                text = exchangeQuote?.let { "1:${"%.2f".format(it.appliedMultiplier)}" } ?: "-:--",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = IncomeTextPrimary
                            )
                        }
                        VerticalHairline(height = 46.dp)
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            MeGoldCoinIcon(size = 26.dp)
                            Text("You will receive", fontSize = 11.sp, color = IncomeTextSecondary)
                            Text(
                                text = exchangeQuote?.let { formatIncomeComma(it.coinsOutput) } ?: "-",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (exchangeQuote != null) IncomePurple else IncomeTextPrimary
                            )
                        }
                        VerticalHairline(height = 46.dp)
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(IncomePurple.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = IncomePurple, modifier = Modifier.size(16.dp))
                            }
                            Text("Destination", fontSize = 11.sp, color = IncomeTextSecondary)
                            Text(
                                text = if (targetWalletType == "agency_tradable_coins") "Agent wallet" else "User wallet",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = IncomeTextPrimary
                            )
                        }
                    }
                }

                if (parsedExchangeGems in 1 until minExchangeGems) {
                    Text(
                        text = "Minimum exchange is ${formatIncomeComma(minExchangeGems)} Gems.",
                        fontSize = 12.sp,
                        color = IncomeDanger
                    )
                } else if (parsedExchangeGems > availableGems) {
                    Text(
                        text = "Entered Gems exceed your available balance (${formatIncomeComma(availableGems)}).",
                        fontSize = 12.sp,
                        color = IncomeDanger
                    )
                }

                // Gradient Confirm to exchange Pill Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            if (canConfirmExchange) Brush.horizontalGradient(listOf(Color(0xFFF37EE0), Color(0xFF9F67FF)))
                            else Brush.horizontalGradient(listOf(Color(0xFFF8BFE9), Color(0xFFD5C4FA)))
                        )
                        .testTag("confirm_exchange_button")
                        .clickable(enabled = canConfirmExchange) {
                            if (onExecuteExchange != null) {
                                onExecuteExchange(parsedExchangeGems, targetWalletType)
                                exchangeGemsText = ""
                            } else {
                                onOpenExchangeCenter()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Confirm to exchange", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                // Exchange rules + 3-column Bordered Ratio Table (Admin-Controlled)
                val sortedTiers = remember(ep.tiers) {
                    ep.tiers.filter { it.enabled }.sortedByDescending { it.minGems }
                }
                val topRatio = sortedTiers.maxOfOrNull { it.coinMultiplier } ?: 0.99
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exchange rules:", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)
                    Text(
                        text = "Gem exchange rates are as follows: the larger the exchange amount, the higher the exchange rate, up to 1:${"%.2f".format(topRatio)}",
                        fontSize = 13.sp,
                        color = IncomeTextSecondary,
                        lineHeight = 19.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeBgWhite,
                    border = BorderStroke(1.dp, Color(0xFF8C849A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Minimum exchange\namount", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                            VerticalHairline(height = 30.dp, color = Color(0xFF9C94AC))
                            Text("Maximum\nexchange amount", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                            VerticalHairline(height = 30.dp, color = Color(0xFF9C94AC))
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MeFacetedGemIcon(size = 14.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("Exchange ratio", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary)
                            }
                        }
                        sortedTiers.forEach { tier ->
                            HorizontalDivider(color = Color(0xFF8C849A))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(formatIncomeComma(tier.minGems), fontSize = 13.sp, color = IncomeTextPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                                VerticalHairline(height = 22.dp, color = Color(0xFF9C94AC))
                                Text(
                                    text = if (tier.maxGems <= 0L) "+∞" else formatIncomeComma(tier.maxGems),
                                    fontSize = 13.sp,
                                    color = IncomeTextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                                VerticalHairline(height = 22.dp, color = Color(0xFF9C94AC))
                                Text(
                                    text = "1:${"%.2f".format(tier.coinMultiplier)}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = IncomeTextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Recent Exchanges Preview
                if (exchangeHistory.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Exchanges", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary)
                        Text(
                            "See all >",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = IncomePurple,
                            modifier = Modifier.clickable { historyOverlayCategory = IncomeHistoryCategory.EXCHANGE }
                        )
                    }
                    exchangeHistory.take(3).forEach { ex ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFAF9FC),
                            border = BorderStroke(1.dp, IncomeCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "${formatIncomeComma(ex.gemsSpent)} Gems → +${formatIncomeComma(ex.coinsCredited)} Coins",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IncomeTextPrimary
                                    )
                                    Text(
                                        "${if (ex.targetWalletType == "agency_tradable_coins") "Agent wallet" else "User wallet"} • 1:${"%.2f".format(ex.appliedMultiplier)}",
                                        fontSize = 11.sp,
                                        color = IncomeTextSecondary
                                    )
                                }
                                Text(formatIncomeDate(ex.createdAtMillis), fontSize = 11.sp, color = IncomeTextMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    // Bind Withdrawal Method & Country Bottom Sheet
    if (showBindSheet) {
        BindWithdrawalAccountSheet(
            policy = policy,
            selectedCountry = selectedCountry,
            initialMethodId = bindInitialMethodId,
            initialAccount = boundAccount,
            initialHolder = boundHolder,
            onSelectCountry = { selectedCountry = it },
            onSaveAccount = { country, method, account, holder ->
                selectedCountry = country
                boundMethodId = method.methodId
                boundMethodName = method.displayName
                boundAccount = account
                boundHolder = holder
                onSaveBoundWithdrawal?.invoke(country.name, method.methodId, method.displayName, account, holder)
            },
            onDismiss = { showBindSheet = false }
        )
    }

    // Withdrawal Progress Sheet
    if (showProgressSheet) {
        WithdrawalProgressSheet(
            withdrawals = withdrawals,
            gemsPerUsd = gemsPerUsd,
            onOpenCustomerService = onOpenCustomerService,
            onDismiss = { showProgressSheet = false }
        )
    }

    // Frozen Gems Info Dialog
    if (showFrozenInfoDialog) {
        AlertDialog(
            onDismissRequest = { showFrozenInfoDialog = false },
            containerColor = IncomeBgWhite,
            title = { Text("Frozen Gems", fontWeight = FontWeight.Bold, color = IncomeTextPrimary) },
            text = {
                Text(
                    "Frozen Gems are funds currently locked in pending withdrawal requests while being processed. Once paid, Frozen Gems clear automatically. If a request is rejected, they are refunded to your Total Account Amount immediately.",
                    fontSize = 13.sp,
                    color = IncomeTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showFrozenInfoDialog = false }) {
                    Text("Got it", color = IncomePurple, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SegmentedIncomeTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (selected) IncomeBgWhite else Color.Transparent,
        border = if (selected) BorderStroke(1.2.dp, IncomePurple) else null,
        modifier = modifier.fillMaxHeight().clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) IncomePurple else IncomeTextSecondary
            )
        }
    }
}

@Composable
private fun IncomeHeroBalanceCard(
    availableGems: Long,
    availableUsd: Double,
    frozenGems: Long,
    onClickProgress: () -> Unit,
    onClickFrozenInfo: () -> Unit,
    onClickSeeDetails: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFFFF2FB), Color(0xFFF6EEFF), Color(0xFFFFF5FC))
                )
            )
            .border(1.dp, Color(0xFFF1E4FA), RoundedCornerShape(18.dp))
    ) {
        // Soft decorative faceted crystal watermark on right edge (matches screenshot)
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val gemPath = Path().apply {
                moveTo(w * 0.88f, h * 0.28f)
                lineTo(w * 1.04f, h * 0.45f)
                lineTo(w * 0.96f, h * 0.96f)
                lineTo(w * 0.78f, h * 0.88f)
                lineTo(w * 0.74f, h * 0.52f)
                close()
            }
            drawPath(gemPath, color = Color(0xFFE8B4F8).copy(alpha = 0.24f))
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MeFacetedGemIcon(size = 18.dp)
                    Text("Total Account Amount", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = IncomeTextPrimary)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFFCD984),
                    modifier = Modifier.testTag("withdrawal_progress_pill").clickable(onClick = onClickProgress)
                ) {
                    Text(
                        text = "Withdrawal progress",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF78350F),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }

            Text(
                text = formatIncomeComma(availableGems),
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                color = IncomeTextPrimary,
                letterSpacing = (-0.5).sp
            )
            Text(
                text = "≈ ${"%.2f".format(availableUsd)} USD",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = IncomeTextSecondary
            )

            HorizontalDivider(color = Color(0xFFEBDDF5), thickness = 0.8.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.clickable(onClick = onClickFrozenInfo)
                    ) {
                        MeFacetedGemIcon(size = 15.dp)
                        Text("Frozen Gems", fontSize = 13.sp, color = IncomeTextPrimary)
                        Icon(
                            Icons.Outlined.HelpOutline,
                            contentDescription = "Frozen Gems Info",
                            tint = IncomeTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = formatIncomeComma(frozenGems),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = IncomePurple
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .testTag("see_details_button")
                        .clickable(onClick = onClickSeeDetails)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("See details", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = IncomeTextSecondary)
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "See details",
                        tint = IncomeTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedCryptoRailChip(
    methodId: String,
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) IncomeSoftLavender else Color(0xFFFAF9FC),
        border = BorderStroke(if (selected) 1.4.dp else 1.dp, if (selected) IncomePurple else IncomeCardBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PaymentRailLogo(methodId, size = 26.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IncomeTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 10.sp, color = IncomeTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ExchangeDestinationCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFFFAF6FF) else IncomeBgWhite)
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) IncomePurple else Color(0xFFE4E0EE),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) IncomePurple else IncomeTextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = IncomeTextSecondary
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(RoundedCornerShape(topStart = 10.dp, bottomEnd = 12.dp))
                    .background(IncomePurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun BreakdownColumn(
    title: String,
    primary: String,
    secondary: String,
    primaryColor: Color = IncomeTextPrimary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IncomeTextPrimary)
        Text(primary, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = primaryColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(secondary, fontSize = 10.sp, color = IncomeTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun VerticalHairline(height: androidx.compose.ui.unit.Dp = 38.dp, color: Color = Color(0xFFE5DFEF)) {
    Box(modifier = Modifier.width(1.dp).height(height).background(color))
}

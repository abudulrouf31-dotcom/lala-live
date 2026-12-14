package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.CeoAdminEconomyEngine
import com.example.ui.components.LalaAvatarBadge
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CoinSeller
import com.example.data.PaymentGatewayConfig
import com.example.data.PaymentGatewayRepository
import com.example.data.PublicProfile
import com.example.data.RechargeCatalog
import com.example.data.UserProfile
import com.example.data.WalletTransaction
import com.example.data.WithdrawalRequest
import com.example.ui.components.FramedUserAvatar
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.text.NumberFormat
import java.util.Locale

private enum class RechargeTab(val label: String) {
    MERCHANT("Merchant"),
    GOOGLE_PLAY("Google Play"),
    LOCAL_PAY("Local Pay")
}

private enum class MerchantAvailability(val label: String) {
    ALL("All"),
    ONLINE_ONLY("Online only")
}

private val RechargeCanvas: Color
    @Composable get() = LocalLalaBrand.current.canvasBottom
private val RechargeCardBg: Color
    @Composable get() = LocalLalaBrand.current.cardSurface
private val RechargeBorder: Color
    @Composable get() = LocalLalaBrand.current.cardBorder
private val RechargeSubtle: Color
    @Composable get() = LocalLalaBrand.current.subtleSurface
private val RechargeInk: Color
    @Composable get() = LocalLalaBrand.current.inkPrimary
private val RechargeMuted: Color
    @Composable get() = LocalLalaBrand.current.inkMuted
private val RechargePurple: Color
    @Composable get() = LocalLalaBrand.current.accentPrimary

/**
 * Crisp HD LALA LIVE Recharge Screen with Live Admin Panel Channel Controls:
 * - By default ONLY Official Merchant (Coin Sellers) is active (`googlePlayEnabled = false`, `localPayEnabled = false`).
 * - Google Play & Local Pay can be toggled ON/OFF live from CEO Admin Web Panel (`appSettings/paymentGateways`).
 * - Zero hardcoded package rates anywhere; payment channels are dynamic and backend-governed.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WalletScreen(
    initialTab: String,
    effectiveCoins: Long,
    effectivePoints: Long,
    pendingDiamonds: Long = 0L,
    frozenCoins: Long = 0L,
    financialFreezeActive: Boolean = false,
    financialFreezeMode: String = "none",
    financialFreezeReason: String = "",
    myLalaId: String = "",
    userCountryCode: String = "PK",
    isCeoOrCoinAdmin: Boolean = false,
    isCoinSeller: Boolean = false,
    officialCoinSellers: List<CoinSeller> = emptyList(),
    coinPackages: List<com.example.data.config.CoinPackageConfig> = com.example.data.config.CentralConfigDefaults.defaultCoinPackages,
    lookupUser: UserProfile? = null,
    isLookingUpUser: Boolean = false,
    lookupNotFoundQuery: String? = null,
    transactions: List<WalletTransaction>,
    withdrawals: List<WithdrawalRequest>,
    publicProfiles: List<PublicProfile> = emptyList(),
    onLookupUserById: (String) -> Unit = {},
    onAutoLookupUserById: (String) -> Unit = onLookupUserById,
    onClearLookupUser: () -> Unit = {},
    onTopUpOrTransferCoins: (target: UserProfile, amount: Long, note: String) -> Unit = { _, _, _ -> },
    onContactCoinSeller: (CoinSeller) -> Unit = {},
    onCopiedMessage: (String) -> Unit = {},
    onSubmitWithdrawal: (Long, String, String) -> Unit,
    onOpenCoinsTrading: () -> Unit,
    onOpenDiamondWallet: () -> Unit = {},
    onOpenCustomerService: () -> Unit = {},
    onBack: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION")
    effectivePoints; isCeoOrCoinAdmin; withdrawals
    @Suppress("UNUSED_EXPRESSION")
    onCopiedMessage; onSubmitWithdrawal; onOpenDiamondWallet

    var transferIdQuery by remember { mutableStateOf("") }
    var transferCoinsInput by remember { mutableStateOf("") }
    var showQuickSendById by remember { mutableStateOf(false) }

    LaunchedEffect(transferIdQuery) {
        val trimmed = transferIdQuery.trim()
        if (trimmed.isEmpty()) {
            onClearLookupUser()
            return@LaunchedEffect
        }
        val digits = CeoAdminEconomyEngine.normalizeQuery(trimmed).digitsOnly
        if (digits.length >= 3 || trimmed.length >= 3) {
            delay(220L)
            onAutoLookupUserById(trimmed)
        }
    }

    val context = LocalContext.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val gatewayRepo = remember(context) { PaymentGatewayRepository(context) }
    val gatewayConfig by remember(gatewayRepo) { gatewayRepo.observeConfig() }
        .collectAsStateWithLifecycle(initialValue = PaymentGatewayConfig())

    val visibleTabs = remember(gatewayConfig) {
        buildList {
            if (gatewayConfig.merchantEnabled) add(RechargeTab.MERCHANT)
            if (gatewayConfig.googlePlayEnabled) add(RechargeTab.GOOGLE_PLAY)
            if (gatewayConfig.localPayEnabled) add(RechargeTab.LOCAL_PAY)
        }.ifEmpty { listOf(RechargeTab.MERCHANT) }
    }

    var showHistoryDetails by remember { mutableStateOf(initialTab.equals("History", ignoreCase = true)) }
    var showCountryPicker by remember { mutableStateOf(false) }

    var selectedTab by remember(initialTab) {
        mutableStateOf(
            when {
                initialTab.equals("Local", ignoreCase = true) || initialTab.equals("Card", ignoreCase = true) -> RechargeTab.LOCAL_PAY
                initialTab.equals("GooglePlay", ignoreCase = true) -> RechargeTab.GOOGLE_PLAY
                else -> RechargeTab.MERCHANT
            }
        )
    }

    LaunchedEffect(visibleTabs) {
        if (selectedTab !in visibleTabs) {
            selectedTab = visibleTabs.first()
        }
    }

    // Local Pay state (only rendered when Admin Panel toggles Local Pay ON)
    var selectedCountry by remember { mutableStateOf(CountryRegionCatalog.findByIso("PK")) }
    val countryMethods = remember(selectedCountry.isoCode) {
        RechargeCatalog.localMethodsForCountry(selectedCountry.isoCode)
    }
    var selectedLocalMethod by remember(selectedCountry.isoCode) {
        mutableStateOf(countryMethods.firstOrNull() ?: "Epay")
    }

    // Merchant filter state
    var selectedMerchantPayment by remember { mutableStateOf("All") }
    var selectedAvailability by remember { mutableStateOf(MerchantAvailability.ALL) }
    var showPaymentFilterSheet by remember { mutableStateOf(false) }
    var showAvailabilitySheet by remember { mutableStateOf(false) }

    if (showHistoryDetails) {
        RechargeHistoryScreen(
            transactions = transactions,
            pendingFrozenGems = pendingDiamonds,
            onBack = { showHistoryDetails = false }
        )
        return
    }

    if (showCountryPicker) {
        CountryRegionPickerScreen(
            selectedIsoCode = selectedCountry.isoCode,
            onSelectCountry = { chosen ->
                selectedCountry = chosen
                showCountryPicker = false
            },
            onBack = { showCountryPicker = false }
        )
        return
    }

    BackHandler(onBack = onBack)

    val userCountryItem = remember(userCountryCode) {
        CoinSellerCountryHelper.resolveCountry(userCountryCode.ifBlank { "PK" })
    }
    var showAllCountrySellers by remember { mutableStateOf(false) }
    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }
    val allActiveSellers = remember(officialCoinSellers) {
        officialCoinSellers.filter { it.active }
    }
    val countryMatchedSellers = remember(allActiveSellers, userCountryItem.isoCode) {
        allActiveSellers.filter { seller ->
            val sellerIso = CoinSellerCountryHelper.normalizeIso(
                seller.countryCode.ifBlank { seller.countryName.ifBlank { "PK" } }
            )
            sellerIso.equals(userCountryItem.isoCode, ignoreCase = true)
        }
    }
    // Automatically show all active Official Coin Sellers when no seller is registered specifically for the default country
    val effectiveSellerPool = remember(showAllCountrySellers, countryMatchedSellers, allActiveSellers) {
        if (showAllCountrySellers || countryMatchedSellers.isEmpty()) allActiveSellers else countryMatchedSellers
    }
    val showingAllSellers = showAllCountrySellers || countryMatchedSellers.isEmpty()
    val filteredSellers = remember(effectiveSellerPool, profileByUid, selectedMerchantPayment, selectedAvailability, userCountryItem.isoCode) {
        effectiveSellerPool
            .filter { seller ->
                val isOnline = profileByUid[seller.sellerUid]?.online ?: seller.online
                val availOk = selectedAvailability == MerchantAvailability.ALL || isOnline
                val methods = seller.paymentMethods.ifEmpty {
                    CoinSellerCountryHelper.presetBanksForCountry(userCountryItem.isoCode)
                }
                val payOk = selectedMerchantPayment == "All" ||
                    methods.any { it.contains(selectedMerchantPayment, ignoreCase = true) } ||
                    (selectedMerchantPayment.contains("PayNow", ignoreCase = true) && methods.any {
                        it.contains("Easypaisa", ignoreCase = true) || it.contains("JazzCash", ignoreCase = true)
                    })
                availOk && payOk
            }
            .sortedWith(
                compareByDescending<CoinSeller> { seller ->
                    val iso = CoinSellerCountryHelper.normalizeIso(seller.countryCode.ifBlank { seller.countryName })
                    if (iso.equals(userCountryItem.isoCode, ignoreCase = true)) 1 else 0
                }.thenByDescending { it.todaySales.takeIf { s -> s > 0 } ?: it.totalOrders }
            )
    }

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush()),
        contentAlignment = Alignment.TopCenter
    ) {
        // Subtle Pro Ambient Top Glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(215.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to brand.accentPrimary.copy(alpha = if (brand.isDark) 0.18f else 0.10f),
                        0.55f to brand.gold.copy(alpha = if (brand.isDark) 0.06f else 0.04f),
                        1.0f to Color.Transparent
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("wallet_recharge_screen"),
            contentPadding = PaddingValues(bottom = 36.dp)
        ) {
            // 1. Header Bar (< + "Recharge" + Details History Icon)
            item(key = "recharge_top_bar") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(52.dp)
                        .padding(horizontal = 6.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("recharge_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = RechargeInk,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Text(
                        text = "Recharge",
                        color = RechargeInk,
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )

                    IconButton(
                        onClick = { showHistoryDetails = true },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .testTag("recharge_history_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = "Recharge Details History",
                            tint = RechargeInk,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }

            // 2. Centered Gold Coin + Live Coin Balance
            item(key = "recharge_balance_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GoldCCoinIcon(size = 32.dp)
                        Text(
                            text = numFmt.format(effectiveCoins),
                            color = RechargeInk,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Coin Balance",
                        color = RechargeMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (myLalaId.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "My ID: $myLalaId",
                            color = Color(0xFF4F46E5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (frozenCoins > 0L || financialFreezeActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFF1F2),
                            border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("wallet_financial_freeze_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Financial Security Hold Active (${com.example.data.security.FinancialFreezeMode.fromWire(financialFreezeMode).label})",
                                    color = Color(0xFFBE123C),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (frozenCoins > 0L) {
                                    Text(
                                        text = "Frozen Coins (Locked): ${numFmt.format(frozenCoins)} • Available: ${numFmt.format(effectiveCoins)}",
                                        color = Color(0xFF881337),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (financialFreezeReason.isNotBlank()) {
                                    Text(
                                        text = "Notice: $financialFreezeReason",
                                        color = Color(0xFF9F1239),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2b. Real-Time User ID Lookup & Send Coins Card
            item(key = "wallet_send_coins_by_id") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RechargeCardBg,
                    border = BorderStroke(1.dp, RechargeBorder),
                    shadowElevation = if (brand.isDark) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 12.dp)
                        .testTag("wallet_send_by_id_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showQuickSendById = !showQuickSendById },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = null,
                                    tint = Color(0xFF6D28D9),
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isCoinSeller) "Recharge User by ID" else "Send Coins by User ID",
                                        color = RechargeInk,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Type any User ID to verify their real name live",
                                        color = RechargeMuted,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                            Text(
                                text = if (showQuickSendById || lookupUser != null) "Hide" else "Open",
                                color = Color(0xFF6D28D9),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (showQuickSendById || lookupUser != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = transferIdQuery,
                                    onValueChange = { transferIdQuery = it },
                                    placeholder = { Text("Enter Lala ID (e.g. 20052849)", fontSize = 12.5.sp) },
                                    singleLine = true,
                                    trailingIcon = {
                                        when {
                                            isLookingUpUser -> CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = Color(0xFF6D28D9)
                                            )
                                            transferIdQuery.isNotEmpty() -> IconButton(
                                                onClick = {
                                                    transferIdQuery = ""
                                                    onClearLookupUser()
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Clear ID",
                                                    tint = RechargeMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF6D28D9),
                                        unfocusedBorderColor = Color(0xFFD5DAE8),
                                        focusedTextColor = RechargeInk,
                                        unfocusedTextColor = RechargeInk
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wallet_id_lookup_input")
                                )
                                Button(
                                    onClick = {
                                        if (transferIdQuery.isNotBlank()) onLookupUserById(transferIdQuery.trim())
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("wallet_id_lookup_find_btn")
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = "Find User", modifier = Modifier.size(18.dp))
                                }
                            }

                            if (isLookingUpUser) {
                                Text(
                                    text = "Finding account name...",
                                    color = Color(0xFF6D28D9),
                                    fontSize = 12.sp
                                )
                            } else if (lookupUser == null && !lookupNotFoundQuery.isNullOrBlank() && transferIdQuery.isNotBlank()) {
                                Text(
                                    text = "No user found for ID \"$lookupNotFoundQuery\".",
                                    color = Color(0xFFDC2626),
                                    fontSize = 12.sp
                                )
                            }

                            if (lookupUser != null) {
                                val parsedAmt = transferCoinsInput.trim().toLongOrNull() ?: 0L
                                val isSelf = myLalaId.isNotBlank() && lookupUser.lalaId == myLalaId
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelf) Color(0xFFEF4444).copy(alpha = 0.12f) else brand.accentPillBg,
                                    border = BorderStroke(1.dp, if (isSelf) Color(0xFFEF4444).copy(alpha = 0.45f) else RechargePurple.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("wallet_id_lookup_result_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        LalaAvatarBadge(
                                            name = lookupUser.displayName,
                                            avatarUri = lookupUser.avatarUri,
                                            size = 40.dp,
                                            highlightGold = !isSelf
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = lookupUser.displayName,
                                                color = RechargeInk,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "ID: ${lookupUser.lalaId.ifBlank { lookupUser.userId.take(10) }}",
                                                color = RechargeMuted,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = "Verified Recipient",
                                            tint = if (isSelf) Color(0xFFDC2626) else Color(0xFF16A34A),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = transferCoinsInput,
                                        onValueChange = { transferCoinsInput = it.filter(Char::isDigit) },
                                        placeholder = { Text("Coins amount", fontSize = 12.5.sp) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Color(0xFF6D28D9),
                                            unfocusedBorderColor = Color(0xFFD5DAE8),
                                            focusedTextColor = RechargeInk,
                                            unfocusedTextColor = RechargeInk
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("wallet_send_coins_amount_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (parsedAmt > 0L && !isSelf) {
                                                onTopUpOrTransferCoins(
                                                    lookupUser,
                                                    parsedAmt,
                                                    "Wallet transfer to ID ${lookupUser.lalaId}"
                                                )
                                                transferCoinsInput = ""
                                            }
                                        },
                                        enabled = parsedAmt > 0L && !isSelf,
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("wallet_send_coins_submit_btn")
                                    ) {
                                        Text("Send", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2b. Live Backend-Configured Official Coin Packages (synced in real time from Admin Panel)
            if (coinPackages.any { it.active }) {
                item(key = "wallet_live_coin_packages") {
                    val activePkgs = remember(coinPackages) {
                        coinPackages.filter { it.active }.sortedBy { it.sortOrder }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("wallet_live_coin_packages_section"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Official Coin Packages",
                            color = RechargeInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        activePkgs.chunked(2).forEach { rowPkgs ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPkgs.forEach { pkg ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = RechargeCardBg,
                                        border = BorderStroke(1.dp, RechargeBorder),
                                        shadowElevation = if (brand.isDark) 0.dp else 0.8.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                val firstSeller = filteredSellers.firstOrNull()
                                                if (firstSeller != null) {
                                                    onContactCoinSeller(firstSeller)
                                                } else {
                                                    onOpenCustomerService()
                                                }
                                            }
                                            .testTag("wallet_coin_pkg_${pkg.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${numFmt.format(pkg.coins)} Coins",
                                                    color = RechargeInk,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1
                                                )
                                                if (pkg.badge.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = brand.accentPillBg
                                                    ) {
                                                        Text(
                                                            text = pkg.badge,
                                                            color = brand.accentPillText,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (pkg.bonusCoins > 0L) {
                                                Text(
                                                    text = "+${numFmt.format(pkg.bonusCoins)} Bonus Coins",
                                                    color = Color(0xFF16A34A),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Text(
                                                text = pkg.priceLabel.ifBlank { "$${String.format(Locale.US, "%.2f", pkg.priceUsdCents / 100.0)}" },
                                                color = Color(0xFFD97706),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                if (rowPkgs.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Dynamic Channel Switcher (Only Merchant by default; extra tabs appear live when Admin Panel enables them)
            item(key = "recharge_tab_switcher") {
                if (visibleTabs.size > 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(top = 8.dp, bottom = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = RechargeSubtle,
                            border = BorderStroke(1.dp, RechargeBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                visibleTabs.forEach { tab ->
                                    val isActive = selectedTab == tab
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (isActive) RechargeCardBg else Color.Transparent)
                                            .clickable { selectedTab = tab }
                                            .testTag("recharge_tab_${tab.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = tab.label,
                                            color = if (isActive) RechargeInk else RechargeMuted,
                                            fontSize = 14.sp,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (RechargeTab.MERCHANT in visibleTabs) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFFF4D32),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = 12.dp, y = (-10).dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    GoldCCoinIcon(size = 11.dp)
                                    Text(
                                        text = "+30%",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Single active channel header (Merchant default)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RechargeCardBg,
                        border = BorderStroke(1.dp, RechargeBorder),
                        shadowElevation = if (brand.isDark) 0.dp else 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(top = 4.dp, bottom = 12.dp)
                            .testTag("recharge_tab_merchant")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Storefront,
                                    contentDescription = null,
                                    tint = RechargePurple,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Merchant Recharge",
                                    color = RechargeInk,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFFF4D32)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    GoldCCoinIcon(size = 12.dp)
                                    Text(
                                        text = "Best Rate +30%",
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Active Channel Body
            when (selectedTab) {
                RechargeTab.MERCHANT -> {
                    item(key = "merchant_trust_banner") {
                        MerchantTrustBanner()
                    }

                    // Filter Bar: Payment ▼ | Availability ▼
                    item(key = "merchant_filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MerchantFilterPill(
                                label = if (selectedMerchantPayment == "All") "Payment" else selectedMerchantPayment,
                                active = selectedMerchantPayment != "All",
                                onClick = { showPaymentFilterSheet = true },
                                modifier = Modifier.testTag("merchant_filter_payment")
                            )
                            MerchantFilterPill(
                                label = if (selectedAvailability == MerchantAvailability.ALL) "Availability" else selectedAvailability.label,
                                active = selectedAvailability != MerchantAvailability.ALL,
                                onClick = { showAvailabilitySheet = true },
                                modifier = Modifier.testTag("merchant_filter_availability")
                            )
                            if (allActiveSellers.size > countryMatchedSellers.size && countryMatchedSellers.isNotEmpty()) {
                                MerchantFilterPill(
                                    label = if (showAllCountrySellers) "All (${allActiveSellers.size})" else userCountryItem.isoCode,
                                    active = showAllCountrySellers,
                                    onClick = { showAllCountrySellers = !showAllCountrySellers },
                                    modifier = Modifier.testTag("merchant_filter_all_countries")
                                )
                            }
                        }
                    }

                    // Top Coin Sellers Warm-Cream Container
                    item(key = "merchant_top_sellers_container") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (brand.isDark) brand.gold.copy(alpha = 0.08f) else Color(0xFFFFF8ED),
                            border = BorderStroke(1.dp, if (brand.isDark) brand.gold.copy(alpha = 0.28f) else Color(0xFFFFE5B8)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = Color(0xFFFF6B2B),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = if (showingAllSellers) {
                                                "Official Coin Sellers"
                                            } else {
                                                "${userCountryItem.flag} ${userCountryItem.name} Coin Sellers"
                                            },
                                            color = if (brand.isDark) brand.gold else Color(0xFF4A2506),
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = brand.accentPillBg
                                    ) {
                                        Text(
                                            text = "${filteredSellers.size} Verified",
                                            color = brand.accentPillText,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (showingAllSellers) {
                                        "Official LALA LIVE Coin Sellers · Direct WhatsApp & Supported Banks"
                                    } else {
                                        "Official ${userCountryItem.name} Merchants · Direct WhatsApp & Supported Banks"
                                    },
                                    color = if (brand.isDark) brand.inkMuted else Color(0xFF9C7B52),
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.padding(top = 3.dp, bottom = 12.dp)
                                )

                                if (filteredSellers.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = RechargeCardBg,
                                        border = BorderStroke(1.dp, RechargeBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(text = userCountryItem.flag, fontSize = 28.sp)
                                            Text(
                                                text = if (allActiveSellers.isEmpty()) {
                                                    "No Official Coin Sellers available yet"
                                                } else {
                                                    "No Coin Sellers match this filter"
                                                },
                                                color = RechargeInk,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            )
                                            Text(
                                                text = "Verified Official Coin Sellers appointed by the CEO appear here with their name and contact.",
                                                color = RechargeMuted,
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        filteredSellers.forEachIndexed { idx, seller ->
                                            val linkedProfile = profileByUid[seller.sellerUid]
                                            val isOnline = linkedProfile?.online ?: seller.online
                                            val avatarUri = linkedProfile?.avatarUri ?: seller.avatarUri
                                            val resolvedName = seller.displayName.trim()
                                                .ifBlank { linkedProfile?.displayName?.trim().orEmpty() }
                                                .ifBlank { "Coin Seller ${seller.lalaId}" }
                                            MerchantSellerCard(
                                                rank = idx + 1,
                                                seller = seller.copy(displayName = resolvedName),
                                                avatarUri = avatarUri,
                                                isOnline = isOnline,
                                                onWhatsAppClick = {
                                                    CoinSellerCountryHelper.launchWhatsAppForSeller(
                                                        context = context,
                                                        seller = seller,
                                                        buyerLalaId = myLalaId
                                                    )
                                                },
                                                onChatClick = { onContactCoinSeller(seller) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "merchant_footer_support") {
                        RechargeSupportFooter(onOpenCustomerService = onOpenCustomerService)
                    }
                }

                RechargeTab.GOOGLE_PLAY -> {
                    item(key = "gp_dynamic_channel_card") {
                        DynamicGatewayStatusCard(
                            icon = Icons.Rounded.Shop,
                            iconTint = Color(0xFF16A34A),
                            badgeBg = Color(0xFFDCFCE7),
                            title = "Google Play Recharge",
                            subtitle = if (gatewayConfig.googlePlayMerchantId.isNotBlank()) {
                                "Connected to Google Play Billing (${gatewayConfig.googlePlayMerchantId}). Live Play Store product pricing syncs directly from your Play Console."
                            } else {
                                "Google Play channel is enabled by Admin. Connect Play Console product SKUs to display live regional Play Store prices."
                            },
                            primaryActionLabel = "Open Merchant Coin Sellers",
                            onPrimaryAction = {
                                if (RechargeTab.MERCHANT in visibleTabs) selectedTab = RechargeTab.MERCHANT
                                else onOpenCustomerService()
                            }
                        )
                    }

                    item(key = "gp_footer_support") {
                        RechargeSupportFooter(onOpenCustomerService = onOpenCustomerService)
                    }
                }

                RechargeTab.LOCAL_PAY -> {
                    item(key = "lp_agent_banner") {
                        AgentWalletPromoStrip(onGoClick = onOpenCoinsTrading)
                    }

                    item(key = "lp_payment_method_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Payment method",
                                color = RechargeInk,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = RechargeCardBg,
                                border = BorderStroke(1.dp, RechargeBorder),
                                modifier = Modifier
                                    .clickable { showCountryPicker = true }
                                    .testTag("local_pay_country_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(text = selectedCountry.flag, fontSize = 16.sp)
                                    Text(
                                        text = selectedCountry.isoCode,
                                        color = RechargeInk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Select country",
                                        tint = RechargeInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "lp_method_chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            countryMethods.forEach { method ->
                                val active = selectedLocalMethod == method
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) brand.accentPillBg else RechargeCardBg,
                                    border = BorderStroke(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) RechargePurple else RechargeBorder
                                    ),
                                    modifier = Modifier
                                        .clickable { selectedLocalMethod = method }
                                        .testTag("local_pay_method_${method.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = method,
                                            color = if (active) RechargePurple else RechargeInk,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (active) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = RechargePurple,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "lp_dynamic_channel_card") {
                        Spacer(modifier = Modifier.height(10.dp))
                        DynamicGatewayStatusCard(
                            icon = Icons.Rounded.Payments,
                            iconTint = RechargePurple,
                            badgeBg = Color(0xFFF3E8FF),
                            title = "${selectedCountry.name} • $selectedLocalMethod",
                            subtitle = if (gatewayConfig.isLocalGatewayConnected()) {
                                "Connected to ${gatewayConfig.localPayApiBaseUrl}. Live rates and instant checkout sessions are fetched directly from your payment gateway."
                            } else {
                                "Local Pay channel is enabled by Admin. Configure your Local Pay gateway API URL in CEO Admin Panel to publish live packages."
                            },
                            primaryActionLabel = "Recharge via Official Merchant",
                            onPrimaryAction = {
                                if (RechargeTab.MERCHANT in visibleTabs) selectedTab = RechargeTab.MERCHANT
                                else onOpenCustomerService()
                            }
                        )
                    }

                    item(key = "lp_footer_support") {
                        RechargeSupportFooter(onOpenCustomerService = onOpenCustomerService)
                    }
                }
            }
        }
    }

    // Merchant Payment Filter Bottom Sheet
    if (showPaymentFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPaymentFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = RechargeCardBg,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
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
                        text = "Payment",
                        color = RechargeInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = { showPaymentFilterSheet = false },
                        modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = RechargeMuted)
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RechargeCatalog.allMerchantPaymentMethods.forEach { method ->
                        val active = selectedMerchantPayment == method
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) brand.accentPillBg else RechargeSubtle,
                            border = BorderStroke(if (active) 1.3.dp else 1.dp, if (active) RechargePurple else RechargeBorder),
                            modifier = Modifier.clickable {
                                selectedMerchantPayment = method
                                showPaymentFilterSheet = false
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = method,
                                    color = if (active) brand.accentPillText else RechargeInk,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = RechargePurple,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Merchant Availability Bottom Sheet
    if (showAvailabilitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showAvailabilitySheet = false },
            containerColor = RechargeCardBg,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MerchantAvailability.entries.forEach { option ->
                    val isSelected = selectedAvailability == option
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedAvailability = option
                                showAvailabilitySheet = false
                            }
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = option.label,
                            color = if (isSelected) RechargePurple else RechargeInk,
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    HorizontalDivider(color = RechargeBorder, thickness = 0.8.dp)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAvailabilitySheet = false }
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        color = RechargeMuted,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicGatewayStatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    badgeBg: Color,
    title: String,
    subtitle: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = RechargeCardBg,
        border = BorderStroke(1.dp, RechargeBorder),
        shadowElevation = if (LocalLalaBrand.current.isDark) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
            }
            Text(
                text = title,
                color = RechargeInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = RechargeMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onPrimaryAction,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RechargePurple),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(
                    text = primaryActionLabel,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun AgentWalletPromoStrip(onGoClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFF4DC),
        border = BorderStroke(1.dp, Color(0xFFFFDE9E)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clickable(onClick = onGoClick)
            .testTag("local_pay_agent_wallet_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFB22C)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Agent Wallet Transfer",
                    color = Color(0xFF5A3304),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Bulk coin top-up & official coin trading",
                    color = Color(0xFF91672A),
                    fontSize = 11.5.sp
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFFF8D21)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Go", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MerchantTrustBanner() {
    val brand = LocalLalaBrand.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (brand.isDark) Color(0xFF1E3A8A).copy(alpha = 0.22f) else Color(0xFFEEF7FF),
        border = BorderStroke(1.dp, if (brand.isDark) Color(0xFF3B82F6).copy(alpha = 0.35f) else Color(0xFFD2E8FF)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "Verified Official Sellers",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Official Coin Seller Deposit Protection",
                    color = if (brand.isDark) Color(0xFFBFDBFE) else Color(0xFF1E3A8A),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Every listed merchant is verified by LALA LIVE for safe, instant coin delivery.",
                    color = if (brand.isDark) brand.inkMuted else Color(0xFF47639E),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun MerchantFilterPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brand = LocalLalaBrand.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) brand.accentPillBg else RechargeCardBg,
        border = BorderStroke(1.dp, if (active) RechargePurple else RechargeBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                color = if (active) brand.accentPillText else RechargeInk,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = if (active) RechargePurple else RechargeMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MerchantSellerCard(
    rank: Int,
    seller: CoinSeller,
    avatarUri: String?,
    isOnline: Boolean,
    onWhatsAppClick: () -> Unit,
    onChatClick: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val country = remember(seller.countryCode, seller.countryName) {
        CoinSellerCountryHelper.resolveCountry(seller.countryCode.ifBlank { seller.countryName })
    }
    val flag = seller.countryFlag.ifBlank { country.flag }
    val methods = seller.paymentMethods.ifEmpty {
        CoinSellerCountryHelper.presetBanksForCountry(country.isoCode).take(4)
    }
    val hasWhatsApp = seller.whatsappNumber.filter(Char::isDigit).length >= 7

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RechargeCardBg,
        border = BorderStroke(1.dp, RechargeBorder),
        shadowElevation = if (brand.isDark) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = if (hasWhatsApp) onWhatsAppClick else onChatClick)
            .testTag("merchant_seller_card_${seller.sellerUid}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Rank Pill
                val rankBg = when (rank) {
                    1 -> Color(0xFFFFB703)
                    2 -> Color(0xFF94A3B8)
                    3 -> Color(0xFFD97706)
                    else -> Color(0xFFF1F2F6)
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(rankBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$rank",
                        color = if (rank <= 3) Color.White else RechargeMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Box {
                    FramedUserAvatar(
                        avatarUri = avatarUri,
                        displayName = seller.displayName.ifBlank { "Coin Seller" },
                        frameId = null,
                        size = 48.dp,
                        userLevel = 1,
                        vipTier = 0
                    )
                    if (isOnline) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                                .border(2.dp, Color.White, CircleShape)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(text = flag, fontSize = 15.sp)
                        Text(
                            text = seller.displayName.ifBlank { "Official Merchant" },
                            color = RechargeInk,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isOnline) Color(0xFFDCFCE7) else Color(0xFFF3F4F6)
                        ) {
                            Text(
                                text = if (isOnline) "Online" else "Offline",
                                color = if (isOnline) Color(0xFF15803D) else RechargeMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    Text(
                        text = "ID: ${seller.lalaId}  •  ${seller.countryName.ifBlank { country.name }}",
                        color = RechargeMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = methods.take(5).joinToString(" · "),
                        color = if (brand.isDark) brand.gold else Color(0xFF9A6728),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (seller.bankAccountDetails.isNotBlank()) {
                        Text(
                            text = seller.bankAccountDetails,
                            color = RechargeMuted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasWhatsApp) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF22C55E), Color(0xFF15803D))))
                            .clickable(onClick = onWhatsAppClick)
                            .testTag("merchant_seller_whatsapp_${seller.sellerUid}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "WhatsApp Recharge",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .weight(if (hasWhatsApp) 0.8f else 1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFF8F24), Color(0xFFFF5A1F))))
                        .clickable(onClick = onChatClick)
                        .testTag("merchant_seller_chat_${seller.sellerUid}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "In-App Chat",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RechargeSupportFooter(onOpenCustomerService: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 8.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        val annotated = buildAnnotatedString {
            append("Need help with recharge? ")
            withStyle(
                SpanStyle(
                    color = RechargePurple,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            ) {
                append("Contact 24/7 Customer Service")
            }
        }
        Text(
            text = annotated,
            color = RechargeMuted,
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenCustomerService)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("recharge_customer_service_link")
        )
    }
}

@Composable
internal fun GoldCCoinIcon(size: Dp = 28.dp) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.linearGradient(
                    listOf(Color(0xFFFFF294), Color(0xFFFFC125), Color(0xFFDF8500)),
                    start = Offset(0f, 0f),
                    end = Offset(this.size.width, this.size.height)
                ),
                radius = r
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFEE7C), Color(0xFFF7B118)),
                    center = Offset(r * 0.85f, r * 0.8f),
                    radius = r * 0.9f
                ),
                radius = r * 0.78f
            )
            drawCircle(
                color = Color(0xFFFFFAC9).copy(alpha = 0.8f),
                radius = r * 0.78f,
                style = Stroke(width = r * 0.085f)
            )
        }
        Text(
            text = "C",
            color = Color(0xFFB35F00),
            fontSize = (size.value * 0.52f).sp,
            fontWeight = FontWeight.Black
        )
    }
}

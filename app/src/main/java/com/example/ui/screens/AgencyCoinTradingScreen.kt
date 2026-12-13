package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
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
import com.example.data.*
import com.example.data.policy.ExchangeTransactionRecord
import com.example.data.policy.PlatformPolicyConfig
import com.example.ui.components.LalaAvatarBadge
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TradeBg = Color(0xFF0A0912)
private val TradeCard = Color(0xFF151221)
private val TradeGold = Color(0xFFF5C451)
private val TradeGoldSoft = Color(0xFFFFE6A3)
private val TradePurple = Color(0xFF8B5CF6)
private val TradeEmerald = Color(0xFF22C55E)
private val TradeCrimson = Color(0xFFEF4444)
private val TradeMuted = Color(0xFFA8A3BA)

private fun fmtTradeNum(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

/**
 * Approved Agency Coin Trading & CEO Mobile Coin Management Hub.
 *
 * Automatically unlocked for every Approved Agency (`agent.status == "approved"` or `profile.agentActive`),
 * active Official Coin Sellers, and the CEO account:
 * - Tab 0: Sell / Transfer Coins (Recipient User ID lookup, available balance selector, amount + note,
 *   confirmation dialog, instant atomic transaction, receipt banner, and real-time trade history).
 * - Tab 1: Gems -> Coins Exchange (lets agencies convert earned Gems directly into Tradable Coins).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgencyCoinTradingScreen(
    currentUid: String,
    profile: UserProfile?,
    myAgent: AgentProfile?,
    myCoinSeller: CoinSeller?,
    isCeo: Boolean,
    availableGems: Long,
    availableCoins: Long,
    lookupUser: UserProfile?,
    isLookingUpUser: Boolean = false,
    lookupNotFoundQuery: String? = null,
    recharges: List<CoinRecharge>,
    lastTransferReceipt: String?,
    txBusy: Boolean,
    policy: PlatformPolicyConfig,
    exchangeHistory: List<ExchangeTransactionRecord>,
    walletTransactions: List<WalletTransaction>,
    onLookupUser: (String) -> Unit,
    onAutoLookupUser: (String) -> Unit = onLookupUser,
    onClearLookupUser: () -> Unit = {},
    onAgencyTransferCoins: (agencyName: String, target: UserProfile, amountCoins: Long, sourceWallet: String, note: String) -> Unit,
    onSellerTransferCoins: (target: UserProfile, amountCoins: Long, packageLabel: String, note: String) -> Unit,
    onCeoAdjustCoins: (target: UserProfile, amountCoins: Long, direction: String, note: String) -> Unit,
    onExecuteExchange: (gemsAmount: Long, targetWalletType: String) -> Unit,
    onDismissReceipt: () -> Unit,
    onOpenDiamondWallet: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Coin Trading / Sell Coins, 1 = Gems -> Coins Exchange

    if (selectedTab == 1) {
        Column(modifier = Modifier.fillMaxSize().background(TradeBg)) {
            TieredExchangeCenterScreen(
                profile = profile,
                availableGems = availableGems,
                availableCoins = availableCoins,
                policy = policy,
                exchangeHistory = exchangeHistory,
                walletTransactions = walletTransactions,
                onExecuteExchange = onExecuteExchange,
                onOpenDiamondWallet = onOpenDiamondWallet,
                onBack = { selectedTab = 0 }
            )
        }
        return
    }

    val isApprovedAgency = myAgent?.status.equals("approved", ignoreCase = true) || profile?.agentActive == true
    val isActiveSeller = myCoinSeller?.active == true
    val tradableBalance = (profile?.tradableCoinsBalance ?: 0L).coerceAtLeast(0L)
    val mainCoinsBalance = availableCoins.coerceAtLeast(0L)
    val sellerStockBalance = (myCoinSeller?.coinBalance ?: 0L).coerceAtLeast(0L)

    // Choose default source mode intelligently
    // Modes: "agency_tradable", "agency_coins", "seller_stock", "ceo_direct"
    var tradeMode by remember(isCeo, isActiveSeller, isApprovedAgency, tradableBalance, mainCoinsBalance) {
        mutableStateOf(
            when {
                isCeo && !isApprovedAgency && !isActiveSeller -> "ceo_direct"
                isActiveSeller -> "seller_stock"
                tradableBalance > 0L -> "agency_tradable"
                else -> "agency_coins"
            }
        )
    }
    var ceoDirection by remember { mutableStateOf("add") } // "add" | "deduct"
    var searchQuery by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var showConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            onClearLookupUser()
            return@LaunchedEffect
        }
        val digits = CeoAdminEconomyEngine.normalizeQuery(trimmed).digitsOnly
        if (digits.length >= 3 || trimmed.length >= 3) {
            delay(220L)
            onAutoLookupUser(trimmed)
        }
    }

    val parsedAmount = amountInput.trim().toLongOrNull() ?: 0L
    val activeSourceBalance = when (tradeMode) {
        "seller_stock" -> sellerStockBalance
        "agency_tradable" -> tradableBalance
        "agency_coins" -> mainCoinsBalance
        else -> Long.MAX_VALUE
    }
    val activeSourceLabel = when (tradeMode) {
        "seller_stock" -> "Official Seller Stock"
        "agency_tradable" -> "Agency Tradable Coins"
        "agency_coins" -> "Agency Main Coin Wallet"
        else -> if (ceoDirection == "add") "CEO Unlimited Mint Credit" else "CEO Direct Deduction"
    }
    val isSelfTarget = lookupUser != null && lookupUser.userId == currentUid && tradeMode != "ceo_direct"
    val insufficientBalance = tradeMode != "ceo_direct" && parsedAmount > activeSourceBalance
    val canSubmit = !txBusy &&
        lookupUser != null &&
        !isSelfTarget &&
        parsedAmount > 0L &&
        !insufficientBalance

    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }

    Scaffold(
        containerColor = TradeBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF120F1E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = TradeGold
                ),
                title = {
                    Column {
                        Text(
                            text = if (isCeo && !isApprovedAgency) "CEO Coin Management" else "Agency Coin Trading",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp
                        )
                        Text(
                            text = when {
                                isApprovedAgency -> "${myAgent?.agencyName?.ifBlank { "Approved Agency" } ?: "Approved Agency"} • Authorized Trader"
                                isActiveSeller -> "Official Coin Seller • ${myCoinSeller?.sellerCode.orEmpty()}"
                                else -> "CEO Direct Wallet Control"
                            },
                            fontSize = 11.sp,
                            color = TradeGoldSoft
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("agency_coin_trading_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.testTag("agency_coin_trading_exchange_tab")
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = TradeGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gems→Coins", color = TradeGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("agency_trade_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Balance Overview Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = TradeCard,
                    border = BorderStroke(1.dp, TradeGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF23163D), Color(0xFF161124))
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Available Trading Balances",
                                    color = TradeGoldSoft,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TradeEmerald.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, TradeEmerald.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        color = TradeEmerald,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BalanceMetricBox(
                                    label = "Tradable Coins",
                                    value = fmtTradeNum(tradableBalance),
                                    highlight = tradeMode == "agency_tradable",
                                    modifier = Modifier.weight(1f)
                                )
                                BalanceMetricBox(
                                    label = "Main Wallet Coins",
                                    value = fmtTradeNum(mainCoinsBalance),
                                    highlight = tradeMode == "agency_coins",
                                    modifier = Modifier.weight(1f)
                                )
                                if (isActiveSeller) {
                                    BalanceMetricBox(
                                        label = "Seller Stock",
                                        value = fmtTradeNum(sellerStockBalance),
                                        highlight = tradeMode == "seller_stock",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Source Wallet / Mode Switcher Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isApprovedAgency) {
                                    FilterChip(
                                        selected = tradeMode == "agency_tradable",
                                        onClick = { tradeMode = "agency_tradable" },
                                        label = { Text("Tradable", fontSize = 11.5.sp) },
                                        modifier = Modifier.testTag("trade_src_tradable")
                                    )
                                    FilterChip(
                                        selected = tradeMode == "agency_coins",
                                        onClick = { tradeMode = "agency_coins" },
                                        label = { Text("Main Coins", fontSize = 11.5.sp) },
                                        modifier = Modifier.testTag("trade_src_main")
                                    )
                                }
                                if (isActiveSeller) {
                                    FilterChip(
                                        selected = tradeMode == "seller_stock",
                                        onClick = { tradeMode = "seller_stock" },
                                        label = { Text("Seller Stock", fontSize = 11.5.sp) },
                                        modifier = Modifier.testTag("trade_src_seller")
                                    )
                                }
                                if (isCeo) {
                                    FilterChip(
                                        selected = tradeMode == "ceo_direct",
                                        onClick = { tradeMode = "ceo_direct" },
                                        label = { Text("CEO Direct", fontSize = 11.5.sp) },
                                        modifier = Modifier.testTag("trade_src_ceo")
                                    )
                                }
                            }

                            if (tradeMode == "ceo_direct" && isCeo) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = ceoDirection == "add",
                                        onClick = { ceoDirection = "add" },
                                        label = { Text("+ Add Coins (Unlimited)", fontSize = 12.sp) }
                                    )
                                    FilterChip(
                                        selected = ceoDirection == "deduct",
                                        onClick = { ceoDirection = "deduct" },
                                        label = { Text("- Deduct Coins", fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Receipt Success Banner
            if (!lastTransferReceipt.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E291C),
                        border = BorderStroke(1.dp, TradeEmerald.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth().testTag("agency_trade_receipt_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Success", tint = TradeEmerald)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Transaction Confirmed", color = TradeEmerald, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                Text(lastTransferReceipt, color = Color.White, fontSize = 12.sp)
                            }
                            IconButton(onClick = onDismissReceipt) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White.copy(alpha = 0.7f))
                            }
                        }
                    }
                }
            }

            // Step 1: Recipient User ID Lookup
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TradeCard,
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "1. Find Recipient by User ID",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Enter Lala ID (e.g. 20052849) or Name", fontSize = 12.5.sp) },
                                singleLine = true,
                                trailingIcon = {
                                    when {
                                        isLookingUpUser -> CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = TradeGold
                                        )
                                        searchQuery.isNotEmpty() -> IconButton(
                                            onClick = {
                                                searchQuery = ""
                                                onClearLookupUser()
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Clear ID",
                                                tint = TradeMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = TradeGold,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                    focusedPlaceholderColor = TradeMuted,
                                    unfocusedPlaceholderColor = TradeMuted
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agency_trade_user_id_input")
                            )
                            Button(
                                onClick = {
                                    if (searchQuery.isNotBlank()) onLookupUser(searchQuery.trim())
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TradePurple),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("agency_trade_find_user_btn")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "Find user", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Find", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (isLookingUpUser) {
                            Text(
                                text = "Finding account name for ID...",
                                color = TradeGoldSoft,
                                fontSize = 11.5.sp,
                                modifier = Modifier.testTag("agency_trade_lookup_loading")
                            )
                        } else if (lookupUser == null && !lookupNotFoundQuery.isNullOrBlank() && searchQuery.isNotBlank()) {
                            Text(
                                text = "No user found for \"$lookupNotFoundQuery\". Check the ID number.",
                                color = TradeCrimson,
                                fontSize = 11.5.sp,
                                modifier = Modifier.testTag("agency_trade_lookup_not_found")
                            )
                        }

                        if (lookupUser != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelfTarget) Color(0xFF31121D) else Color(0xFF1F1933),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelfTarget) TradeCrimson else TradeGold.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("agency_trade_found_user_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LalaAvatarBadge(
                                        name = lookupUser.displayName,
                                        avatarUri = lookupUser.avatarUri,
                                        size = 44.dp,
                                        highlightGold = !isSelfTarget
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lookupUser.displayName,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "ID: ${lookupUser.lalaId.ifBlank { lookupUser.userId.take(10) }} • ${lookupUser.countryName ?: lookupUser.countryCode}",
                                            color = TradeMuted,
                                            fontSize = 11.5.sp
                                        )
                                        if (isSelfTarget) {
                                            Text(
                                                text = "Cannot transfer coins to your own account.",
                                                color = TradeCrimson,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = if (isSelfTarget) Icons.Default.Block else Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = if (isSelfTarget) TradeCrimson else TradeEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Enter Amount & Execute Transfer
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TradeCard,
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "2. Coin Amount & Confirmation",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { raw -> amountInput = raw.filter { it.isDigit() }.take(12) },
                            label = { Text("Coins Amount") },
                            placeholder = { Text("e.g. 10000") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = insufficientBalance,
                            supportingText = {
                                if (insufficientBalance) {
                                    Text(
                                        "Insufficient $activeSourceLabel balance (${fmtTradeNum(activeSourceBalance)} available)",
                                        color = TradeCrimson
                                    )
                                } else if (tradeMode != "ceo_direct") {
                                    Text(
                                        "Available in $activeSourceLabel: ${fmtTradeNum(activeSourceBalance)} coins",
                                        color = TradeMuted
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TradeGold,
                                unfocusedTextColor = TradeGold,
                                focusedBorderColor = TradeGold,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                focusedLabelColor = TradeGoldSoft,
                                unfocusedLabelColor = TradeMuted
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("agency_trade_amount_input")
                        )

                        // Quick Preset Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1_000L, 5_000L, 10_000L, 50_000L, 100_000L).forEach { preset ->
                                AssistChip(
                                    onClick = { amountInput = preset.toString() },
                                    label = {
                                        Text(
                                            text = if (preset >= 1000L) "${preset / 1000}K" else "$preset",
                                            fontSize = 11.sp,
                                            color = TradeGoldSoft,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { if (it.length <= 140) noteInput = it },
                            label = { Text("Reference / Note (Optional)") },
                            placeholder = { Text("e.g. Agency coin sale order") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = TradePurple,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                focusedLabelColor = TradeMuted,
                                unfocusedLabelColor = TradeMuted
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { showConfirmDialog = true },
                            enabled = canSubmit,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (tradeMode == "ceo_direct" && ceoDirection == "deduct") TradeCrimson else TradeGold,
                                contentColor = Color(0xFF140D1E)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("agency_trade_submit_btn")
                        ) {
                            if (txBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = Color(0xFF140D1E)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Processing Transfer...", fontWeight = FontWeight.ExtraBold)
                            } else {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        tradeMode == "ceo_direct" && ceoDirection == "deduct" -> "Deduct ${fmtTradeNum(parsedAmount)} Coins"
                                        tradeMode == "ceo_direct" -> "Credit ${fmtTradeNum(parsedAmount)} Coins"
                                        else -> "Transfer ${fmtTradeNum(parsedAmount)} Coins"
                                    },
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            // Recent Coin Trading Transaction History
            item {
                Text(
                    text = "Recent Coin Trading History (${recharges.size})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            if (recharges.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = TradeCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No coin trading transactions yet. Look up a User ID above to transfer coins.",
                            color = TradeMuted,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(recharges, key = { it.id.ifBlank { it.receiptNumber } }) { rec ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TradeCard,
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${rec.targetName} (ID ${rec.targetLalaId})",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${rec.receiptNumber} • ${rec.packageLabel}",
                                    color = TradeMuted,
                                    fontSize = 11.sp
                                )
                                rec.createdAt?.toDate()?.let { d ->
                                    Text(
                                        text = dateFmt.format(d),
                                        color = TradeMuted.copy(alpha = 0.8f),
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                            Text(
                                text = "${if (rec.direction == "deduct") "-" else "+"}${fmtTradeNum(rec.amountCoins)} 🪙",
                                color = if (rec.direction == "deduct") TradeCrimson else TradeGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog && lookupUser != null) {
        val afterBalance = (activeSourceBalance - parsedAmount).coerceAtLeast(0L)
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = Color(0xFF1A162B),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E0EC),
            title = {
                Text(
                    text = if (tradeMode == "ceo_direct") "Confirm CEO Coin Action" else "Confirm Coin Transfer",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recipient: ${lookupUser.displayName} (ID ${lookupUser.lalaId.ifBlank { lookupUser.userId.take(8) }})")
                    Text("Amount: ${fmtTradeNum(parsedAmount)} coins", color = TradeGold, fontWeight = FontWeight.Bold)
                    Text("Source: $activeSourceLabel")
                    if (tradeMode != "ceo_direct") {
                        Text(
                            "Your balance after transfer: ${fmtTradeNum(afterBalance)} coins",
                            color = TradeGoldSoft,
                            fontSize = 12.5.sp
                        )
                    }
                    if (noteInput.isNotBlank()) {
                        Text("Note: ${noteInput.trim()}", color = TradeMuted, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        when (tradeMode) {
                            "ceo_direct" -> onCeoAdjustCoins(lookupUser, parsedAmount, ceoDirection, noteInput.trim())
                            "seller_stock" -> onSellerTransferCoins(lookupUser, parsedAmount, "Official Coin Seller", noteInput.trim())
                            "agency_coins" -> onAgencyTransferCoins(
                                myAgent?.agencyName ?: profile?.agencyName.orEmpty(),
                                lookupUser,
                                parsedAmount,
                                "coins",
                                noteInput.trim()
                            )
                            else -> onAgencyTransferCoins(
                                myAgent?.agencyName ?: profile?.agencyName.orEmpty(),
                                lookupUser,
                                parsedAmount,
                                "tradable",
                                noteInput.trim()
                            )
                        }
                        amountInput = ""
                        noteInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TradeGold, contentColor = Color(0xFF140D1E)),
                    modifier = Modifier.testTag("agency_trade_confirm_dialog_btn")
                ) {
                    Text("Confirm Transfer", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = TradeMuted)
                }
            }
        )
    }
}

@Composable
private fun BalanceMetricBox(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) Color(0xFF2B1D4A) else Color(0xFF1A152B),
        border = BorderStroke(
            width = if (highlight) 1.2.dp else 0.6.dp,
            color = if (highlight) TradeGold else Color.White.copy(alpha = 0.12f)
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(label, fontSize = 10.5.sp, color = TradeMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = 14.sp, color = TradeGold, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

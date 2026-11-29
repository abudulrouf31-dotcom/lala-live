package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.LalaAvatarBadge
import com.example.ui.components.VerifiedOfficialTag

// --- 1. USER & COIN MANAGEMENT SYSTEM (BLACK + GOLD LUXURY) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseUserManagementScreen(
    users: List<UserProfile>,
    sellers: List<CoinSeller> = emptyList(),
    agencies: List<AgentProfile> = emptyList(),
    canEditUsers: Boolean,
    canAdjustCoins: Boolean,
    isCeo: Boolean,
    coinAdjustLimit: Long,
    inspectedWalletTx: List<WalletTransaction>,
    onInspectWallet: (String) -> Unit,
    onUpdateUser: (UserProfile, String, String, Int, String, String) -> Unit,
    onAdjustCoins: (UserProfile, Long, String, String, String) -> Unit,
    onAdjustAgencyCoins: (AgentProfile, Long, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onAdjustSellerStock: (CoinSeller, Long, String, String) -> Unit = { _, _, _, _ -> },
    onOpenAssignItems: () -> Unit = {},
    onOpenTransactionHistory: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var search by remember { mutableStateOf("") }
    var recipientTab by remember { mutableStateOf("users") } // users | agencies | sellers
    var statusFilter by remember { mutableStateOf("all") }
    var selectedUser by remember { mutableStateOf<UserProfile?>(null) }
    var selectedAgencyForCoins by remember { mutableStateOf<AgentProfile?>(null) }
    var selectedSellerForStock by remember { mutableStateOf<CoinSeller?>(null) }
    var walletHistoryUser by remember { mutableStateOf<UserProfile?>(null) }

    val filtered = remember(users, search, statusFilter) {
        users.filter { u ->
            val matchStatus = statusFilter == "all" || u.accountStatus == statusFilter
            val matchQuery = search.isBlank() || CeoAdminEconomyEngine.matchUser(search, u) != null
            matchStatus && matchQuery
        }
    }
    val filteredAgencies = remember(agencies, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) agencies else agencies.filter {
            it.agencyName.lowercase().contains(q) || it.inviteCode.lowercase().contains(q) || (it.ownerName ?: "").lowercase().contains(q) || it.agentUid.lowercase().contains(q)
        }
    }
    val filteredSellers = remember(sellers, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) sellers else sellers.filter {
            it.displayName.lowercase().contains(q) || it.lalaId.lowercase().contains(q) || it.sellerCode.lowercase().contains(q) || it.sellerUid.lowercase().contains(q)
        }
    }

    CeoLuxuryTheme {
        Scaffold(
            containerColor = CeoLuxuryColors.ObsidianBg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = CeoLuxuryColors.ObsidianSurface,
                        titleContentColor = CeoLuxuryColors.InkPrimary,
                        navigationIconContentColor = CeoLuxuryColors.LuxuryGold
                    ),
                    title = { Text("User & Coin Control (${filtered.size})", fontWeight = FontWeight.ExtraBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("user_mgmt_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .widthIn(max = 820.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    CeoGoldSearchField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "Search by UID, Lala ID, username, agency, or seller code",
                        modifier = Modifier.testTag("user_mgmt_search")
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = recipientTab == "users",
                            onClick = { recipientTab = "users" },
                            label = { Text("Users (${filtered.size})") },
                            modifier = Modifier.testTag("coin_tab_users")
                        )
                        FilterChip(
                            selected = recipientTab == "agencies",
                            onClick = { recipientTab = "agencies" },
                            label = { Text("Agencies (${filteredAgencies.size})") },
                            modifier = Modifier.testTag("coin_tab_agencies")
                        )
                        FilterChip(
                            selected = recipientTab == "sellers",
                            onClick = { recipientTab = "sellers" },
                            label = { Text("Coin Sellers (${filteredSellers.size})") },
                            modifier = Modifier.testTag("coin_tab_sellers")
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onOpenAssignItems,
                            border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                            modifier = Modifier.weight(1f).testTag("ceo_quick_assign_items_btn")
                        ) { Text("Assign Store Items", color = CeoLuxuryColors.LuxuryGold) }
                        OutlinedButton(
                            onClick = onOpenTransactionHistory,
                            border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                            modifier = Modifier.weight(1f).testTag("ceo_quick_tx_history_btn")
                        ) { Text("Coin Ledger", color = CeoLuxuryColors.LuxuryGold) }
                    }
                }
                if (recipientTab == "users") {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("all" to "All", "active" to "Active", "muted" to "Muted", "suspended" to "Suspended", "banned" to "Banned")
                                .forEach { (key, lbl) ->
                                    FilterChip(
                                        selected = statusFilter == key,
                                        onClick = { statusFilter = key },
                                        label = { Text(lbl) }
                                    )
                                }
                        }
                    }
                }
                if (recipientTab == "agencies") {
                    items(filteredAgencies, key = { it.id }) { agency ->
                        CeoGoldCard(highlightBorder = true, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(agency.agencyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("Owner: ${agency.ownerName ?: agency.agentUid} • Invite Code: ${agency.inviteCode}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                    Text("Status: ${agency.status.uppercase()} • Commission: ${agency.commissionRate}%", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.LuxuryGold)
                                }
                                if (canAdjustCoins || isCeo) {
                                    Button(
                                        onClick = { selectedAgencyForCoins = agency },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                        modifier = Modifier.testTag("agency_assign_coins_${agency.inviteCode}")
                                    ) { Text("Coins", fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }
                if (recipientTab == "sellers") {
                    items(filteredSellers, key = { it.sellerUid }) { seller ->
                        CeoGoldCard(highlightBorder = seller.active, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${seller.displayName} (${seller.sellerCode})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("ID: ${seller.lalaId} • Stock: ${seller.coinBalance} 🪙 • Sold: ${seller.totalCoinsSold} 🪙", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.LuxuryGold)
                                }
                                if (canAdjustCoins || isCeo) {
                                    Button(
                                        onClick = { selectedSellerForStock = seller },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                        modifier = Modifier.testTag("seller_assign_stock_${seller.lalaId}")
                                    ) { Text("Stock", fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }
                items(if (recipientTab == "users") filtered else emptyList(), key = { it.userId }) { user ->
                    CeoGoldCard(
                        highlightBorder = user.role == "ceo" || user.coinSellerActive,
                        modifier = Modifier.fillMaxWidth().testTag("user_row_${user.lalaId}"),
                        onClick = { selectedUser = user }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LalaAvatarBadge(
                                name = user.displayName,
                                avatarUri = user.avatarUri,
                                size = 48.dp,
                                highlightGold = user.vipTier > 0 || user.coinSellerBadge
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (user.coinSellerBadge) VerifiedOfficialTag("COIN SELLER")
                                    if (user.hostVerified) VerifiedOfficialTag("HOST")
                                }
                                Text(
                                    "ID: ${user.lalaId} • Role: ${user.role.uppercase()} • VIP ${user.vipTier}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CeoLuxuryColors.InkSecondary
                                )
                                val sellerRec = sellers.firstOrNull { it.sellerUid == user.userId }
                                Text(
                                    "Coin Wallet: ${user.coinsBalance} 🪙",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CeoLuxuryColors.LuxuryGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Host Diamonds: ${user.effectiveWithdrawalDiamonds()} 💎 • Pending: ${user.pendingWithdrawalDiamonds} • Earned: ${user.totalEarnedDiamonds}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CeoLuxuryColors.Emerald
                                )
                                if (sellerRec != null) {
                                    Text(
                                        "Coin Seller Stock (${sellerRec.sellerCode}): ${sellerRec.coinBalance} 🪙 • Sold: ${sellerRec.totalCoinsSold}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CeoLuxuryColors.Amber,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            CeoGoldPill(
                                text = user.accountStatus.uppercase(),
                                accent = when (user.accountStatus) {
                                    "active" -> CeoLuxuryColors.Emerald
                                    "muted" -> CeoLuxuryColors.Amber
                                    else -> CeoLuxuryColors.Crimson
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { selectedUser = user },
                                colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                modifier = Modifier.weight(1f)
                            ) { Text("Manage", fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = {
                                    onInspectWallet(user.userId)
                                    walletHistoryUser = user
                                },
                                border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                                modifier = Modifier.weight(1f)
                            ) { Text("Wallet Ledger", color = CeoLuxuryColors.LuxuryGold) }
                        }
                    }
                }
            }
        }

        selectedAgencyForCoins?.let { agency ->
            var amtText by remember(agency.id) { mutableStateOf("") }
            var noteText by remember(agency.id) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { selectedAgencyForCoins = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Agency Unlimited Coins — ${agency.agencyName}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Owner: ${agency.ownerName ?: agency.agentUid} • Code: ${agency.inviteCode}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                        OutlinedTextField(
                            value = amtText,
                            onValueChange = { amtText = it.filter(Char::isDigit) },
                            label = { Text("Coins Amount (Unlimited)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("Audit Note (optional)") },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                val amt = amtText.toLongOrNull() ?: 0L
                                if (amt > 0L) {
                                    onAdjustAgencyCoins(agency, amt, "add", "CEO Agency Unlimited Allocation", noteText)
                                    selectedAgencyForCoins = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                        ) { Text("+ Add") }
                        OutlinedButton(
                            onClick = {
                                val amt = amtText.toLongOrNull() ?: 0L
                                if (amt > 0L) {
                                    onAdjustAgencyCoins(agency, amt, "deduct", "CEO Agency Deduction", noteText)
                                    selectedAgencyForCoins = null
                                }
                            }
                        ) { Text("- Deduct", color = CeoLuxuryColors.Crimson) }
                    }
                },
                dismissButton = { TextButton(onClick = { selectedAgencyForCoins = null }) { Text("Cancel") } }
            )
        }

        selectedSellerForStock?.let { seller ->
            var amtText by remember(seller.sellerUid) { mutableStateOf("") }
            var noteText by remember(seller.sellerUid) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { selectedSellerForStock = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Coin Seller Stock — ${seller.displayName}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Current Stock: ${seller.coinBalance} 🪙 • Code: ${seller.sellerCode}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                        OutlinedTextField(
                            value = amtText,
                            onValueChange = { amtText = it.filter(Char::isDigit) },
                            label = { Text("Stock Coins Amount (Unlimited)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("Stock Audit Note") },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                val amt = amtText.toLongOrNull() ?: 0L
                                if (amt > 0L) {
                                    onAdjustSellerStock(seller, amt, "add", noteText.ifBlank { "CEO Unlimited Stock Supply" })
                                    selectedSellerForStock = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                        ) { Text("+ Add Stock") }
                        OutlinedButton(
                            onClick = {
                                val amt = amtText.toLongOrNull() ?: 0L
                                if (amt > 0L) {
                                    onAdjustSellerStock(seller, amt, "deduct", noteText.ifBlank { "CEO Stock Deduction" })
                                    selectedSellerForStock = null
                                }
                            }
                        ) { Text("- Deduct", color = CeoLuxuryColors.Crimson) }
                    }
                },
                dismissButton = { TextButton(onClick = { selectedSellerForStock = null }) { Text("Cancel") } }
            )
        }

        selectedUser?.let { target ->
            var editName by remember(target.userId) { mutableStateOf(target.displayName) }
            var editId by remember(target.userId) { mutableStateOf(target.lalaId) }
            var editVip by remember(target.userId) { mutableStateOf(target.vipTier.toString()) }
            var editBadge by remember(target.userId) { mutableStateOf(target.specialBadge ?: "") }
            var editStatus by remember(target.userId) { mutableStateOf(target.accountStatus) }
            var coinAmountText by remember(target.userId) { mutableStateOf("") }
            var coinNote by remember(target.userId) { mutableStateOf("") }
            var pendingConfirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

            AlertDialog(
                onDismissRequest = { selectedUser = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Manage ${target.displayName}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("UID: ${target.userId}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                        if (canEditUsers) {
                            OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Display Name") }, singleLine = true)
                            OutlinedTextField(value = editId, onValueChange = { editId = it }, label = { Text("Numeric User ID (Duplicate-Protected)") }, singleLine = true)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editVip,
                                    onValueChange = { editVip = it.filter(Char::isDigit) },
                                    label = { Text("VIP (0–10)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = editBadge,
                                    onValueChange = { editBadge = it },
                                    label = { Text("Special Badge") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text("Account Status", style = MaterialTheme.typography.labelMedium, color = CeoLuxuryColors.InkPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("active", "muted", "suspended", "banned").forEach { st ->
                                    FilterChip(selected = editStatus == st, onClick = { editStatus = st }, label = { Text(st.take(4).uppercase()) })
                                }
                            }
                            Button(
                                onClick = {
                                    pendingConfirmAction = "Save profile/ID/status changes for ${target.displayName}?" to {
                                        onUpdateUser(target, editName, editId, editVip.toIntOrNull() ?: 0, editBadge, editStatus)
                                        selectedUser = null
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                modifier = Modifier.fillMaxWidth().testTag("user_save_profile_btn")
                            ) { Text("Save Profile & Moderation", fontWeight = FontWeight.Bold) }
                        }

                        if (canAdjustCoins) {
                            val targetSeller = sellers.firstOrNull { it.sellerUid == target.userId }
                            HorizontalDivider(color = CeoLuxuryColors.GoldHairline)
                            Text(
                                "Coins Control (Unlimited)",
                                style = MaterialTheme.typography.labelLarge,
                                color = CeoLuxuryColors.LuxuryGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                buildString {
                                    append("Normal Coin Wallet: ${target.coinsBalance} 🪙\n")
                                    append("Host Diamond Wallet: ${target.effectiveWithdrawalDiamonds()} 💎 (Pending: ${target.pendingWithdrawalDiamonds}, Earned: ${target.totalEarnedDiamonds})")
                                    if (targetSeller != null) {
                                        append("\nCoin Seller Stock (${targetSeller.sellerCode}): ${targetSeller.coinBalance} 🪙")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = CeoLuxuryColors.Emerald,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = coinAmountText,
                                onValueChange = { coinAmountText = it.filter(Char::isDigit) },
                                label = { Text("Any Coin Amount (Unlimited)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            OutlinedTextField(value = coinNote, onValueChange = { coinNote = it }, label = { Text("Audit Reason / Note (Optional)") }, singleLine = true)
                            if (targetSeller != null) {
                                Button(
                                    onClick = {
                                        val amt = coinAmountText.toLongOrNull() ?: 0L
                                        if (amt > 0L) {
                                            pendingConfirmAction = "ADD +$amt Seller Stock Coins to ${targetSeller.displayName} (${targetSeller.sellerCode}) for onward selling?" to {
                                                onAdjustSellerStock(targetSeller, amt, "add", coinNote.trim().ifBlank { "CEO unlimited stock credit" })
                                                selectedUser = null
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.Emerald, contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth().testTag("user_add_seller_stock_btn")
                                ) { Text("+ Add Coin Seller Stock (Unlimited)", fontWeight = FontWeight.Bold) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val amt = coinAmountText.toLongOrNull() ?: 0L
                                        if (amt > 0L) {
                                            pendingConfirmAction = "ADD +$amt wallet coins to ${target.displayName} (ID ${target.lalaId})?" to {
                                                onAdjustCoins(target, amt, "add", if (isCeo) "CEO Unlimited Credit" else "Admin Credit", coinNote)
                                                selectedUser = null
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                    modifier = Modifier.weight(1f).testTag("user_add_coins_btn")
                                ) { Text("+ Add Wallet", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val amt = coinAmountText.toLongOrNull() ?: 0L
                                        if (amt > 0L) {
                                            pendingConfirmAction = "DEDUCT -$amt wallet coins from ${target.displayName}?" to {
                                                onAdjustCoins(target, amt, "deduct", "Admin Deduction", coinNote)
                                                selectedUser = null
                                            }
                                        }
                                    },
                                    border = BorderStroke(1.dp, CeoLuxuryColors.Crimson),
                                    modifier = Modifier.weight(1f).testTag("user_deduct_coins_btn")
                                ) { Text("- Deduct", color = CeoLuxuryColors.Crimson) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { selectedUser = null }) { Text("Close") } }
            )

            pendingConfirmAction?.let { (message, action) ->
                AlertDialog(
                    onDismissRequest = { pendingConfirmAction = null },
                    containerColor = CeoLuxuryColors.ObsidianCard,
                    icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold) },
                    title = { Text("Confirm Executive Action", color = CeoLuxuryColors.LuxuryGold) },
                    text = { Text("$message\n\nThis action will be permanently recorded in Security Audit Logs.", color = CeoLuxuryColors.InkPrimary) },
                    dismissButton = { TextButton(onClick = { pendingConfirmAction = null }) { Text("Cancel") } },
                    confirmButton = {
                        Button(
                            onClick = {
                                pendingConfirmAction = null
                                action()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                        ) { Text("Confirm", fontWeight = FontWeight.Bold) }
                    }
                )
            }
        }

        walletHistoryUser?.let { target ->
            AlertDialog(
                onDismissRequest = { walletHistoryUser = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("${target.displayName} • Wallet Ledger", color = CeoLuxuryColors.LuxuryGold) },
                text = {
                    if (inspectedWalletTx.isEmpty()) {
                        Text("No wallet transactions recorded yet.", color = CeoLuxuryColors.InkSecondary)
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(inspectedWalletTx) { tx ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = CeoLuxuryColors.InkPrimary)
                                        Text("${tx.type} • Bal: ${tx.balanceAfter}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                    }
                                    Text(
                                        "${if (tx.direction == "gain") "+" else "-"}${tx.amount}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (tx.direction == "gain") CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { walletHistoryUser = null },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                    ) { Text("Done", fontWeight = FontWeight.Bold) }
                }
            )
        }
    }
}

// --- 2. COIN SELLER MANAGEMENT (FIXED + UNLIMITED SELLERS + SEARCH + REMOVE + INVENTORY) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseCoinSellerManagementScreen(
    sellers: List<CoinSeller>,
    users: List<UserProfile>,
    onAppointOrUpdate: (UserProfile, Long, Long, Long, Int, Boolean) -> Unit,
    onAdjustSellerStock: (CoinSeller, Long, String, String) -> Unit = { _, _, _, _ -> },
    onRemoveSeller: (UserProfile, String) -> Unit = { _, _ -> },
    onOpenInventory: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var sellerSearch by remember { mutableStateOf("") }
    var showAppointDialog by remember { mutableStateOf(false) }
    var editingSeller by remember { mutableStateOf<Pair<CoinSeller, UserProfile>?>(null) }
    var removingSeller by remember { mutableStateOf<Pair<CoinSeller, UserProfile>?>(null) }
    var stockTopUpSeller by remember { mutableStateOf<CoinSeller?>(null) }

    val filteredSellers = remember(sellers, sellerSearch) {
        val q = sellerSearch.trim()
        if (q.isEmpty()) sellers
        else sellers.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.sellerCode.contains(q, ignoreCase = true) ||
                it.lalaId.contains(q, ignoreCase = true) ||
                it.sellerUid.contains(q, ignoreCase = true)
        }
    }

    val activeCount = sellers.count { it.active }
    val totalStock = sellers.sumOf { it.coinBalance }

    CeoLuxuryTheme {
        Scaffold(
            containerColor = CeoLuxuryColors.ObsidianBg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = CeoLuxuryColors.ObsidianSurface,
                        titleContentColor = CeoLuxuryColors.InkPrimary,
                        navigationIconContentColor = CeoLuxuryColors.LuxuryGold
                    ),
                    title = {
                        Column {
                            Text("Coin Seller Management", fontWeight = FontWeight.ExtraBold)
                            Text("$activeCount active • ${sellers.size} total (unlimited)", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.LuxuryGold)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("coin_seller_mgmt_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        Button(
                            onClick = { showAppointDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                            modifier = Modifier.padding(end = 8.dp).testTag("appoint_coin_seller_btn")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Assign", fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 820.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CeoMiniStatTile("Active Sellers", "$activeCount", CeoLuxuryColors.Emerald, Icons.Default.VerifiedUser, Modifier.weight(1f))
                        CeoMiniStatTile("Total Stock", formatCompact(totalStock), CeoLuxuryColors.LuxuryGold, Icons.Default.Inventory2, Modifier.weight(1f))
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onOpenInventory,
                        border = BorderStroke(1.dp, CeoLuxuryColors.LuxuryGold),
                        modifier = Modifier.fillMaxWidth().testTag("open_seller_inventory_from_mgmt")
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Open Coin Seller Inventory & Stock Ledger", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    CeoGoldSearchField(
                        value = sellerSearch,
                        onValueChange = { sellerSearch = it },
                        placeholder = "Search Coin Sellers by ID, Seller Code (CS-...), UID, or Name",
                        modifier = Modifier.testTag("coin_seller_list_search")
                    )
                }

                if (filteredSellers.isEmpty()) {
                    item {
                        CeoGoldCard {
                            Text(
                                "No Official Coin Sellers matched. Tap Assign to search any user by ID and activate their Coin Seller role, badge, stock balance, and selling portal.",
                                color = CeoLuxuryColors.InkSecondary
                            )
                        }
                    }
                }

                items(filteredSellers, key = { it.sellerUid }) { seller ->
                    val userObj = users.firstOrNull { it.userId == seller.sellerUid }
                        ?: UserProfile(userId = seller.sellerUid, lalaId = seller.lalaId, displayName = seller.displayName)
                    CeoGoldCard(highlightBorder = seller.active) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(seller.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    CeoGoldPill(seller.sellerCode, CeoLuxuryColors.LuxuryGold)
                                }
                                Text(
                                    "ID: ${seller.lalaId} • Comm: ${seller.commissionRate}% • Badge: ${if (seller.active) "SYNCED ✓" else "OFF"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CeoLuxuryColors.InkSecondary
                                )
                            }
                            Switch(
                                checked = seller.active,
                                onCheckedChange = { newActive ->
                                    onAppointOrUpdate(userObj, seller.coinBalance, seller.dailyLimit, seller.maxPerTx, seller.commissionRate, newActive)
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Stock: ${seller.coinBalance}", style = MaterialTheme.typography.bodySmall, color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.ExtraBold)
                            Text("Sold: ${seller.totalCoinsSold} (${seller.totalOrders})", style = MaterialTheme.typography.bodySmall, color = CeoLuxuryColors.InkPrimary)
                            Text("Limits: Unlimited", style = MaterialTheme.typography.bodySmall, color = CeoLuxuryColors.Emerald, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { stockTopUpSeller = seller },
                                colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                modifier = Modifier.weight(1.1f).testTag("seller_quick_add_coins_${seller.sellerCode}")
                            ) { Text("+ Add Coins", fontWeight = FontWeight.Bold, maxLines = 1) }
                            OutlinedButton(
                                onClick = { editingSeller = seller to userObj },
                                border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                                modifier = Modifier.weight(0.95f)
                            ) { Text("Config", color = CeoLuxuryColors.LuxuryGold, maxLines = 1) }
                            OutlinedButton(
                                onClick = { removingSeller = seller to userObj },
                                border = BorderStroke(1.dp, CeoLuxuryColors.Crimson.copy(alpha = 0.7f)),
                                modifier = Modifier.weight(0.95f)
                            ) { Text("Remove", color = CeoLuxuryColors.Crimson, maxLines = 1) }
                        }
                    }
                }
            }
        }

        // Fixed Appoint Coin Seller Dialog with real Global User ID Search (NOT capped at users.take(20)!)
        if (showAppointDialog) {
            var userQuery by remember { mutableStateOf("") }
            var selectedUser by remember { mutableStateOf<UserProfile?>(null) }
            var stockText by remember { mutableStateOf("1000000") }
            var dailyLimitText by remember { mutableStateOf("0") }
            var maxTxText by remember { mutableStateOf("0") }
            var commText by remember { mutableStateOf("5") }

            val matchingCandidates = remember(users, userQuery) {
                if (userQuery.isBlank()) users.take(15)
                else users.filter { CeoAdminEconomyEngine.matchUser(userQuery, it) != null }.take(15)
            }

            AlertDialog(
                onDismissRequest = { showAppointDialog = false },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Assign Official Coin Seller", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CeoGoldSearchField(
                            value = userQuery,
                            onValueChange = { userQuery = it },
                            placeholder = "Search User by UID, Lala ID, or Name",
                            modifier = Modifier.testTag("appoint_seller_user_search")
                        )
                        LazyColumn(modifier = Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(matchingCandidates, key = { it.userId }) { u ->
                                val isChosen = selectedUser?.userId == u.userId
                                Surface(
                                    onClick = { selectedUser = u },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChosen) CeoLuxuryColors.GoldContainer else CeoLuxuryColors.ObsidianSurface,
                                    border = BorderStroke(1.dp, if (isChosen) CeoLuxuryColors.LuxuryGold else CeoLuxuryColors.GoldHairline)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(u.displayName, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("ID: ${u.lalaId} • Role: ${u.role}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        if (isChosen) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold)
                                    }
                                }
                            }
                        }
                        selectedUser?.let { chosen ->
                            Text("Selected: ${chosen.displayName} (ID ${chosen.lalaId}) — Badge will auto-sync.", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.Emerald)
                        }
                        OutlinedTextField(value = stockText, onValueChange = { stockText = it.filter(Char::isDigit) }, label = { Text("Initial Coin Stock (Unlimited)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = dailyLimitText, onValueChange = { dailyLimitText = it.filter(Char::isDigit) }, label = { Text("Daily (0=Unlimited)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = maxTxText, onValueChange = { maxTxText = it.filter(Char::isDigit) }, label = { Text("Max/Tx (0=Unlimited)") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = commText, onValueChange = { commText = it.filter(Char::isDigit) }, label = { Text("Commission % (0–40)") }, singleLine = true)
                    }
                },
                dismissButton = { TextButton(onClick = { showAppointDialog = false }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        enabled = selectedUser != null,
                        onClick = {
                            val target = selectedUser ?: return@Button
                            onAppointOrUpdate(
                                target,
                                stockText.toLongOrNull() ?: 1_000_000L,
                                dailyLimitText.toLongOrNull() ?: 0L,
                                maxTxText.toLongOrNull() ?: 0L,
                                commText.toIntOrNull() ?: 5,
                                true
                            )
                            showAppointDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                        modifier = Modifier.testTag("confirm_appoint_seller_btn")
                    ) { Text("Activate Seller & Badge", fontWeight = FontWeight.Bold) }
                }
            )
        }

        // Direct Unlimited Coin Stock Top-Up Dialog on Seller Card
        stockTopUpSeller?.let { seller ->
            var amountText by remember(seller.sellerUid) { mutableStateOf("") }
            var reasonText by remember(seller.sellerUid) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { stockTopUpSeller = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Add Unlimited Coins • ${seller.sellerCode}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Seller: ${seller.displayName} (ID ${seller.lalaId})\nCurrent Stock: ${seller.coinBalance} Coins",
                            style = MaterialTheme.typography.bodySmall,
                            color = CeoLuxuryColors.InkPrimary
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter(Char::isDigit) },
                            label = { Text("Enter Any Coin Amount (Unlimited)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = reasonText,
                            onValueChange = { reasonText = it },
                            label = { Text("Note / Reason (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { stockTopUpSeller = null }) { Text("Cancel") } },
                confirmButton = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    Button(
                        enabled = amt > 0L,
                        onClick = {
                            onAdjustSellerStock(seller, amt, "add", reasonText.trim().ifBlank { "CEO unlimited stock credit" })
                            stockTopUpSeller = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                    ) { Text("+ Credit Stock", fontWeight = FontWeight.Bold) }
                }
            )
        }

        // Edit Seller Config Dialog
        editingSeller?.let { (seller, userObj) ->
            var dailyText by remember(seller.sellerUid) { mutableStateOf(seller.dailyLimit.toString()) }
            var maxTxText by remember(seller.sellerUid) { mutableStateOf(seller.maxPerTx.toString()) }
            var commText by remember(seller.sellerUid) { mutableStateOf(seller.commissionRate.toString()) }
            AlertDialog(
                onDismissRequest = { editingSeller = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Configure ${seller.displayName} (${seller.sellerCode})", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Transfer limits are disabled (Unlimited selling active).", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.Emerald)
                        OutlinedTextField(value = dailyText, onValueChange = { dailyText = it.filter(Char::isDigit) }, label = { Text("Daily Target (0 = Unlimited)") }, singleLine = true)
                        OutlinedTextField(value = maxTxText, onValueChange = { maxTxText = it.filter(Char::isDigit) }, label = { Text("Max/Tx (0 = Unlimited)") }, singleLine = true)
                        OutlinedTextField(value = commText, onValueChange = { commText = it.filter(Char::isDigit) }, label = { Text("Commission % (0–40)") }, singleLine = true)
                    }
                },
                dismissButton = { TextButton(onClick = { editingSeller = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            onAppointOrUpdate(
                                userObj,
                                seller.coinBalance,
                                dailyText.toLongOrNull() ?: 0L,
                                maxTxText.toLongOrNull() ?: 0L,
                                commText.toIntOrNull() ?: seller.commissionRate,
                                seller.active
                            )
                            editingSeller = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                    ) { Text("Save Config", fontWeight = FontWeight.Bold) }
                }
            )
        }

        // Remove Coin Seller Role Confirmation Dialog
        removingSeller?.let { (seller, userObj) ->
            var reason by remember(seller.sellerUid) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { removingSeller = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("Remove Coin Seller Role?", color = CeoLuxuryColors.Crimson, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "This will deactivate ${seller.displayName} (${seller.sellerCode}), revoke selling permissions, and automatically remove their Coin Seller badge (preserving any CEO/Agency/Host primary role).",
                            color = CeoLuxuryColors.InkPrimary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Removal Audit Reason") },
                            singleLine = true
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { removingSeller = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            onRemoveSeller(userObj, reason)
                            removingSeller = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.Crimson, contentColor = Color.White)
                    ) { Text("Confirm Remove", fontWeight = FontWeight.Bold) }
                }
            )
        }
    }
}

// --- 3. OFFICIAL COIN SELLER PORTAL (LUXURY INVENTORY, RECIPIENT PREVIEW & RECEIPT) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoinSellerPortalScreen(
    seller: CoinSeller?,
    officialSellers: List<CoinSeller>,
    lookupUser: UserProfile?,
    recharges: List<CoinRecharge>,
    lastTransferReceipt: String? = null,
    onDismissReceipt: () -> Unit = {},
    onLookupUser: (String) -> Unit,
    onRechargeUser: (UserProfile, Long, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var uidQuery by remember { mutableStateOf("") }
    var customAmount by remember { mutableStateOf("") }
    var selectedPkg by remember { mutableStateOf<OfficialCoinPackage?>(EnterpriseCatalogs.officialCoinPackages.first()) }
    var note by remember { mutableStateOf("") }
    var confirmRechargeAmount by remember { mutableStateOf<Pair<Long, String>?>(null) }

    CeoLuxuryTheme {
        Scaffold(
            containerColor = CeoLuxuryColors.ObsidianBg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = CeoLuxuryColors.ObsidianSurface,
                        titleContentColor = CeoLuxuryColors.InkPrimary,
                        navigationIconContentColor = CeoLuxuryColors.LuxuryGold
                    ),
                    title = { Text("Official Coin Seller Portal", fontWeight = FontWeight.ExtraBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("coin_seller_portal_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 820.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (seller != null) {
                    item {
                        CeoGoldCard(highlightBorder = true) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    Text("OFFICIAL COIN SELLER", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold)
                                    Text(seller.displayName, style = MaterialTheme.typography.titleLarge, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.ExtraBold)
                                }
                                CeoGoldPill(seller.sellerCode, CeoLuxuryColors.LuxuryGold)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Available Inventory: ${seller.coinBalance} Coins",
                                style = MaterialTheme.typography.headlineSmall,
                                color = CeoLuxuryColors.LuxuryGold,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CeoMiniStatTile("Total Sold", "${seller.totalCoinsSold}", CeoLuxuryColors.Emerald, modifier = Modifier.weight(1f))
                                CeoMiniStatTile("Orders", "${seller.totalOrders}", CeoLuxuryColors.ChampagneGold, modifier = Modifier.weight(0.8f))
                                CeoMiniStatTile("Comm (${seller.commissionRate}%)", "${seller.totalCommission}", CeoLuxuryColors.Cyan, modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Selling Limits: UNLIMITED • Status: ${if (seller.active) "ACTIVE" else "DISABLED"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CeoLuxuryColors.Emerald,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Step 1: Search Customer / Host by ID with Recipient Preview
                    item {
                        CeoGoldCard {
                            Text("1. Find Customer or Host by User ID", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                CeoGoldSearchField(
                                    value = uidQuery,
                                    onValueChange = { uidQuery = it },
                                    placeholder = "Enter Lala ID, UID, or Username",
                                    modifier = Modifier.weight(1f).testTag("seller_uid_search")
                                )
                                Button(
                                    onClick = { onLookupUser(uidQuery) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                    modifier = Modifier.height(54.dp).testTag("seller_find_user_btn")
                                ) { Text("Find", fontWeight = FontWeight.Bold) }
                            }
                            if (lookupUser != null) {
                                val isSelf = lookupUser.userId == seller.sellerUid
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelf) CeoLuxuryColors.Crimson.copy(alpha = 0.14f) else CeoLuxuryColors.Emerald.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, if (isSelf) CeoLuxuryColors.Crimson else CeoLuxuryColors.Emerald)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        LalaAvatarBadge(name = lookupUser.displayName, avatarUri = lookupUser.avatarUri, size = 44.dp, highlightGold = true)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(lookupUser.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = CeoLuxuryColors.InkPrimary)
                                            Text("ID: ${lookupUser.lalaId} • Role: ${lookupUser.role.uppercase()}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                            Text(
                                                if (isSelf) "Self-transfer is blocked by security policy."
                                                else "Current Balance: ${lookupUser.coinsBalance} Coins",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSelf) CeoLuxuryColors.Crimson else CeoLuxuryColors.LuxuryGold,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isSelf) Icons.Default.Block else Icons.Default.CheckCircle,
                                            contentDescription = "Recipient status",
                                            tint = if (isSelf) CeoLuxuryColors.Crimson else CeoLuxuryColors.Emerald
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Step 2: Select Approved Package or Custom Amount
                    item {
                        val isSelfTarget = lookupUser?.userId == seller.sellerUid
                        CeoGoldCard {
                            Text("2. Select Official Package or Custom Coins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold)
                            Spacer(Modifier.height(8.dp))
                            EnterpriseCatalogs.officialCoinPackages.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { pkg ->
                                        val chosen = selectedPkg?.id == pkg.id && customAmount.isBlank()
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 4.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    selectedPkg = pkg
                                                    customAmount = ""
                                                },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (chosen) CeoLuxuryColors.GoldContainer else CeoLuxuryColors.ObsidianSurface,
                                            border = BorderStroke(1.dp, if (chosen) CeoLuxuryColors.LuxuryGold else CeoLuxuryColors.GoldHairline)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("${pkg.coins} Coins", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold)
                                                Text(pkg.label, style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = customAmount,
                                onValueChange = { customAmount = it.filter(Char::isDigit) },
                                label = { Text("Enter Any Coin Amount (Unlimited)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("Receipt Reference / Customer Note (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val amt = customAmount.toLongOrNull() ?: selectedPkg?.coins?.toLong() ?: 0L
                                    val label = if (customAmount.isNotBlank()) "Custom Recharge" else (selectedPkg?.label ?: "Official Pack")
                                    if (lookupUser != null && amt > 0L && !isSelfTarget) {
                                        confirmRechargeAmount = amt to label
                                    }
                                },
                                enabled = lookupUser != null && seller.active && !isSelfTarget,
                                colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("seller_send_coins_btn")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Transfer Coins Now", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                } else {
                    item {
                        CeoGoldCard {
                            Text("Official Coin Seller Directory", style = MaterialTheme.typography.titleMedium, color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold)
                            Text(
                                "Below are verified Official Coin Sellers appointed by the Lala Live CEO. Contact an official seller to top up coins safely.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CeoLuxuryColors.InkSecondary
                            )
                        }
                    }
                    items(officialSellers, key = { it.sellerUid }) { s ->
                        CeoGoldCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    Text(s.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("ID: ${s.lalaId} • Code: ${s.sellerCode} • ${s.totalOrders} completed orders", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                CeoGoldPill("OFFICIAL", CeoLuxuryColors.LuxuryGold)
                            }
                        }
                    }
                }

                if (recharges.isNotEmpty()) {
                    item { Text("Recent Transfer Receipts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold) }
                    items(recharges.take(25), key = { it.id }) { rec ->
                        CeoGoldCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rec.targetName} (ID ${rec.targetLalaId})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("${rec.receiptNumber} • ${rec.packageLabel}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "${if (rec.direction == "add") "+" else "-"}${rec.amountCoins} Coins",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (rec.direction == "add") CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (rec.commissionCoins > 0) {
                                        Text("Comm: +${rec.commissionCoins}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.LuxuryGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        confirmRechargeAmount?.let { (amt, label) ->
            val target = lookupUser
            if (target != null) {
                AlertDialog(
                    onDismissRequest = { confirmRechargeAmount = null },
                    containerColor = CeoLuxuryColors.ObsidianCard,
                    title = { Text("Confirm Coin Transfer", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                    text = {
                        Text(
                            "Transfer $amt Coins ($label) to ${target.displayName} (ID ${target.lalaId})?\n\nYour Coin Seller inventory will be deducted atomically and an official receipt will be issued immediately.",
                            color = CeoLuxuryColors.InkPrimary
                        )
                    },
                    dismissButton = { TextButton(onClick = { confirmRechargeAmount = null }) { Text("Cancel") } },
                    confirmButton = {
                        Button(
                            onClick = {
                                confirmRechargeAmount = null
                                onRechargeUser(target, amt, label, note)
                                customAmount = ""
                                note = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                        ) { Text("Confirm Transfer", fontWeight = FontWeight.Bold) }
                    }
                )
            }
        }

        lastTransferReceipt?.let { receiptSummary ->
            AlertDialog(
                onDismissRequest = onDismissReceipt,
                containerColor = CeoLuxuryColors.ObsidianCard,
                icon = { Icon(Icons.Default.Verified, contentDescription = null, tint = CeoLuxuryColors.Emerald) },
                title = { Text("Official Transfer Receipt", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = { Text(receiptSummary, color = CeoLuxuryColors.InkPrimary) },
                confirmButton = {
                    Button(
                        onClick = onDismissReceipt,
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                    ) { Text("Done", fontWeight = FontWeight.Bold) }
                }
            )
        }
    }
}

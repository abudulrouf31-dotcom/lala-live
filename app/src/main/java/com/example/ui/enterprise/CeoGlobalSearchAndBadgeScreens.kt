package com.example.ui.enterprise

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import coil.compose.AsyncImage
import com.example.data.*
import com.example.data.media.MediaUploadState
import com.example.ui.components.LalaAvatarBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatEpoch(millis: Long): String {
    if (millis <= 0L) return "Just now"
    return SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(millis))
}

// =========================================================================
// 1. GLOBAL USER ID SEARCH & 360° PROFILE INSPECTION (BLACK + GOLD LUXURY)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoGlobalUserSearchScreen(
    query: String,
    results: List<GlobalUserSearchHit>,
    selected360: User360Summary?,
    isLoading360: Boolean,
    onQueryChange: (String) -> Unit,
    onDirectLookup: (String) -> Unit,
    onInspectUser: (UserProfile) -> Unit,
    onClear360: () -> Unit,
    onQuickAddUserCoins: (UserProfile, Long, String) -> Unit = { _, _, _ -> },
    onQuickAddSellerStock: (CoinSeller, Long, String) -> Unit = { _, _, _ -> },
    onJumpManageCoins: () -> Unit,
    onJumpCoinSeller: () -> Unit,
    onJumpBadges: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler {
        if (selected360 != null) onClear360() else onBack()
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
                    title = {
                        Column {
                            Text(
                                text = if (selected360 != null) "User 360° Profile" else "Global User ID Search",
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "UID • Lala ID • Username • Agency ID • Seller Code • Phone",
                                style = MaterialTheme.typography.labelSmall,
                                color = CeoLuxuryColors.LuxuryGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { if (selected360 != null) onClear360() else onBack() },
                            modifier = Modifier.testTag("ceo_global_search_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            if (selected360 != null) {
                User360InspectionView(
                    summary = selected360,
                    onQuickAddUserCoins = onQuickAddUserCoins,
                    onQuickAddSellerStock = onQuickAddSellerStock,
                    onJumpManageCoins = onJumpManageCoins,
                    onJumpCoinSeller = onJumpCoinSeller,
                    onJumpBadges = onJumpBadges,
                    modifier = Modifier.fillMaxSize().padding(padding)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .widthIn(max = 820.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        CeoGoldBannerHeader(
                            eyebrow = "EXECUTIVE INTELLIGENCE",
                            title = "Instant Global ID Lookup",
                            subtitle = "Search any account by UID, Lala ID (with or without ID:), username, Agency ID, Coin Seller ID (e.g. CS-2488), or phone."
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CeoGoldSearchField(
                                value = query,
                                onValueChange = onQueryChange,
                                placeholder = "Enter UID, Lala ID, CS-2488, AG-10001, @user...",
                                modifier = Modifier.weight(1f).testTag("ceo_global_search_input")
                            )
                            Button(
                                onClick = { onDirectLookup(query) },
                                enabled = query.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CeoLuxuryColors.LuxuryGold,
                                    contentColor = CeoLuxuryColors.InkOnGold
                                ),
                                modifier = Modifier.height(54.dp).testTag("ceo_global_search_lookup_btn")
                            ) {
                                Text("Lookup", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (isLoading360) {
                        item {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = CeoLuxuryColors.LuxuryGold,
                                trackColor = CeoLuxuryColors.ObsidianCard
                            )
                        }
                    }

                    item {
                        Text(
                            text = if (query.isBlank()) "Recent Registered Accounts (${results.size})" else "Matches Found (${results.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = CeoLuxuryColors.LuxuryGold,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (results.isEmpty()) {
                        item {
                            CeoGoldCard {
                                Text(
                                    text = "No matching user found in loaded records. Tap Lookup to query Firestore directly by exact UID, Lala ID, Seller Code, or Agency ID.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CeoLuxuryColors.InkSecondary
                                )
                            }
                        }
                    } else {
                        items(results, key = { it.user.userId }) { hit ->
                            val u = hit.user
                            val badges = CeoAdminEconomyEngine.resolveDisplayBadges(u)
                            CeoGoldCard(
                                highlightBorder = u.coinSellerActive || u.role == "ceo",
                                onClick = { onInspectUser(u) },
                                modifier = Modifier.fillMaxWidth().testTag("global_hit_${u.lalaId}")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LalaAvatarBadge(
                                        name = u.displayName,
                                        avatarUri = u.avatarUri,
                                        size = 48.dp,
                                        highlightGold = u.vipTier > 0 || u.coinSellerBadge || u.role == "ceo"
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = u.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = CeoLuxuryColors.InkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            CeoGoldPill(hit.matchReason, CeoLuxuryColors.ChampagneGold)
                                        }
                                        Text(
                                            text = "ID: ${u.lalaId} • Role: ${u.role.uppercase()} • Status: ${u.accountStatus.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CeoLuxuryColors.InkSecondary
                                        )
                                        Text(
                                            text = "Coins: ${u.coinsBalance} • Diamonds: ${u.effectiveWithdrawalDiamonds()} • Lv.${u.userLevel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CeoLuxuryColors.LuxuryGold,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (badges.isNotEmpty()) {
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                items(badges) { b ->
                                                    CeoGoldPill("${b.emoji} ${b.name}", CeoLuxuryColors.LuxuryGold)
                                                }
                                            }
                                        }
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun User360InspectionView(
    summary: User360Summary,
    onQuickAddUserCoins: (UserProfile, Long, String) -> Unit,
    onQuickAddSellerStock: (CoinSeller, Long, String) -> Unit,
    onJumpManageCoins: () -> Unit,
    onJumpCoinSeller: () -> Unit,
    onJumpBadges: () -> Unit,
    modifier: Modifier = Modifier
) {
    val u = summary.user
    var selectedTab by remember { mutableIntStateOf(0) }
    var showQuickCoinDialog by remember { mutableStateOf(false) }
    val tabs = listOf("Overview", "Diamonds (${summary.diamondLedger.size})", "Gifts (${summary.sentGifts.size + summary.receivedGifts.size})", "Finance (${summary.recharges.size + summary.withdrawals.size})")
    val displayBadges = remember(u) { CeoAdminEconomyEngine.resolveDisplayBadges(u) }

    LazyColumn(
        modifier = modifier.widthIn(max = 820.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CeoGoldCard(highlightBorder = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LalaAvatarBadge(
                        name = u.displayName,
                        avatarUri = u.avatarUri,
                        size = 64.dp,
                        highlightGold = true
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(u.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = CeoLuxuryColors.InkPrimary)
                        Text("UID: ${u.userId}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Lala ID: ${u.lalaId} • Role: ${u.role.uppercase()} • VIP ${u.vipTier}", style = MaterialTheme.typography.labelMedium, color = CeoLuxuryColors.LuxuryGold)
                        if (!u.username.isNullOrBlank() || !u.phoneNumber.isNullOrBlank()) {
                            Text(
                                listOfNotNull(
                                    u.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                                    u.phoneNumber?.takeIf { it.isNotBlank() }?.let { "📞 $it" }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = CeoLuxuryColors.InkSecondary
                            )
                        }
                    }
                    CeoGoldPill(
                        text = u.accountStatus.uppercase(),
                        accent = if (u.accountStatus == "active") CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson
                    )
                }

                if (displayBadges.isNotEmpty() || u.assignedFrames.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(displayBadges) { b ->
                            CeoGoldPill("${b.emoji} ${b.name}", CeoLuxuryColors.LuxuryGold)
                        }
                        items(u.assignedFrames) { fid ->
                            CeoGoldPill("🖼️ $fid", CeoLuxuryColors.ChampagneGold)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CeoMiniStatTile("Coins Balance", "${u.coinsBalance}", CeoLuxuryColors.LuxuryGold, Icons.Default.MonetizationOn, Modifier.weight(1f))
                    CeoMiniStatTile("Withdrawal 💎", "${u.effectiveWithdrawalDiamonds()}", CeoLuxuryColors.Emerald, Icons.Default.Diamond, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CeoMiniStatTile("Pending 💎", "${u.pendingWithdrawalDiamonds}", CeoLuxuryColors.Amber, Icons.Default.HourglassTop, Modifier.weight(1f))
                    CeoMiniStatTile("Lifetime 💎", "${maxOf(u.totalEarnedDiamonds, u.effectiveWithdrawalDiamonds())}", CeoLuxuryColors.Cyan, Icons.Default.AutoAwesome, Modifier.weight(1f))
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { showQuickCoinDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                    modifier = Modifier.fillMaxWidth().testTag("user360_quick_give_coins_btn")
                ) {
                    Icon(Icons.Default.MonetizationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (summary.coinSeller != null) "+ Give Unlimited Coins (Seller Stock / Wallet)" else "+ Give Unlimited Coins",
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onJumpManageCoins,
                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("Users", color = CeoLuxuryColors.LuxuryGold) }
                    OutlinedButton(
                        onClick = onJumpCoinSeller,
                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("Seller", color = CeoLuxuryColors.LuxuryGold) }
                    OutlinedButton(
                        onClick = onJumpBadges,
                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("Badges", color = CeoLuxuryColors.LuxuryGold) }
                }
            }
        }

        item {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = CeoLuxuryColors.ObsidianSurface,
                contentColor = CeoLuxuryColors.LuxuryGold,
                edgePadding = 0.dp
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) }
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    CeoGoldCard {
                        Text("Agency, Coin Seller & Host Bindings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold)
                        Spacer(Modifier.height(6.dp))
                        val ag = summary.agency
                        val parent = summary.parentAgency
                        val cs = summary.coinSeller
                        val host = summary.hostRecord
                        Text("Agency: ${ag?.agencyName ?: u.agencyName ?: "None"} (${ag?.agencyIdCode ?: u.agencyIdCode ?: "—"})", style = MaterialTheme.typography.bodySmall, color = CeoLuxuryColors.InkPrimary)
                        if (parent != null) {
                            Text("Parent Agency: ${parent.agencyName} (${parent.agencyIdCode ?: parent.inviteCode})", style = MaterialTheme.typography.bodySmall, color = CeoLuxuryColors.InkSecondary)
                        }
                        Text(
                            "Coin Seller: ${if (cs != null) "${cs.sellerCode} • ${if (cs.active) "ACTIVE" else "INACTIVE"} • Stock: ${cs.coinBalance} • Sold: ${cs.totalCoinsSold}" else "Not a Coin Seller"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cs?.active == true) CeoLuxuryColors.Emerald else CeoLuxuryColors.InkSecondary
                        )
                        Text(
                            "Host Record: ${if (host != null) "${host.status.uppercase()} • Verified=${host.verified} • Sessions=${host.liveSessions}" else "Not a registered Host"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CeoLuxuryColors.InkSecondary
                        )
                        Text(
                            "Levels: User Lv.${u.userLevel} • Streaming Lv.${u.streamingLevel} • Received Gifts: ${u.receivedGiftsCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CeoLuxuryColors.InkSecondary
                        )
                        val cosmeticsSummary = listOfNotNull(
                            u.equippedFrameId?.takeIf { it.isNotBlank() }?.let { "Profile: $it" },
                            u.equippedIdFrameId?.takeIf { it.isNotBlank() }?.let { "ID: $it" },
                            u.equippedLiveFrameId?.takeIf { it.isNotBlank() }?.let { "Live: $it" },
                            u.equippedEntryEffectId?.takeIf { it.isNotBlank() }?.let { "Entry: $it" }
                        ).joinToString(" • ")
                        Text(
                            "Active Frames & Entry: ${cosmeticsSummary.ifBlank { "None equipped" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cosmeticsSummary.isNotBlank()) CeoLuxuryColors.LuxuryGold else CeoLuxuryColors.InkSecondary
                        )
                    }
                }
            }
            1 -> {
                if (summary.diamondLedger.isEmpty()) {
                    item {
                        CeoGoldCard { Text("No gift-to-diamond credits recorded yet.", color = CeoLuxuryColors.InkSecondary) }
                    }
                } else {
                    items(summary.diamondLedger, key = { it.id }) { entry ->
                        CeoGoldCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${entry.giftEmoji} ${entry.giftName} x${entry.quantity}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("From ${entry.senderName} • Spent ${entry.coinsSpent} coins (${entry.conversionPercent}%)", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                    Text("Bal: ${entry.previousDiamonds} → ${entry.newDiamonds} • ${formatEpoch(entry.createdAtMillis)}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                Text("+${entry.diamondsAwarded} 💎", fontWeight = FontWeight.ExtraBold, color = CeoLuxuryColors.Emerald)
                            }
                        }
                    }
                }
            }
            2 -> {
                val combined = (summary.sentGifts.map { "SENT" to it } + summary.receivedGifts.map { "RECEIVED" to it })
                    .sortedByDescending { it.second.createdAt?.seconds ?: 0L }
                if (combined.isEmpty()) {
                    item { CeoGoldCard { Text("No gift transactions recorded for this user.", color = CeoLuxuryColors.InkSecondary) } }
                } else {
                    items(combined) { (dir, g) ->
                        CeoGoldCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$dir: ${g.giftEmoji} ${g.giftName} x${g.quantity}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("${g.senderName} → ${g.receiverName}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${g.coinsSpent} coins", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold)
                                    Text("+${g.receiverRewardPoints} 💎", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.Emerald)
                                }
                            }
                        }
                    }
                }
            }
            3 -> {
                if (summary.recharges.isEmpty() && summary.withdrawals.isEmpty()) {
                    item { CeoGoldCard { Text("No coin recharges or withdrawals found.", color = CeoLuxuryColors.InkSecondary) } }
                } else {
                    items(summary.recharges, key = { "rch_${it.id}" }) { r ->
                        CeoGoldCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Recharge • ${r.receiptNumber}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("By ${r.actorName} (${r.actorRole}) • ${r.packageLabel}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                Text(
                                    "${if (r.direction == "add") "+" else "-"}${r.amountCoins} coins",
                                    color = if (r.direction == "add") CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    items(summary.withdrawals, key = { "wd_${it.id}" }) { w ->
                        CeoGoldCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Withdrawal • ${w.payoutMethod}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text("${w.accountHint} • Status: ${w.status.uppercase()}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                Text("${w.amountPoints} 💎", color = CeoLuxuryColors.Amber, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
    if (showQuickCoinDialog) {
        val sellerObj = summary.coinSeller
        var amountText by remember { mutableStateOf("") }
        var noteText by remember { mutableStateOf("") }
        var creditToSellerStock by remember(sellerObj) { mutableStateOf(sellerObj != null) }
        AlertDialog(
            onDismissRequest = { showQuickCoinDialog = false },
            containerColor = CeoLuxuryColors.ObsidianCard,
            title = { Text("Give Unlimited Coins • ${u.displayName}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        buildString {
                            append("User ID: ${u.lalaId} • Wallet: ${u.coinsBalance} Coins")
                            if (sellerObj != null) append("\nCoin Seller (${sellerObj.sellerCode}) Stock: ${sellerObj.coinBalance} Coins")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = CeoLuxuryColors.InkPrimary
                    )
                    if (sellerObj != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = creditToSellerStock,
                                onClick = { creditToSellerStock = true },
                                label = { Text("Coin Seller Stock") }
                            )
                            FilterChip(
                                selected = !creditToSellerStock,
                                onClick = { creditToSellerStock = false },
                                label = { Text("User Wallet") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter(Char::isDigit) },
                        label = { Text("Enter Any Coin Amount (Unlimited)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Reason / Note (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showQuickCoinDialog = false }) { Text("Cancel") } },
            confirmButton = {
                val amt = amountText.toLongOrNull() ?: 0L
                Button(
                    enabled = amt > 0L,
                    onClick = {
                        if (creditToSellerStock && sellerObj != null) {
                            onQuickAddSellerStock(sellerObj, amt, noteText.trim().ifBlank { "CEO unlimited stock credit" })
                        } else {
                            onQuickAddUserCoins(u, amt, noteText.trim())
                        }
                        showQuickCoinDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                ) { Text("Credit Now", fontWeight = FontWeight.Bold) }
            }
        )
    }
}

// =========================================================================
// 2. COIN SELLER INVENTORY MANAGEMENT & LEDGER (BLACK + GOLD LUXURY)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoCoinSellerInventoryScreen(
    sellers: List<CoinSeller>,
    ledger: List<CoinSellerInventoryTx>,
    onAdjustInventory: (CoinSeller, Long, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var search by remember { mutableStateOf("") }
    var activeSellerForAdjust by remember { mutableStateOf<CoinSeller?>(null) }
    var adjustDirection by remember { mutableStateOf("add") }

    val filteredSellers = remember(sellers, search) {
        val q = search.trim()
        if (q.isEmpty()) sellers
        else sellers.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.sellerCode.contains(q, ignoreCase = true) ||
                it.lalaId.contains(q, ignoreCase = true) ||
                it.sellerUid.contains(q, ignoreCase = true)
        }
    }

    val totalStock = sellers.sumOf { it.coinBalance }
    val totalSold = sellers.sumOf { it.totalCoinsSold }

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
                    title = { Text("Coin Seller Inventory", fontWeight = FontWeight.ExtraBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("seller_inventory_back")) {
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
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CeoMiniStatTile("Active Stock Pool", formatCompact(totalStock), CeoLuxuryColors.LuxuryGold, Icons.Default.AccountBalanceWallet, Modifier.weight(1f))
                        CeoMiniStatTile("Total Distributed", formatCompact(totalSold), CeoLuxuryColors.Emerald, Icons.Default.TrendingUp, Modifier.weight(1f))
                        CeoMiniStatTile("Sellers", "${sellers.size}", CeoLuxuryColors.ChampagneGold, Icons.Default.Store, Modifier.weight(0.8f))
                    }
                }
                item {
                    CeoGoldSearchField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "Search Coin Seller by Code (CS-...), ID, UID, or Name",
                        modifier = Modifier.testTag("seller_inventory_search")
                    )
                }

                items(filteredSellers, key = { it.sellerUid }) { seller ->
                    CeoGoldCard(highlightBorder = seller.active) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(seller.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    CeoGoldPill(seller.sellerCode, CeoLuxuryColors.LuxuryGold)
                                }
                                Text("ID: ${seller.lalaId} • Sold: ${seller.totalCoinsSold} (${seller.totalOrders} orders)", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                            }
                            CeoGoldPill(
                                text = if (seller.active) "ACTIVE" else "PAUSED",
                                accent = if (seller.active) CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Remaining Stock: ${seller.coinBalance} Coins", style = MaterialTheme.typography.titleSmall, color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.ExtraBold)
                            Text("Limits: Unlimited", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.Emerald, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    adjustDirection = "add"
                                    activeSellerForAdjust = seller
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                modifier = Modifier.weight(1f).testTag("inv_add_${seller.sellerCode}")
                            ) { Text("+ Add Stock", fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = {
                                    adjustDirection = "deduct"
                                    activeSellerForAdjust = seller
                                },
                                border = BorderStroke(1.dp, CeoLuxuryColors.Crimson.copy(alpha = 0.7f)),
                                modifier = Modifier.weight(1f).testTag("inv_deduct_${seller.sellerCode}")
                            ) { Text("- Deduct Stock", color = CeoLuxuryColors.Crimson, fontWeight = FontWeight.Bold) }
                        }
                    }
                }

                item {
                    Text(
                        text = "Immutable Inventory Movement Ledger (${ledger.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CeoLuxuryColors.LuxuryGold
                    )
                }

                if (ledger.isEmpty()) {
                    item {
                        CeoGoldCard { Text("No inventory stock adjustments recorded yet.", color = CeoLuxuryColors.InkSecondary) }
                    }
                } else {
                    items(ledger.take(60), key = { it.id }) { tx ->
                        val isAdd = tx.direction == "add" || tx.direction == "ceo_add"
                        CeoGoldCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${tx.sellerName} (${tx.sellerCode}) • ${tx.direction.uppercase()}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                    Text(tx.reason.ifBlank { tx.receiptRef }, style = MaterialTheme.typography.bodySmall, color = CeoLuxuryColors.InkSecondary)
                                    Text("Stock: ${tx.previousStock} → ${tx.newStock} • By ${tx.actorName} • ${formatEpoch(tx.createdAtMillis)}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                }
                                Text(
                                    text = "${if (isAdd) "+" else "-"}${tx.effectiveAmount()}",
                                    color = if (isAdd) CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }

        activeSellerForAdjust?.let { seller ->
            var amountText by remember(seller.sellerUid, adjustDirection) { mutableStateOf("") }
            var reasonText by remember(seller.sellerUid, adjustDirection) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { activeSellerForAdjust = null },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = {
                    Text(
                        text = if (adjustDirection == "add") "Add Unlimited Stock • ${seller.sellerCode}" else "Deduct Coin Stock • ${seller.sellerCode}",
                        color = CeoLuxuryColors.LuxuryGold,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Seller: ${seller.displayName}\nCurrent Stock: ${seller.coinBalance} Coins",
                            style = MaterialTheme.typography.bodySmall,
                            color = CeoLuxuryColors.InkPrimary
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter(Char::isDigit) },
                            label = { Text("Coin Amount (Unlimited)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("inv_dialog_amount")
                        )
                        OutlinedTextField(
                            value = reasonText,
                            onValueChange = { reasonText = it },
                            label = { Text("Audit Reason (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("inv_dialog_reason")
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { activeSellerForAdjust = null }) { Text("Cancel") }
                },
                confirmButton = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    Button(
                        enabled = amt > 0L,
                        onClick = {
                            onAdjustInventory(seller, amt, adjustDirection, reasonText.trim())
                            activeSellerForAdjust = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (adjustDirection == "add") CeoLuxuryColors.LuxuryGold else CeoLuxuryColors.Crimson,
                            contentColor = if (adjustDirection == "add") CeoLuxuryColors.InkOnGold else Color.White
                        ),
                        modifier = Modifier.testTag("inv_dialog_confirm")
                    ) {
                        Text(if (adjustDirection == "add") "Confirm Add" else "Confirm Deduct", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

// =========================================================================
// 3. BADGE, FRAME & OFFICIAL IDENTITY ASSIGNMENT (BLACK + GOLD LUXURY)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoBadgeAndFrameManagementScreen(
    isCeo: Boolean,
    users: List<UserProfile>,
    badgeCatalog: List<BadgeCatalogItem>,
    frameCatalog: List<FrameCatalogItem>,
    uploadState: MediaUploadState,
    onMutateBadgeOrFrame: (UserProfile, Boolean, String, String, String?, String) -> Unit,
    onSetCoinSellerBadgeOverride: (UserProfile, Boolean, Boolean) -> Unit,
    onCreateCustomBadge: (String, String, String, String, Uri?) -> Unit,
    onCreateCustomFrame: (String, String, String, String, Uri?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUserUid by remember { mutableStateOf<String?>(null) }

    val matchedUsers = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users.take(25)
        else users.filter { CeoAdminEconomyEngine.matchUser(searchQuery, it) != null }.take(25)
    }
    val targetUser = users.firstOrNull { it.userId == selectedUserUid }

    var showCreateBadgeDialog by remember { mutableStateOf(false) }
    var showCreateFrameDialog by remember { mutableStateOf(false) }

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
                    title = { Text("Badges, Frames & Identity", fontWeight = FontWeight.ExtraBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("badge_mgmt_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = CeoLuxuryColors.ObsidianSurface,
                    contentColor = CeoLuxuryColors.LuxuryGold
                ) {
                    listOf("Assign to User", "Badge Catalog (${badgeCatalog.size})", "Frame Catalog (${frameCatalog.size})").forEachIndexed { i, t ->
                        Tab(selected = activeTab == i, onClick = { activeTab = i }, text = { Text(t, maxLines = 1) })
                    }
                }

                when (activeTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                CeoGoldSearchField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = "Search User by UID, Lala ID, Username, or Name",
                                    modifier = Modifier.testTag("badge_user_search")
                                )
                            }
                            if (targetUser == null) {
                                items(matchedUsers, key = { it.userId }) { u ->
                                    CeoGoldCard(onClick = { selectedUserUid = u.userId }) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            LalaAvatarBadge(name = u.displayName, avatarUri = u.avatarUri, size = 44.dp, highlightGold = u.assignedBadges.isNotEmpty())
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(u.displayName, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                                Text("ID: ${u.lalaId} • Badges: ${u.assignedBadges.size} • Frames: ${u.assignedFrames.size}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                            }
                                            CeoGoldPill("Select", CeoLuxuryColors.LuxuryGold)
                                        }
                                    }
                                }
                            } else {
                                item {
                                    CeoGoldCard(highlightBorder = true) {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                LalaAvatarBadge(name = targetUser.displayName, avatarUri = targetUser.avatarUri, size = 50.dp, highlightGold = true)
                                                Spacer(Modifier.width(10.dp))
                                                Column {
                                                    Text(targetUser.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = CeoLuxuryColors.InkPrimary)
                                                    Text("ID: ${targetUser.lalaId} • Role: ${targetUser.role.uppercase()}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.LuxuryGold)
                                                }
                                            }
                                            TextButton(onClick = { selectedUserUid = null }) { Text("Change User") }
                                        }

                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Coin Seller Badge Manual Override", style = MaterialTheme.typography.labelLarge, color = CeoLuxuryColors.InkPrimary)
                                                Text(
                                                    if (targetUser.coinSellerBadgeOverride) "Override active (independent of role)" else "Auto-synced with Coin Seller role",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CeoLuxuryColors.InkSecondary
                                                )
                                            }
                                            Switch(
                                                checked = targetUser.coinSellerBadgeOverride,
                                                onCheckedChange = { override ->
                                                    onSetCoinSellerBadgeOverride(targetUser, override, targetUser.coinSellerBadge)
                                                }
                                            )
                                        }
                                    }
                                }

                                item {
                                    Text("Official Badges (Tap to Assign / Remove)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold)
                                }
                                items(badgeCatalog, key = { it.id }) { badge ->
                                    val assigned = targetUser.assignedBadges.contains(badge.id) ||
                                        (badge.id == "coin_seller" && targetUser.coinSellerBadge) ||
                                        (badge.id == "bd" && targetUser.bdBadge) ||
                                        (badge.id == "agency" && targetUser.agencyBadge)
                                    CeoGoldCard(highlightBorder = assigned) {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                                if (badge.iconUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = badge.iconUrl,
                                                        contentDescription = badge.name,
                                                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                                                    )
                                                } else {
                                                    Text(badge.emoji, style = MaterialTheme.typography.headlineSmall)
                                                }
                                                Column {
                                                    Text(badge.name, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                                    Text("Type: ${badge.category.uppercase()} • ID: ${badge.id}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                                }
                                            }
                                            if (assigned) {
                                                OutlinedButton(
                                                    onClick = { onMutateBadgeOrFrame(targetUser, true, "remove", badge.id, null, "Removed by CEO") },
                                                    border = BorderStroke(1.dp, CeoLuxuryColors.Crimson),
                                                    modifier = Modifier.testTag("badge_remove_${badge.id}")
                                                ) { Text("Remove", color = CeoLuxuryColors.Crimson) }
                                            } else {
                                                Button(
                                                    onClick = { onMutateBadgeOrFrame(targetUser, true, "assign", badge.id, null, "Assigned by CEO") },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                                    modifier = Modifier.testTag("badge_assign_${badge.id}")
                                                ) { Text("Assign", fontWeight = FontWeight.Bold) }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Text("Official Profile Frames (Tap to Assign / Equip / Remove)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.LuxuryGold)
                                }
                                items(frameCatalog, key = { it.id }) { frame ->
                                    val assigned = targetUser.assignedFrames.contains(frame.id) || targetUser.equippedFrameId == frame.id
                                    CeoGoldCard(highlightBorder = assigned) {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                                if (frame.previewUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = frame.previewUrl,
                                                        contentDescription = frame.name,
                                                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                                                    )
                                                } else {
                                                    Text(frame.emoji, style = MaterialTheme.typography.headlineSmall)
                                                }
                                                Column {
                                                    Text(frame.name, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                                    Text("${frame.rarity} • ${if (targetUser.equippedFrameId == frame.id) "EQUIPPED" else frame.id}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                                }
                                            }
                                            if (assigned) {
                                                OutlinedButton(
                                                    onClick = { onMutateBadgeOrFrame(targetUser, false, "remove", frame.id, null, "Removed by CEO") },
                                                    border = BorderStroke(1.dp, CeoLuxuryColors.Crimson)
                                                ) { Text("Remove", color = CeoLuxuryColors.Crimson) }
                                            } else {
                                                Button(
                                                    onClick = { onMutateBadgeOrFrame(targetUser, false, "assign", frame.id, null, "Assigned by CEO") },
                                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                                                ) { Text("Assign", fontWeight = FontWeight.Bold) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isCeo) {
                                item {
                                    Button(
                                        onClick = { showCreateBadgeDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_custom_badge_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Create / Upload Custom Official Badge", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (uploadState is MediaUploadState.Uploading) {
                                item {
                                    LinearProgressIndicator(progress = { uploadState.progress }, modifier = Modifier.fillMaxWidth(), color = CeoLuxuryColors.LuxuryGold)
                                }
                            }
                            items(badgeCatalog, key = { it.id }) { badge ->
                                CeoGoldCard {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (badge.iconUrl.isNotBlank()) {
                                            AsyncImage(model = badge.iconUrl, contentDescription = badge.name, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                                        } else {
                                            Text(badge.emoji, style = MaterialTheme.typography.headlineSmall)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(badge.name, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                            Text("ID: ${badge.id} • Category: ${badge.category}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        CeoGoldPill(if (badge.active) "ACTIVE" else "HIDDEN", CeoLuxuryColors.Emerald)
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isCeo) {
                                item {
                                    Button(
                                        onClick = { showCreateFrameDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_custom_frame_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Create / Upload Custom Official Frame", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            items(frameCatalog, key = { it.id }) { frame ->
                                CeoGoldCard {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (frame.previewUrl.isNotBlank()) {
                                            AsyncImage(model = frame.previewUrl, contentDescription = frame.name, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                                        } else {
                                            Text(frame.emoji, style = MaterialTheme.typography.headlineSmall)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(frame.name, fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                            Text("ID: ${frame.id} • Rarity: ${frame.rarity}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        CeoGoldPill(frame.rarity.uppercase(), CeoLuxuryColors.LuxuryGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCreateBadgeDialog) {
            var name by remember { mutableStateOf("") }
            var category by remember { mutableStateOf("custom") }
            var emoji by remember { mutableStateOf("🏅") }
            var colorHex by remember { mutableStateOf("#F5C451") }
            var pickedUri by remember { mutableStateOf<Uri?>(null) }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) pickedUri = uri
            }
            AlertDialog(
                onDismissRequest = { showCreateBadgeDialog = false },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("New Official Badge", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Badge Name") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = emoji, onValueChange = { emoji = it }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = colorHex, onValueChange = { colorHex = it }, label = { Text("Hex Color") }, singleLine = true, modifier = Modifier.weight(1.4f))
                        }
                        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category (custom/vip/payroll/host)") }, singleLine = true)
                        OutlinedButton(
                            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (pickedUri != null) "Artwork Selected ✓" else "Upload Badge PNG/Image (Optional)")
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { showCreateBadgeDialog = false }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            onCreateCustomBadge(name, category, emoji, colorHex, pickedUri)
                            showCreateBadgeDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                    ) { Text("Save Badge", fontWeight = FontWeight.Bold) }
                }
            )
        }

        if (showCreateFrameDialog) {
            var name by remember { mutableStateOf("") }
            var rarity by remember { mutableStateOf("Royal Gold") }
            var emoji by remember { mutableStateOf("👑") }
            var accentHex by remember { mutableStateOf("#F5C451") }
            var pickedUri by remember { mutableStateOf<Uri?>(null) }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) pickedUri = uri
            }
            AlertDialog(
                onDismissRequest = { showCreateFrameDialog = false },
                containerColor = CeoLuxuryColors.ObsidianCard,
                title = { Text("New Official Avatar Frame", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Frame Name") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = emoji, onValueChange = { emoji = it }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = rarity, onValueChange = { rarity = it }, label = { Text("Rarity") }, singleLine = true, modifier = Modifier.weight(1.4f))
                        }
                        OutlinedTextField(value = accentHex, onValueChange = { accentHex = it }, label = { Text("Accent Hex") }, singleLine = true)
                        OutlinedButton(
                            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (pickedUri != null) "Frame Artwork Selected ✓" else "Upload Frame Image (Optional)")
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { showCreateFrameDialog = false }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            onCreateCustomFrame(name, rarity, emoji, accentHex, pickedUri)
                            showCreateFrameDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.InkOnGold)
                    ) { Text("Save Frame", fontWeight = FontWeight.Bold) }
                }
            )
        }
    }
}

// =========================================================================
// 4. UNIFIED TRANSACTION HISTORY LEDGER (BLACK + GOLD LUXURY)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoTransactionHistoryScreen(
    economyLedger: List<CoinEconomyLedgerEntry> = emptyList(),
    recharges: List<CoinRecharge>,
    diamondLedger: List<DiamondLedgerEntry>,
    sellerInventoryLedger: List<CoinSellerInventoryTx>,
    withdrawals: List<WithdrawalRequest>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }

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
                    title = { Text("Global Transaction History", fontWeight = FontWeight.ExtraBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_tx_history_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                ScrollableTabRow(
                    selectedTabIndex = tab,
                    containerColor = CeoLuxuryColors.ObsidianSurface,
                    contentColor = CeoLuxuryColors.LuxuryGold,
                    edgePadding = 12.dp
                ) {
                    listOf(
                        "All Economy (${economyLedger.size})",
                        "Coin Recharges (${recharges.size})",
                        "Diamond Ledger (${diamondLedger.size})",
                        "Seller Stock (${sellerInventoryLedger.size})",
                        "Withdrawals (${withdrawals.size})"
                    ).forEachIndexed { idx, label ->
                        Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label, maxLines = 1) })
                    }
                }
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    CeoGoldSearchField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "Filter by Tx ID, UID, Name, Type, Receipt, or Seller Code"
                    )
                }
                val q = search.trim()
                LazyColumn(
                    modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (tab) {
                        0 -> {
                            val list = economyLedger.filter {
                                q.isEmpty() ||
                                    it.txId.contains(q, true) ||
                                    it.senderName.contains(q, true) ||
                                    it.senderUid.contains(q, true) ||
                                    it.receiverName.contains(q, true) ||
                                    it.receiverUid.contains(q, true) ||
                                    it.transactionType.contains(q, true) ||
                                    it.note.contains(q, true)
                            }
                            if (list.isEmpty()) {
                                item {
                                    CeoGoldCard {
                                        Text(
                                            "No unified economy transactions recorded yet. Every coin credit, gift, transfer, exchange, store purchase, and withdrawal logs here immutably.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CeoLuxuryColors.InkSecondary
                                        )
                                    }
                                }
                            } else {
                                items(list, key = { it.id.ifBlank { it.txId } }) { entry ->
                                    val isPositive = entry.transactionType in setOf(
                                        "admin_credit", "seller_stock_credit", "seller_transfer", "withdrawal_rejected_refund", "promo_reward"
                                    )
                                    CeoGoldCard {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "${entry.transactionType.replace('_', ' ').uppercase()} • ${entry.status.uppercase()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CeoLuxuryColors.LuxuryGold,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "${entry.senderName.ifBlank { entry.senderUid.take(8) }} → ${entry.receiverName.ifBlank { entry.receiverUid.take(8) }}",
                                                    fontWeight = FontWeight.Bold,
                                                    color = CeoLuxuryColors.InkPrimary
                                                )
                                                Text(
                                                    "Tx: ${entry.txId.take(20)} • Bal: ${entry.previousBalance} → ${entry.newBalance} • ${formatEpoch(entry.createdAtMillis)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CeoLuxuryColors.InkSecondary
                                                )
                                                if (entry.note.isNotBlank()) {
                                                    Text(
                                                        entry.note,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = CeoLuxuryColors.InkSecondary,
                                                        maxLines = 2
                                                    )
                                                }
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                if (entry.coinAmount > 0L) {
                                                    Text(
                                                        "${if (isPositive) "+" else ""}${entry.coinAmount} 🪙",
                                                        color = if (isPositive) CeoLuxuryColors.Emerald else CeoLuxuryColors.LuxuryGold,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                                if (entry.diamondAmount > 0L) {
                                                    Text(
                                                        "${entry.diamondAmount} 💎",
                                                        color = CeoLuxuryColors.Emerald,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            val list = recharges.filter {
                                q.isEmpty() || it.targetName.contains(q, true) || it.targetLalaId.contains(q, true) || it.receiptNumber.contains(q, true) || it.actorName.contains(q, true)
                            }
                            items(list, key = { it.id }) { rec ->
                                CeoGoldCard {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${rec.targetName} (ID ${rec.targetLalaId})", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                            Text("${rec.receiptNumber} • By ${rec.actorName} (${rec.actorRole})", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        Text(
                                            "${if (rec.direction == "add") "+" else "-"}${rec.amountCoins} Coins",
                                            color = if (rec.direction == "add") CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                        2 -> {
                            val list = diamondLedger.filter {
                                q.isEmpty() || it.hostName.contains(q, true) || it.senderName.contains(q, true) || it.giftName.contains(q, true) || it.hostUid.contains(q, true)
                            }
                            items(list, key = { it.id }) { d ->
                                CeoGoldCard {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${d.giftEmoji} ${d.giftName} x${d.quantity} → ${d.hostName}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                            Text("From ${d.senderName} • ${d.coinsSpent} coins (${d.conversionPercent}%) • ${formatEpoch(d.createdAtMillis)}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        Text("+${d.diamondsAwarded} 💎", color = CeoLuxuryColors.Emerald, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                        3 -> {
                            val list = sellerInventoryLedger.filter {
                                q.isEmpty() || it.sellerName.contains(q, true) || it.sellerCode.contains(q, true) || it.reason.contains(q, true)
                            }
                            items(list, key = { it.id }) { tx ->
                                val isAdd = tx.direction == "ceo_add"
                                CeoGoldCard {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${tx.sellerName} (${tx.sellerCode}) • ${tx.direction.uppercase()}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                            Text("${tx.reason} • ${tx.previousStock}→${tx.newStock} • ${formatEpoch(tx.createdAtMillis)}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        Text(
                                            "${if (isAdd) "+" else "-"}${tx.amountCoins}",
                                            color = if (isAdd) CeoLuxuryColors.Emerald else CeoLuxuryColors.Crimson,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                        4 -> {
                            val list = withdrawals.filter {
                                q.isEmpty() || it.userName.contains(q, true) || it.userId.contains(q, true) || it.payoutMethod.contains(q, true) || it.status.contains(q, true)
                            }
                            items(list, key = { it.id }) { w ->
                                CeoGoldCard {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${w.userName} • ${w.payoutMethod}", fontWeight = FontWeight.Bold, color = CeoLuxuryColors.InkPrimary)
                                            Text("${w.accountHint} • Status: ${w.status.uppercase()}", style = MaterialTheme.typography.labelSmall, color = CeoLuxuryColors.InkSecondary)
                                        }
                                        Text("${w.amountPoints} 💎", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

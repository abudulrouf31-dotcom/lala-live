package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserProfile
import com.example.data.virtualstore.*
import com.example.ui.components.FramedUserAvatar
import com.example.ui.components.VirtualAssetImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoAssignVirtualItemScreen(
    isCeo: Boolean,
    users: List<UserProfile>,
    virtualItems: List<VirtualItem>,
    allAssignments: List<UserVirtualItem>,
    busy: Boolean,
    initialUserQuery: String = "",
    onAssignItem: (
        targetUser: UserProfile,
        item: VirtualItem,
        durationLabel: String,
        durationDays: Int,
        isPaid: Boolean,
        chargeCoins: Long,
        autoEquip: Boolean
    ) -> Unit,
    onExtendAssignment: (UserVirtualItem, Int) -> Unit,
    onRevokeAssignment: (UserVirtualItem, String) -> Unit,
    onReplaceAssignment: (UserVirtualItem, VirtualItem) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Assign by User ID, 1 = Active & History
    var userSearchQuery by remember(initialUserQuery) { mutableStateOf(initialUserQuery) }
    var selectedUser by remember { mutableStateOf<UserProfile?>(null) }
    var itemQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<VirtualItemType?>(null) }
    var selectedItem by remember { mutableStateOf<VirtualItem?>(null) }

    var selectedDurationDays by remember { mutableIntStateOf(7) }
    var selectedDurationLabel by remember { mutableStateOf("7 Days") }
    var customDaysText by remember { mutableStateOf("") }
    var isPaidAssignment by remember { mutableStateOf(false) }
    var chargeCoinsText by remember { mutableStateOf("0") }
    var autoEquip by remember { mutableStateOf(true) }

    var historyFilter by remember { mutableStateOf("all") } // all, active, expired, revoked
    var historyQuery by remember { mutableStateOf("") }
    var replacingAssignment by remember { mutableStateOf<UserVirtualItem?>(null) }

    val matchingUsers = remember(users, userSearchQuery) {
        val q = userSearchQuery.trim().lowercase()
        if (q.isBlank()) users.take(6)
        else users.filter {
            it.lalaId.lowercase().contains(q) ||
                it.userId.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.username.orEmpty().lowercase().contains(q)
        }.take(10)
    }

    val matchingItems = remember(virtualItems, itemQuery, selectedTypeFilter) {
        val q = itemQuery.trim().lowercase()
        virtualItems.filter { !it.archived }.filter { item ->
            val matchType = selectedTypeFilter == null || item.resolvedType() == selectedTypeFilter
            val matchText = q.isBlank() || item.itemId.lowercase().contains(q) || item.name.lowercase().contains(q) || item.category.lowercase().contains(q)
            matchType && matchText
        }
    }

    Scaffold(
        containerColor = CeoLuxuryColors.ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CeoLuxuryColors.ObsidianSurface,
                    titleContentColor = CeoLuxuryColors.InkPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_assign_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CeoLuxuryColors.LuxuryGold)
                    }
                },
                title = {
                    Column {
                        Text("Assign Frames & Items by ID", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Direct Admin Grant • Paid Assignment • Extend • Revoke", fontSize = 11.sp, color = CeoLuxuryColors.LuxuryGold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = CeoLuxuryColors.ObsidianSurface,
                contentColor = CeoLuxuryColors.LuxuryGold
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Assign to User ID", fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Assignments (${allAssignments.size})", fontSize = 12.sp) })
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Step 1: Search & Select User ID
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Step 1 — Search User ID / Username", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                CeoGoldSearchField(
                                    value = userSearchQuery,
                                    onValueChange = { userSearchQuery = it },
                                    placeholder = "Enter exact User ID (e.g. 1111), UID, or Name..."
                                )
                                if (selectedUser != null) {
                                    val u = selectedUser!!
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0x24D4AF37))
                                            .border(1.dp, CeoLuxuryColors.LuxuryGold, RoundedCornerShape(12.dp))
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FramedUserAvatar(
                                            avatarUri = u.avatarUri,
                                            displayName = u.displayName,
                                            frameId = u.equippedFrameId,
                                            frameAssetUrl = u.equippedFrameUrl,
                                            size = 44.dp,
                                            userLevel = u.userLevel,
                                            vipTier = u.vipTier
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(u.displayName, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("ID ${u.lalaId} • Coins: ${u.coinsBalance} • Role: ${u.role.uppercase()}", color = CeoLuxuryColors.LuxuryGold, fontSize = 11.sp)
                                        }
                                        TextButton(onClick = { selectedUser = null }) {
                                            Text("Change", color = CeoLuxuryColors.InkSecondary, fontSize = 11.sp)
                                        }
                                    }
                                } else {
                                    matchingUsers.forEach { u ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { selectedUser = u }
                                                .padding(vertical = 6.dp, horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            FramedUserAvatar(
                                                avatarUri = u.avatarUri,
                                                displayName = u.displayName,
                                                frameId = u.equippedFrameId,
                                                frameAssetUrl = u.equippedFrameUrl,
                                                size = 36.dp,
                                                userLevel = u.userLevel,
                                                vipTier = u.vipTier
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(u.displayName, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                Text("ID ${u.lalaId} • ${u.coinsBalance} Coins", color = CeoLuxuryColors.InkSecondary, fontSize = 11.sp)
                                            }
                                            CeoGoldPill(text = "Select")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Step 2: Select Custom Frame / Entry Animation / Badge / Effect
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Step 2 — Select Item from Library", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                CeoGoldSearchField(
                                    value = itemQuery,
                                    onValueChange = { itemQuery = it },
                                    placeholder = "Filter by FRAME, ENTRY, GIFT, BAG, UID, or name..."
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item {
                                        FilterChip(
                                            selected = selectedTypeFilter == null,
                                            onClick = { selectedTypeFilter = null },
                                            label = { Text("All Types", fontSize = 11.sp) }
                                        )
                                    }
                                    items(VirtualItemType.entries) { type ->
                                        FilterChip(
                                            selected = selectedTypeFilter == type,
                                            onClick = { selectedTypeFilter = type },
                                            label = { Text(type.label, fontSize = 11.sp) }
                                        )
                                    }
                                }
                                if (matchingItems.isEmpty()) {
                                    Text("No items in Virtual Library yet. Create one first in Frame & Store Creator.", color = CeoLuxuryColors.InkSecondary, fontSize = 12.sp)
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(matchingItems, key = { it.itemId }) { item ->
                                            val isChosen = selectedItem?.itemId == item.itemId
                                            Column(
                                                modifier = Modifier
                                                    .width(126.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(if (isChosen) Color(0x33D4AF37) else Color(0xFF14121D))
                                                    .border(
                                                        width = if (isChosen) 2.dp else 1.dp,
                                                        color = if (isChosen) CeoLuxuryColors.LuxuryGold else CeoLuxuryColors.GoldBorder.copy(alpha = 0.4f),
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .clickable {
                                                        selectedItem = item
                                                        val firstOpt = item.activeOptions().firstOrNull()
                                                        if (firstOpt != null) {
                                                            selectedDurationDays = firstOpt.durationDays
                                                            selectedDurationLabel = firstOpt.label
                                                            chargeCoinsText = firstOpt.priceCoins.toString()
                                                        }
                                                    }
                                                    .padding(10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                VirtualAssetImage(
                                                    model = item.resolvedPreviewUrl(),
                                                    contentDescription = item.name,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(56.dp)
                                                )
                                                Text(item.name, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(item.itemId, color = CeoLuxuryColors.LuxuryGold, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Step 3 & 4: Duration + Admin Grant vs Paid Assignment + Confirm
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Step 3 — Duration & Assignment Mode", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val presets = listOf(
                                        1 to "1 Day", 3 to "3 Days", 7 to "7 Days", 15 to "15 Days",
                                        25 to "25 Days", 30 to "30 Days", 90 to "90 Days", 365 to "365 Days", 0 to "Permanent"
                                    )
                                    items(presets) { (days, label) ->
                                        FilterChip(
                                            selected = customDaysText.isBlank() && selectedDurationDays == days,
                                            onClick = {
                                                customDaysText = ""
                                                selectedDurationDays = days
                                                selectedDurationLabel = label
                                                selectedItem?.durationOptions?.firstOrNull { it.durationDays == days }?.let {
                                                    chargeCoinsText = it.priceCoins.toString()
                                                }
                                            },
                                            label = { Text(label, fontSize = 11.sp) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = customDaysText,
                                    onValueChange = { raw ->
                                        val clean = raw.filter { it.isDigit() }.take(4)
                                        customDaysText = clean
                                        clean.toIntOrNull()?.let { d ->
                                            selectedDurationDays = d
                                            selectedDurationLabel = if (d == 0) "Permanent" else "$d Days"
                                        }
                                    },
                                    label = { Text("Or Custom Duration Days (leave blank to use preset)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !isPaidAssignment,
                                        onClick = { isPaidAssignment = false },
                                        label = { Text("Admin Grant (0 Coins)") }
                                    )
                                    FilterChip(
                                        selected = isPaidAssignment,
                                        onClick = { isPaidAssignment = true },
                                        label = { Text("Paid Assignment") }
                                    )
                                }

                                if (isPaidAssignment) {
                                    OutlinedTextField(
                                        value = chargeCoinsText,
                                        onValueChange = { chargeCoinsText = it.filter { c -> c.isDigit() }.take(9) },
                                        label = { Text("Coins to Deduct from User Wallet") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = autoEquip, onCheckedChange = { autoEquip = it })
                                    Spacer(Modifier.width(8.dp))
                                    Text("Auto-equip immediately on user's profile & live rooms", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                }

                                // Summary & Confirm Button
                                val u = selectedUser
                                val item = selectedItem
                                if (u != null && item != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0x20D4AF37),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Review Assignment", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text("User: ${u.displayName} (ID ${u.lalaId})", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                            Text("Item: ${item.name} (${item.itemId})", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                            Text(
                                                "Duration: $selectedDurationLabel • Mode: ${if (isPaidAssignment) "Paid (${chargeCoinsText.ifBlank { "0" }} Coins)" else "Free Admin Grant"}",
                                                color = CeoLuxuryColors.InkSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        val target = selectedUser ?: return@Button
                                        val chosen = selectedItem ?: return@Button
                                        val coins = if (isPaidAssignment) (chargeCoinsText.toLongOrNull() ?: 0L) else 0L
                                        onAssignItem(target, chosen, selectedDurationLabel, selectedDurationDays, isPaidAssignment, coins, autoEquip)
                                    },
                                    enabled = isCeo && !busy && selectedUser != null && selectedItem != null &&
                                        (!isPaidAssignment || (chargeCoinsText.toLongOrNull() ?: 0L) > 0L),
                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.ObsidianBg),
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("ceo_confirm_assign_btn")
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CeoLuxuryColors.ObsidianBg, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Verified, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Confirm & Assign Item to User", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Tab 1: Active, Expired & Revoked Assignments Ledger
                val nowMs = System.currentTimeMillis()
                val filteredAssignments = remember(allAssignments, historyFilter, historyQuery) {
                    val q = historyQuery.trim().lowercase()
                    allAssignments.filter { a ->
                        val statusMatch = when (historyFilter) {
                            "active" -> a.isUsable(nowMs)
                            "expired" -> !a.revoked && a.isExpired(nowMs)
                            "revoked" -> a.revoked
                            else -> true
                        }
                        val qMatch = q.isBlank() ||
                            a.userLalaId.lowercase().contains(q) ||
                            a.userName.lowercase().contains(q) ||
                            a.itemId.lowercase().contains(q) ||
                            a.assignmentId.lowercase().contains(q)
                        statusMatch && qMatch
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        CeoGoldSearchField(
                            value = historyQuery,
                            onValueChange = { historyQuery = it },
                            placeholder = "Search by User ID, Assignment ID, or Item ID..."
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("all" to "All", "active" to "Active", "expired" to "Expired", "revoked" to "Revoked").forEach { (key, lbl) ->
                                item {
                                    FilterChip(selected = historyFilter == key, onClick = { historyFilter = key }, label = { Text(lbl, fontSize = 11.sp) })
                                }
                            }
                        }
                    }
                    items(filteredAssignments, key = { it.assignmentId }) { asn ->
                        val validity = VirtualStoreEngine.remainingValidityLabel(asn, nowMs)
                        CeoGoldCard {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    VirtualAssetImage(
                                        model = asn.resolvedPreviewUrl(),
                                        contentDescription = asn.itemName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text("${asn.itemName} (${asn.itemId})", color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("User: ${asn.userName} • ID ${asn.userLalaId}", color = CeoLuxuryColors.LuxuryGold, fontSize = 11.sp)
                                        Text("${asn.assignmentId} • ${asn.source.uppercase()} • $validity", color = CeoLuxuryColors.InkSecondary, fontSize = 10.sp)
                                    }
                                    if (asn.equipped) {
                                        CeoGoldPill(text = "EQUIPPED")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { onExtendAssignment(asn, 7) },
                                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("+7d", fontSize = 11.sp, color = CeoLuxuryColors.LuxuryGold)
                                    }
                                    OutlinedButton(
                                        onClick = { onExtendAssignment(asn, 30) },
                                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("+30d", fontSize = 11.sp, color = CeoLuxuryColors.LuxuryGold)
                                    }
                                    OutlinedButton(
                                        onClick = { replacingAssignment = asn },
                                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Replace", fontSize = 11.sp, color = CeoLuxuryColors.InkPrimary)
                                    }
                                    if (!asn.revoked) {
                                        OutlinedButton(
                                            onClick = { onRevokeAssignment(asn, "CEO manual revocation") },
                                            border = BorderStroke(1.dp, Color(0xFFF87171)),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Revoke", fontSize = 11.sp, color = Color(0xFFF87171))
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

    replacingAssignment?.let { targetAsn ->
        AlertDialog(
            onDismissRequest = { replacingAssignment = null },
            containerColor = CeoLuxuryColors.ObsidianSurface,
            title = { Text("Replace ${targetAsn.itemName}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 320.dp)) {
                    items(virtualItems.filter { !it.archived }, key = { it.itemId }) { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onReplaceAssignment(targetAsn, candidate)
                                    replacingAssignment = null
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VirtualAssetImage(model = candidate.resolvedPreviewUrl(), contentDescription = candidate.name, modifier = Modifier.size(40.dp))
                            Column(Modifier.weight(1f)) {
                                Text(candidate.name, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("${candidate.itemId} • ${candidate.resolvedType().label}", color = CeoLuxuryColors.InkSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { replacingAssignment = null }) { Text("Close", color = CeoLuxuryColors.InkSecondary) }
            }
        )
    }
}

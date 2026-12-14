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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Storefront
import com.example.data.CoinSeller
import com.example.data.UserProfile
import com.example.ui.components.FramedUserAvatar
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.text.NumberFormat
import java.util.Locale

private val OwnerCanvas: Color
    @Composable get() = LocalLalaBrand.current.canvasBottom
private val OwnerHeaderStart: Color
    @Composable get() = if (LocalLalaBrand.current.isDark) Color(0xFF140E26) else Color(0xFF1A1130)
private val OwnerHeaderEnd: Color
    @Composable get() = if (LocalLalaBrand.current.isDark) Color(0xFF35165E) else Color(0xFF471C7A)
private val OwnerGold: Color
    @Composable get() = LocalLalaBrand.current.gold
private val OwnerPurple: Color
    @Composable get() = LocalLalaBrand.current.accentPrimary
private val OwnerInk: Color
    @Composable get() = LocalLalaBrand.current.inkPrimary
private val OwnerMuted: Color
    @Composable get() = LocalLalaBrand.current.inkMuted
private val OwnerCard: Color
    @Composable get() = LocalLalaBrand.current.cardSurface
private val OwnerBorder: Color
    @Composable get() = LocalLalaBrand.current.cardBorder
private val OwnerSubtle: Color
    @Composable get() = LocalLalaBrand.current.subtleSurface
private val OwnerGreen = Color(0xFF12A366)
private val OwnerDanger = Color(0xFFD93848)

private val UnlimitedCoinPresets: List<Pair<String, Long>> = listOf(
    "+10K" to 10_000L,
    "+100K" to 100_000L,
    "+1M" to 1_000_000L,
    "+10M" to 10_000_000L,
    "+100M" to 100_000_000L,
    "+1B" to 1_000_000_000L
)

/**
 * Dedicated in-app Owner Unlimited Coins, Change User ID & Official Coin Seller Hiring Center
 * placed right beside "Support fund" in the Me tab (strictly Owner/CEO-only).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerQuickCoinsAndIdScreen(
    isCeo: Boolean,
    initialTab: Int = 0, // 0 = Unlimited Coins, 1 = Change ID, 2 = Hire Coin Sellers
    currentUserProfile: UserProfile? = null,
    lookupUser: UserProfile?,
    isLookingUp: Boolean,
    lookupNotFoundQuery: String?,
    recentUsers: List<UserProfile>,
    isLoadingRecentUsers: Boolean,
    coinTxBusy: Boolean,
    lastTransferReceipt: String?,
    idChangeBusy: Boolean,
    lastIdChangeSummary: String?,
    directorySyncBusy: Boolean,
    hiredCoinSellers: List<CoinSeller> = emptyList(),
    sellerManageBusy: Boolean = false,
    lastSellerActionSummary: String? = null,
    onSearchUser: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit,
    onClearLookup: () -> Unit,
    onRefreshRecentUsers: () -> Unit,
    onSyncAllIds: () -> Unit,
    onAdjustCoins: (target: UserProfile, amountCoins: Long, direction: String, note: String) -> Unit,
    onChangeUserId: (target: UserProfile, newLalaId: String) -> Unit,
    onHireOrUpdateCoinSeller: (
        target: UserProfile,
        coinBalance: Long,
        countryCode: String,
        countryName: String,
        countryFlag: String,
        whatsappNumber: String,
        paymentMethods: List<String>,
        bankAccountDetails: String,
        active: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onRemoveCoinSeller: (CoinSeller) -> Unit = {},
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    if (!isCeo) {
        Scaffold(containerColor = OwnerCanvas) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFEDE8F5))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Restricted",
                            tint = OwnerDanger,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Owner Authorization Required",
                            color = OwnerInk,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "This financial & ID management tool is restricted strictly to the verified application owner.",
                            color = OwnerMuted,
                            fontSize = 13.sp
                        )
                        Button(onClick = onBack, shape = RoundedCornerShape(12.dp)) {
                            Text("Go Back")
                        }
                    }
                }
            }
        }
        return
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var searchQuery by remember { mutableStateOf("") }
    var coinAmountText by remember { mutableStateOf("100000") }
    var coinDirection by remember { mutableStateOf("add") }
    var coinNote by remember { mutableStateOf("Owner Direct Credit") }
    var newIdInput by remember { mutableStateOf("") }
    var sellerCountryFilter by remember { mutableStateOf("ALL") }
    var sellerCountryPickerState by remember { mutableStateOf<Pair<String, (CountryRegionItem) -> Unit>?>(null) }

    sellerCountryPickerState?.let { (iso, callback) ->
        CountryRegionPickerScreen(
            selectedIsoCode = iso,
            onSelectCountry = { chosen ->
                callback(chosen)
                sellerCountryPickerState = null
            },
            onBack = { sellerCountryPickerState = null }
        )
        return
    }

    val clipboard = LocalClipboardManager.current
    val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }

    LaunchedEffect(Unit) {
        onRefreshRecentUsers()
    }

    LaunchedEffect(lookupUser?.userId, lookupUser?.lalaId) {
        if (lookupUser != null) {
            newIdInput = lookupUser.lalaId
        }
    }

    val effectiveRecentUsers = remember(recentUsers, currentUserProfile) {
        val merged = linkedMapOf<String, UserProfile>()
        if (currentUserProfile != null) {
            val selfKey = currentUserProfile.userId.ifBlank { currentUserProfile.id }
            if (selfKey.isNotBlank()) merged[selfKey] = currentUserProfile
        }
        recentUsers.forEach { u ->
            val key = u.userId.ifBlank { u.id }
            if (key.isNotBlank()) {
                // Keep authoritative Firestore record from recentUsers when present
                merged[key] = u
            }
        }
        merged.values.toList()
    }

    val filteredRecent = remember(effectiveRecentUsers, searchQuery) {
        val q = com.example.data.CeoAdminEconomyEngine.cleanSearchText(searchQuery)
        if (q.isBlank()) effectiveRecentUsers
        else {
            effectiveRecentUsers
                .map { u -> u to com.example.data.CeoAdminEconomyEngine.matchUser(u, q) }
                .filter { (_, m) -> m.matched }
                .sortedByDescending { (_, m) -> m.score }
                .map { (u, _) -> u }
        }
    }

    val parsedAmount = com.example.data.CeoAdminEconomyEngine
        .toAsciiDigits(coinAmountText)
        .filter { it in '0'..'9' }
        .toLongOrNull() ?: 0L
    val sanitizedNewId = com.example.data.CeoAdminEconomyEngine.cleanSearchText(newIdInput)
        .replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
        .removePrefix("#")
        .replace(Regex("[^a-zA-Z0-9_-]"), "")

    Scaffold(
        containerColor = OwnerCanvas,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(OwnerHeaderStart, OwnerHeaderEnd)))
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("owner_coins_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (selectedTab) {
                                0 -> "Owner Unlimited Coins"
                                1 -> "Owner Change User ID"
                                else -> "Hire Official Coin Sellers"
                            },
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (selectedTab) {
                                2 -> "CEO-Only Country, Flag, WhatsApp & Bank Setup"
                                else -> "Search any registered ID • Instant Firestore Sync"
                            },
                            color = Color(0xFFD8CDF5),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, OwnerGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = !directorySyncBusy, onClick = onSyncAllIds)
                            .testTag("owner_sync_all_ids_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (directorySyncBusy) {
                                CircularProgressIndicator(
                                    color = OwnerGold,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync all user IDs",
                                    tint = OwnerGold,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = "Sync IDs",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Mode Switcher Tabs (3-way: Coins | Change ID | Coin Sellers)
                item(key = "owner_mode_tabs") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OwnerCard,
                        border = BorderStroke(1.dp, OwnerBorder),
                        shadowElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            OwnerModeTabChip(
                                title = "Coins",
                                icon = Icons.Outlined.AccountBalanceWallet,
                                selected = selectedTab == 0,
                                accent = OwnerGold,
                                testTagName = "owner_tab_unlimited_coins",
                                onClick = { selectedTab = 0 },
                                modifier = Modifier.weight(1f)
                            )
                            OwnerModeTabChip(
                                title = "Change ID",
                                icon = Icons.Outlined.Badge,
                                selected = selectedTab == 1,
                                accent = OwnerPurple,
                                testTagName = "owner_tab_change_id",
                                onClick = { selectedTab = 1 },
                                modifier = Modifier.weight(1f)
                            )
                            OwnerModeTabChip(
                                title = "Coin Sellers",
                                icon = Icons.Outlined.Storefront,
                                selected = selectedTab == 2,
                                accent = OwnerGreen,
                                testTagName = "owner_tab_coin_sellers",
                                onClick = { selectedTab = 2 },
                                modifier = Modifier.weight(1.12f)
                            )
                        }
                    }
                }

                // Universal User ID Search Box
                item(key = "owner_id_search_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFEBE5F7)),
                        shadowElevation = 1.5.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Find User by ID Number, Name, Email or UID",
                                color = OwnerInk,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    placeholder = {
                                        Text(
                                            text = "Enter User ID (e.g. 5751172)",
                                            fontSize = 13.sp,
                                            color = OwnerMuted
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = "Search ID",
                                            tint = OwnerPurple
                                        )
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    searchQuery = ""
                                                    onClearLookup()
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear search",
                                                    tint = OwnerMuted
                                                )
                                            }
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (searchQuery.isNotBlank()) onSearchUser(searchQuery.trim())
                                        }
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = OwnerPurple,
                                        unfocusedBorderColor = Color(0xFFDCD5EB)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("owner_search_id_input")
                                )
                                Button(
                                    onClick = {
                                        if (searchQuery.isNotBlank()) onSearchUser(searchQuery.trim())
                                    },
                                    enabled = !isLookingUp && searchQuery.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = OwnerPurple),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("owner_search_id_submit")
                                ) {
                                    if (isLookingUp) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text("Search", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (currentUserProfile != null) {
                                val mySelfUid = currentUserProfile.userId.ifBlank { currentUserProfile.id }
                                val myLiveRecord = effectiveRecentUsers.firstOrNull {
                                    it.userId.ifBlank { it.id } == mySelfUid
                                } ?: currentUserProfile
                                val isSelfSelected = lookupUser?.userId?.ifBlank { lookupUser.id } == mySelfUid
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelfSelected) OwnerPurple.copy(alpha = 0.14f) else Color(0xFFF6F2FF),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelfSelected) OwnerPurple else OwnerPurple.copy(alpha = 0.32f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            searchQuery = myLiveRecord.lalaId
                                            onSelectUser(myLiveRecord)
                                        }
                                        .testTag("owner_select_my_ceo_account_btn")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "My CEO Account • ${myLiveRecord.displayName.ifBlank { "CEO" }}",
                                                color = OwnerInk,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "ID: ${myLiveRecord.lalaId}  •  ${nf.format(myLiveRecord.coinsBalance)} coins",
                                                color = OwnerPurple,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = if (isSelfSelected) "Selected" else "Select Me",
                                            color = OwnerPurple,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            if (!lookupNotFoundQuery.isNullOrBlank()) {
                                Text(
                                    text = "No account matched \"$lookupNotFoundQuery\". Tap \"Sync IDs\" above or select from registered accounts below.",
                                    color = OwnerDanger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Selected User Target Card
                if (lookupUser != null) {
                    item(key = "owner_selected_user_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.4.dp, OwnerPurple.copy(alpha = 0.45f)),
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    FramedUserAvatar(
                                        avatarUri = lookupUser.avatarUri,
                                        displayName = lookupUser.displayName,
                                        frameId = lookupUser.equippedFrameId,
                                        size = 54.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lookupUser.displayName.ifBlank { "Lala User" },
                                            color = OwnerInk,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    clipboard.setText(AnnotatedString(lookupUser.lalaId))
                                                    onNotify("Copied ID: ${lookupUser.lalaId}")
                                                }
                                                .padding(vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "ID: ${lookupUser.lalaId}",
                                                color = OwnerPurple,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = "Copy User ID",
                                                tint = OwnerPurple,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = lookupUser.email?.takeIf { it.isNotBlank() } ?: "UID: ${lookupUser.userId.take(16)}...",
                                            color = OwnerMuted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (lookupUser.accountStatus.equals("active", true)) {
                                            OwnerGreen.copy(alpha = 0.12f)
                                        } else {
                                            OwnerDanger.copy(alpha = 0.12f)
                                        }
                                    ) {
                                        Text(
                                            text = lookupUser.accountStatus.uppercase(Locale.US),
                                            color = if (lookupUser.accountStatus.equals("active", true)) OwnerGreen else OwnerDanger,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFFF8E6),
                                        border = BorderStroke(1.dp, Color(0xFFF6DFA2)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                            Text("Current Coins", color = Color(0xFF8A5D00), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = nf.format(lookupUser.coinsBalance),
                                                color = Color(0xFF5C3A00),
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFCEEFF),
                                        border = BorderStroke(1.dp, Color(0xFFE8C8F5)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                            Text("Diamonds", color = Color(0xFF7B1F96), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = nf.format(lookupUser.effectiveWithdrawalDiamonds()),
                                                color = Color(0xFF4F0E63),
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Action Panel (Tab 0 = Unlimited Coins | Tab 1 = Change ID)
                if (lookupUser != null && selectedTab == 0) {
                    item(key = "owner_unlimited_coins_panel") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFEBE5F7)),
                            shadowElevation = 1.5.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { coinDirection = "add" },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (coinDirection == "add") OwnerGreen else Color(0xFFF0EDF7),
                                            contentColor = if (coinDirection == "add") Color.White else OwnerInk
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .testTag("owner_coins_mode_add")
                                    ) {
                                        Text("+ Add Unlimited Coins", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { coinDirection = "deduct" },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (coinDirection == "deduct") OwnerDanger else Color(0xFFD6CEE8)
                                        ),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (coinDirection == "deduct") OwnerDanger.copy(alpha = 0.1f) else Color.Transparent,
                                            contentColor = if (coinDirection == "deduct") OwnerDanger else OwnerMuted
                                        ),
                                        modifier = Modifier
                                            .weight(0.65f)
                                            .height(44.dp)
                                            .testTag("owner_coins_mode_deduct")
                                    ) {
                                        Text("- Deduct", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Text(
                                    text = "Quick Unlimited Presets",
                                    color = OwnerMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    UnlimitedCoinPresets.forEach { (label, presetVal) ->
                                        val isPicked = parsedAmount == presetVal
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isPicked) Color(0xFFFFF1C7) else Color(0xFFF6F4FA),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isPicked) OwnerGold else Color(0xFFE5DFEF)
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { coinAmountText = presetVal.toString() }
                                                .testTag("owner_coin_preset_$presetVal")
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isPicked) Color(0xFF7A4B00) else OwnerInk,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = coinAmountText,
                                    onValueChange = { raw ->
                                        coinAmountText = com.example.data.CeoAdminEconomyEngine
                                            .toAsciiDigits(raw)
                                            .filter { it in '0'..'9' }
                                            .take(15)
                                    },
                                    singleLine = true,
                                    label = { Text("Custom Unlimited Coin Amount") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.MonetizationOn,
                                            contentDescription = null,
                                            tint = OwnerGold
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("owner_coin_amount_input")
                                )

                                OutlinedTextField(
                                    value = coinNote,
                                    onValueChange = { coinNote = it.take(120) },
                                    singleLine = true,
                                    label = { Text("Note / Reference (optional)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("owner_coin_note_input")
                                )

                                if (parsedAmount > 0L) {
                                    val projected = if (coinDirection == "add") {
                                        lookupUser.coinsBalance + parsedAmount
                                    } else {
                                        (lookupUser.coinsBalance - parsedAmount).coerceAtLeast(0L)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF5F1FF)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "New Balance Preview",
                                                color = OwnerMuted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${nf.format(projected)} coins",
                                                color = OwnerPurple,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (parsedAmount <= 0L) {
                                            onNotify("Please enter a valid coin amount greater than 0.")
                                        } else {
                                            onAdjustCoins(
                                                lookupUser,
                                                parsedAmount,
                                                coinDirection,
                                                coinNote.trim().ifBlank { "Owner Unlimited Credit" }
                                            )
                                        }
                                    },
                                    enabled = !coinTxBusy && parsedAmount > 0L,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (coinDirection == "add") OwnerPurple else OwnerDanger
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("owner_send_unlimited_coins_btn")
                                ) {
                                    if (coinTxBusy) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Processing...", fontWeight = FontWeight.Bold)
                                    } else {
                                        val actionLabel = if (coinDirection == "add") {
                                            "Send ${nf.format(parsedAmount)} Coins to ID ${lookupUser.lalaId}"
                                        } else {
                                            "Deduct ${nf.format(parsedAmount)} Coins from ID ${lookupUser.lalaId}"
                                        }
                                        Text(
                                            text = actionLabel,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (!lastTransferReceipt.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = OwnerGreen.copy(alpha = 0.11f),
                                        border = BorderStroke(1.dp, OwnerGreen.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Success",
                                                tint = OwnerGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = lastTransferReceipt,
                                                color = Color(0xFF0A663F),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (lookupUser != null && selectedTab == 1) {
                    item(key = "owner_change_id_panel") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFEBE5F7)),
                            shadowElevation = 1.5.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Assign New Searchable User ID Number",
                                    color = OwnerInk,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Updates both users and global publicProfiles directory immediately so the new ID works in every search bar across LALA LIVE.",
                                    color = OwnerMuted,
                                    fontSize = 12.sp
                                )

                                OutlinedTextField(
                                    value = newIdInput,
                                    onValueChange = { raw -> newIdInput = raw.take(24) },
                                    singleLine = true,
                                    label = { Text("New ID Number (4–24 digits/letters)") },
                                    placeholder = { Text("e.g. 111111 or 786786") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Badge,
                                            contentDescription = null,
                                            tint = OwnerPurple
                                        )
                                    },
                                    supportingText = {
                                        Text(
                                            text = "Current ID: ${lookupUser.lalaId}  •  New ID: ${sanitizedNewId.ifBlank { "—" }}",
                                            fontSize = 11.5.sp
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("owner_new_id_input")
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("111111", "786786", "100001", "888888", "999999").forEach { sample ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFFF5F1FF),
                                            border = BorderStroke(1.dp, Color(0xFFDFD2FA)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { newIdInput = sample }
                                        ) {
                                            Text(
                                                text = sample,
                                                color = OwnerPurple,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (sanitizedNewId.length !in 4..24) {
                                            onNotify("New ID must be 4–24 digits or letters (no spaces).")
                                        } else {
                                            onChangeUserId(lookupUser, sanitizedNewId)
                                        }
                                    },
                                    enabled = !idChangeBusy && sanitizedNewId.length in 4..24,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = OwnerPurple),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("owner_save_new_id_btn")
                                ) {
                                    if (idChangeBusy) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Updating & Syncing ID...", fontWeight = FontWeight.Bold)
                                    } else {
                                        Text(
                                            text = "Save & Sync New ID ($sanitizedNewId)",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }

                                if (!lastIdChangeSummary.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = OwnerGreen.copy(alpha = 0.11f),
                                        border = BorderStroke(1.dp, OwnerGreen.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "ID Changed",
                                                tint = OwnerGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = lastIdChangeSummary,
                                                color = Color(0xFF0A663F),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedTab == 2) {
                    if (lookupUser != null) {
                        item(key = "owner_hire_coin_seller_form") {
                            val existingMatch = remember(hiredCoinSellers, lookupUser.userId) {
                                hiredCoinSellers.firstOrNull { it.sellerUid == lookupUser.userId }
                            }
                            OwnerCoinSellerHireFormCard(
                                targetUser = lookupUser,
                                existingSeller = existingMatch,
                                sellerManageBusy = sellerManageBusy,
                                lastSellerActionSummary = lastSellerActionSummary,
                                onOpenCountryPicker = { currentIso, onPicked ->
                                    sellerCountryPickerState = currentIso to onPicked
                                },
                                onSaveSeller = onHireOrUpdateCoinSeller,
                                onNotify = onNotify
                            )
                        }
                    } else {
                        item(key = "owner_hire_seller_hint") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = OwnerCard,
                                border = BorderStroke(1.dp, OwnerBorder)
                            ) {
                                Text(
                                    text = "Search any User ID above or tap a Registered User below to hire them as an Official Coin Seller with Country Flag, WhatsApp & Bank Accounts.",
                                    color = OwnerMuted,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    // Hired Coin Sellers Directory (Filterable by Country)
                    item(key = "owner_hired_sellers_header") {
                        val sellerCountries = remember(hiredCoinSellers) {
                            hiredCoinSellers
                                .map { CoinSellerCountryHelper.resolveCountry(it.countryCode.ifBlank { it.countryName }) }
                                .distinctBy { it.isoCode }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Official Coin Sellers List (${hiredCoinSellers.size})",
                                color = OwnerInk,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (sellerCountries.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val allSelected = sellerCountryFilter == "ALL"
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (allSelected) OwnerPurple else OwnerCard,
                                        border = BorderStroke(1.dp, if (allSelected) OwnerPurple else OwnerBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { sellerCountryFilter = "ALL" }
                                    ) {
                                        Text(
                                            text = "All (${hiredCoinSellers.size})",
                                            color = if (allSelected) Color.White else OwnerInk,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                        )
                                    }
                                    sellerCountries.forEach { country ->
                                        val count = hiredCoinSellers.count {
                                            CoinSellerCountryHelper.normalizeIso(it.countryCode) == country.isoCode
                                        }
                                        val picked = sellerCountryFilter == country.isoCode
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (picked) OwnerPurple else OwnerCard,
                                            border = BorderStroke(1.dp, if (picked) OwnerPurple else OwnerBorder),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { sellerCountryFilter = country.isoCode }
                                        ) {
                                            Text(
                                                text = "${country.flag} ${country.name} ($count)",
                                                color = if (picked) Color.White else OwnerInk,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val visibleHiredSellers = if (sellerCountryFilter == "ALL") {
                        hiredCoinSellers
                    } else {
                        hiredCoinSellers.filter {
                            CoinSellerCountryHelper.normalizeIso(it.countryCode) == sellerCountryFilter
                        }
                    }

                    if (visibleHiredSellers.isEmpty()) {
                        item(key = "owner_hired_sellers_empty") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = OwnerCard,
                                border = BorderStroke(1.dp, OwnerBorder)
                            ) {
                                Text(
                                    text = "No Official Coin Sellers hired for this country yet.",
                                    color = OwnerMuted,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = visibleHiredSellers,
                            key = { "hired_${it.sellerUid.ifBlank { it.id }}" }
                        ) { seller ->
                            OwnerHiredCoinSellerRow(
                                seller = seller,
                                onEdit = { targetSeller ->
                                    searchQuery = targetSeller.lalaId
                                    val cached = recentUsers.firstOrNull { it.userId == targetSeller.sellerUid }
                                    if (cached != null) {
                                        onSelectUser(cached)
                                    } else {
                                        onSelectUser(
                                            UserProfile(
                                                userId = targetSeller.sellerUid,
                                                lalaId = targetSeller.lalaId,
                                                displayName = targetSeller.displayName,
                                                avatarUri = targetSeller.avatarUri,
                                                countryCode = targetSeller.countryCode,
                                                countryName = targetSeller.countryName
                                            )
                                        )
                                        onSearchUser(targetSeller.lalaId)
                                    }
                                },
                                onRemove = onRemoveCoinSeller
                            )
                        }
                    }
                }

                // Registered Users Quick-Select List (always visible so Owner can tap any user immediately!)
                item(key = "owner_recent_users_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Registered Users (${filteredRecent.size})",
                            color = OwnerInk,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        IconButton(
                            onClick = onRefreshRecentUsers,
                            enabled = !isLoadingRecentUsers,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("owner_refresh_users_btn")
                        ) {
                            if (isLoadingRecentUsers) {
                                CircularProgressIndicator(
                                    color = OwnerPurple,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh registered users",
                                    tint = OwnerPurple
                                )
                            }
                        }
                    }
                }

                items(
                    items = filteredRecent,
                    key = { it.userId.ifBlank { it.id } }
                ) { user ->
                    val isSelected = lookupUser?.userId == user.userId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) Color(0xFFF3EBFF) else Color.White,
                        border = BorderStroke(
                            width = if (isSelected) 1.3.dp else 0.8.dp,
                            color = if (isSelected) OwnerPurple else Color(0xFFECE6F6)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                searchQuery = user.lalaId
                                onSelectUser(user)
                            }
                            .testTag("owner_user_row_${user.lalaId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FramedUserAvatar(
                                avatarUri = user.avatarUri,
                                displayName = user.displayName,
                                frameId = user.equippedFrameId,
                                size = 42.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName.ifBlank { "Creator" },
                                    color = OwnerInk,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "ID: ${user.lalaId}  •  ${nf.format(user.coinsBalance)} coins",
                                    color = OwnerMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) OwnerPurple else Color(0xFFF3EFFA)
                            ) {
                                Text(
                                    text = if (isSelected) "Selected" else "Select",
                                    color = if (isSelected) Color.White else OwnerPurple,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerModeTabChip(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) OwnerInk else OwnerMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                color = if (selected) OwnerInk else OwnerMuted,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

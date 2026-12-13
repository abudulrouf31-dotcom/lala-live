package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.components.FramedUserIdPill
import com.example.ui.components.VirtualAssetImage

/**
 * Dynamic Firebase-backed LALA LIVE Virtual Items Store (Module 8 & 9).
 * Renders all published custom PNG/GIF/WebP frames, ID frames, live frames, entry animations,
 * badges, special effects, and limited editions uploaded by the CEO with zero APK rebuild required.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynamicVirtualStoreScreen(
    profile: UserProfile?,
    storeItems: List<VirtualItem>,
    myCollection: List<UserVirtualItem>,
    busy: Boolean,
    onPurchaseItem: (itemId: String, optionId: String) -> Unit,
    onEquipOwnedItem: ((UserVirtualItem) -> Unit)? = null,
    onOpenMyCollection: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showcaseTab by remember { mutableStateOf("all") } // all, featured, new, popular, limited
    var selectedCategory by remember { mutableStateOf<VirtualStoreCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var inspectingItem by remember { mutableStateOf<VirtualItem?>(null) }

    val nowMs = System.currentTimeMillis()
    val activeOwnedItemIds = remember(myCollection, nowMs) {
        myCollection.filter { it.isUsable(nowMs) }.map { it.itemId }.toSet()
    }

    // Strictly use authoritative backend-published Firestore store items (zero dummy/hardcoded store items)
    val authoritativeItems = remember(storeItems) {
        VirtualStoreEngine.filterActiveStoreItems(storeItems)
    }

    val availableCategories = remember(authoritativeItems) {
        val extras = authoritativeItems.map { it.resolvedCategory() }
            .filterNot { it in VirtualStoreCategory.primaryStoreCategories }
            .distinct()
        VirtualStoreCategory.primaryStoreCategories + extras
    }

    val filteredItems = remember(authoritativeItems, showcaseTab, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        authoritativeItems.filter { item ->
            val showcaseMatch = when (showcaseTab) {
                "featured" -> item.featured
                "new" -> item.newArrival
                "popular" -> item.popular || item.purchaseCount > 0L
                "limited" -> item.limitedEdition || item.resolvedCategory() == VirtualStoreCategory.LIMITED_EDITION
                else -> true
            }
            val catMatch = selectedCategory == null || item.resolvedCategory() == selectedCategory
            val qMatch = q.isBlank() ||
                item.name.lowercase().contains(q) ||
                item.itemId.lowercase().contains(q) ||
                item.resolvedCategory().label.lowercase().contains(q) ||
                item.resolvedType().label.lowercase().contains(q)
            showcaseMatch && catMatch && qMatch
        }
    }

    Scaffold(
        containerColor = Color(0xFF0E0B1A),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF151026),
                    titleContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vstore_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text("LALA Virtual Store", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(
                            text = "${profile?.coinsBalance ?: 0} Coins Available",
                            color = Color(0xFFFFD700),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onOpenMyCollection,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0x33FFD700),
                            contentColor = Color(0xFFFFD700)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp).testTag("vstore_open_collection_btn")
                    ) {
                        Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("My Collection (${activeOwnedItemIds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search frames, entry effects, gifts, bags, unique IDs...", color = Color(0xFF9E95B8), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFFFFD700)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFFFFD700),
                    unfocusedBorderColor = Color(0x44A855F7),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF1A1330),
                    unfocusedContainerColor = Color(0xFF1A1330)
                ),
                modifier = Modifier.fillMaxWidth().testTag("vstore_search_input")
            )

            // Showcase tabs: All / Featured / New Arrivals / Popular / Limited Edition
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf(
                    "all" to "All Items",
                    "featured" to "Featured",
                    "new" to "New Arrivals",
                    "popular" to "Popular",
                    "limited" to "Limited Edition"
                )
                items(tabs) { (key, label) ->
                    val selected = showcaseTab == key
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) Color(0xFFFFD700) else Color(0xFF1E1638),
                        border = BorderStroke(1.dp, if (selected) Color(0xFFFFD700) else Color(0x44FFFFFF)),
                        modifier = Modifier.clickable { showcaseTab = key }
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color(0xFF120D22) else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // All 9 Digital Store Categories (plus any active legacy categories)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${authoritativeItems.size})", fontSize = 11.sp) },
                        modifier = Modifier.testTag("vstore_cat_all")
                    )
                }
                items(availableCategories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label, fontSize = 11.sp) },
                        modifier = Modifier.testTag("vstore_cat_${cat.code}")
                    )
                }
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        Icon(Icons.Rounded.Storefront, contentDescription = null, tint = Color(0xFFFFD700), modifier = Modifier.size(48.dp))
                        Text("No Published Items Here Yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Gifts, profile frames, entrance effects, name decorations, badges, chat bubbles, room decorations, special effects, and VIP decorations uploaded in the Admin Panel appear here automatically.",
                            color = Color(0xFFB3A9D1),
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredItems, key = { it.itemId }) { item ->
                        val isOwned = item.itemId in activeOwnedItemIds
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF19132E),
                            border = BorderStroke(
                                width = if (item.featured || item.limitedEdition) 1.5.dp else 1.dp,
                                brush = Brush.linearGradient(
                                    if (item.featured || item.limitedEdition) {
                                        listOf(Color(0xFFFFD700), Color(0xFFA855F7))
                                    } else {
                                        listOf(Color(0x44A855F7), Color(0x22FFFFFF))
                                    }
                                )
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inspectingItem = item }
                                .testTag("vstore_item_${item.itemId}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.itemId,
                                        color = Color(0xFFFFD700),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isOwned) Color(0x334ADE80) else Color(0x33A855F7)
                                    ) {
                                        Text(
                                            text = if (isOwned) "OWNED" else item.fileFormat.uppercase(),
                                            color = if (isOwned) Color(0xFF4ADE80) else Color(0xFFE9D5FF),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 9.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(86.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.radialGradient(listOf(Color(0xFF2D1E54), Color(0xFF140F26)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.assetUrl.startsWith("lala_luxury://")) {
                                        com.example.ui.components.AnimatedLuxuryCosmeticPreview(
                                            assetUrl = item.assetUrl,
                                            userInitial = profile?.displayName ?: "L",
                                            size = 76.dp
                                        )
                                    } else if (item.resolvedType() == VirtualItemType.PROFILE_FRAME || item.resolvedType() == VirtualItemType.LIVE_FRAME) {
                                        FramedUserAvatar(
                                            avatarUri = profile?.avatarUri,
                                            displayName = profile?.displayName ?: "L",
                                            frameId = item.itemId,
                                            frameAssetUrl = item.assetUrl,
                                            frameScale = item.scale,
                                            size = 56.dp
                                        )
                                    } else {
                                        VirtualAssetImage(
                                            model = item.resolvedPreviewUrl(),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(74.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = item.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(item.resolvedCategory().label)
                                        if (item.minVipTier > 0) append(" • VIP ${item.minVipTier}+")
                                    },
                                    color = if (item.minVipTier > 0) Color(0xFFFFD700) else Color(0xFFB3A9D1),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                                Button(
                                    onClick = { inspectingItem = item },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFFFD700),
                                        contentColor = Color(0xFF140E24)
                                    ),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    modifier = Modifier.fillMaxWidth().height(36.dp)
                                ) {
                                    Text(
                                        text = "From ${item.startingPriceCoins()} Coins",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Purchase & Duration Selector Dialog
    inspectingItem?.let { item ->
        val activeOptions = remember(item) { item.activeOptions() }
        var selectedOptionId by remember(item.itemId) { mutableStateOf(activeOptions.firstOrNull()?.optionId.orEmpty()) }
        val chosenOption = activeOptions.firstOrNull { it.optionId == selectedOptionId }
        val userVipTier = profile?.vipTier ?: 0
        val vipEligible = item.minVipTier <= 0 || userVipTier >= item.minVipTier
        val canAfford = chosenOption != null && (profile?.coinsBalance ?: 0L) >= chosenOption.priceCoins

        AlertDialog(
            onDismissRequest = { inspectingItem = null },
            containerColor = Color(0xFF161129),
            title = {
                Column {
                    Text(item.name, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text("${item.itemId} • ${item.resolvedType().label}", color = Color(0xFFFFD700), fontSize = 11.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Live Try-On Preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0E0A1B))
                            .border(1.dp, Color(0x55FFD700), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.assetUrl.startsWith("lala_luxury://")) {
                            com.example.ui.components.AnimatedLuxuryCosmeticPreview(
                                assetUrl = item.assetUrl,
                                userInitial = profile?.displayName ?: "LALA",
                                size = 94.dp
                            )
                        } else when (item.resolvedType()) {
                            VirtualItemType.PROFILE_FRAME, VirtualItemType.LIVE_FRAME -> {
                                FramedUserAvatar(
                                    avatarUri = profile?.avatarUri,
                                    displayName = profile?.displayName ?: "LALA",
                                    frameId = item.itemId,
                                    frameAssetUrl = item.assetUrl,
                                    frameScale = item.scale,
                                    size = 74.dp,
                                    userLevel = profile?.userLevel ?: 1,
                                    vipTier = profile?.vipTier ?: 0
                                )
                            }
                            VirtualItemType.ID_FRAME -> {
                                FramedUserIdPill(
                                    lalaId = profile?.lalaId?.ifBlank { "1111" } ?: "1111",
                                    idFrameId = item.itemId,
                                    idFrameUrl = item.assetUrl
                                )
                            }
                            else -> {
                                VirtualAssetImage(
                                    model = item.resolvedPreviewUrl(),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(96.dp)
                                )
                            }
                        }
                    }

                    if (item.description.isNotBlank()) {
                        Text(item.description, color = Color(0xFFC5BBE2), fontSize = 12.sp)
                    }

                    Text("Select Validity Duration", color = Color(0xFFFFD700), fontWeight = FontWeight.Bold, fontSize = 12.sp)

                    activeOptions.forEach { opt ->
                        val picked = opt.optionId == selectedOptionId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (picked) Color(0x33FFD700) else Color(0xFF211A3B))
                                .border(1.dp, if (picked) Color(0xFFFFD700) else Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                                .clickable { selectedOptionId = opt.optionId }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(opt.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${opt.priceCoins} Coins", color = Color(0xFFFFD700), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                    }

                    Text(
                        text = when {
                            !vipEligible -> "Requires VIP ${item.minVipTier}+ (Your VIP: $userVipTier)"
                            canAfford -> "Your balance: ${profile?.coinsBalance ?: 0} Coins"
                            else -> "Insufficient coins (Balance: ${profile?.coinsBalance ?: 0} Coins)"
                        },
                        color = if (vipEligible && canAfford) Color(0xFF4ADE80) else Color(0xFFF87171),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                val ownedRecord = remember(myCollection, item.itemId, nowMs) {
                    myCollection.firstOrNull { it.itemId == item.itemId && it.isUsable(nowMs) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ownedRecord != null && onEquipOwnedItem != null) {
                        Button(
                            onClick = {
                                onEquipOwnedItem(ownedRecord)
                                inspectingItem = null
                            },
                            enabled = !busy && !ownedRecord.equipped,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (ownedRecord.equipped) Color(0xFF10B981) else Color(0xFF8B5CF6),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("vstore_apply_owned_btn")
                        ) {
                            Text(
                                text = if (ownedRecord.equipped) "Applied ✓" else "Apply Now",
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (chosenOption != null && vipEligible) {
                                onPurchaseItem(item.itemId, chosenOption.optionId)
                                inspectingItem = null
                            }
                        },
                        enabled = !busy && vipEligible && canAfford && chosenOption != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color(0xFF120C21)),
                        modifier = Modifier.testTag("vstore_confirm_buy_btn")
                    ) {
                        Text(
                            text = when {
                                !vipEligible -> "VIP ${item.minVipTier}+ Required"
                                chosenOption != null -> if (ownedRecord != null) "Extend (${chosenOption.priceCoins})" else "Buy (${chosenOption.priceCoins})"
                                else -> "Unavailable"
                            },
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingItem = null }) {
                    Text("Cancel", color = Color(0xFFB3A9D1))
                }
            }
        )
    }
}

package com.example.ui.enterprise

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import com.example.data.media.MediaUploadState
import com.example.data.virtualstore.*
import com.example.ui.components.FramedUserAvatar
import com.example.ui.components.FramedUserIdPill
import com.example.ui.components.VirtualAssetImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoVirtualItemCreatorScreen(
    isCeo: Boolean,
    actorName: String,
    allItems: List<VirtualItem>,
    uploadState: MediaUploadState,
    busy: Boolean,
    initialTab: Int = 0, // 0 = Create & Upload, 1 = Permanent Library, 2 = Store Placement
    initialType: VirtualItemType = VirtualItemType.PROFILE_FRAME,
    onCreateItem: (
        name: String,
        description: String,
        type: VirtualItemType,
        category: VirtualStoreCategory,
        pickedUri: Uri?,
        directUrl: String?,
        displayPositions: List<String>,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        animMs: Int,
        visMs: Int,
        entryPos: String,
        textEffect: String,
        showUserId: Boolean,
        showNickname: Boolean,
        soundEnabled: Boolean,
        applicableRoles: List<String>,
        applicableRoomTypes: List<String>,
        durationOptions: List<VirtualItemDurationOption>,
        featured: Boolean,
        limitedEdition: Boolean,
        newArrival: Boolean,
        popular: Boolean,
        published: Boolean
    ) -> Unit,
    onUpdateItem: (
        existing: VirtualItem,
        newName: String,
        newDescription: String,
        newCategory: String,
        newScale: Float,
        newDurationOptions: List<VirtualItemDurationOption>,
        newFeatured: Boolean,
        newLimited: Boolean,
        newPopular: Boolean,
        newPublished: Boolean,
        newArchived: Boolean,
        replacementUri: Uri?
    ) -> Unit,
    onOpenAssignToUser: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var editingItem by remember { mutableStateOf<VirtualItem?>(null) }

    // Creator form state
    var itemName by remember { mutableStateOf("") }
    var itemDesc by remember { mutableStateOf("") }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedCategory by remember(initialType) { mutableStateOf(initialType.defaultCategory) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var directAssetUrl by remember { mutableStateOf("") }
    var scale by remember { mutableFloatStateOf(1.26f) }
    var selectedPositions by remember(initialType) { mutableStateOf(VirtualDisplayPosition.defaultsFor(initialType).toSet()) }

    // Entry Animation specific config
    var entryPosition by remember { mutableStateOf("top") }
    var textEffect by remember { mutableStateOf("gold_shimmer") }
    var animDurationMs by remember { mutableIntStateOf(4500) }
    var showUserId by remember { mutableStateOf(true) }
    var showNickname by remember { mutableStateOf(true) }
    var soundEnabled by remember { mutableStateOf(false) }

    // Store merchandising flags
    var featured by remember { mutableStateOf(false) }
    var limitedEdition by remember { mutableStateOf(false) }
    var newArrival by remember { mutableStateOf(true) }
    var popular by remember { mutableStateOf(false) }
    var published by remember { mutableStateOf(true) }

    // Custom Price & Duration editor state
    var durationOptions by remember { mutableStateOf(VirtualStoreEngine.defaultDurationOptions(1000L)) }
    var customDaysInput by remember { mutableStateOf("25") }
    var customPriceInput by remember { mutableStateOf("2500") }

    // Library filter state
    var libraryQuery by remember { mutableStateOf("") }
    var libraryTypeFilter by remember { mutableStateOf<VirtualItemType?>(null) }
    var replaceTargetItem by remember { mutableStateOf<VirtualItem?>(null) }

    // Zero-permission SAF document picker supporting PNG, GIF, and WebP
    val pickAssetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) pickedUri = uri
    }

    val replaceAssetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = replaceTargetItem
        if (uri != null && target != null) {
            onUpdateItem(
                target, target.name, target.description, target.category, target.scale, target.durationOptions,
                target.featured, target.limitedEdition, target.popular,
                target.published, target.archived, uri
            )
        }
        replaceTargetItem = null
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_vstore_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CeoLuxuryColors.LuxuryGold)
                    }
                },
                title = {
                    Column {
                        Text("Custom Frames & Virtual Store", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "PNG • GIF • WebP Library (${allItems.size} items)",
                            fontSize = 11.sp,
                            color = CeoLuxuryColors.LuxuryGold
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = onOpenAssignToUser,
                        modifier = Modifier.testTag("ceo_vstore_open_assign")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Assign ID", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Create & Upload", fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Library (${allItems.size})", fontSize = 12.sp) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Store Status", fontSize = 12.sp) })
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Upload Progress Banner
                    if (uploadState !is MediaUploadState.Idle) {
                        item {
                            CeoGoldCard {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    when (uploadState) {
                                        is MediaUploadState.Preparing -> Text(uploadState.label, color = CeoLuxuryColors.LuxuryGold, fontSize = 12.sp)
                                        is MediaUploadState.Uploading -> {
                                            Text("${uploadState.label} ${(uploadState.progress * 100).toInt()}%", color = CeoLuxuryColors.LuxuryGold, fontSize = 12.sp)
                                            LinearProgressIndicator(progress = { uploadState.progress }, modifier = Modifier.fillMaxWidth(), color = CeoLuxuryColors.LuxuryGold)
                                        }
                                        is MediaUploadState.Success -> Text(uploadState.label, color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        is MediaUploadState.Error -> Text(uploadState.message, color = Color(0xFFF87171), fontSize = 12.sp)
                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }

                    // 1. Item Type & Auto-ID Preview
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("1. Item Type & Auto-ID", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    CeoGoldPill(text = "${selectedType.idPrefix}-XXXXXX")
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(VirtualItemType.entries) { type ->
                                        FilterChip(
                                            selected = selectedType == type,
                                            onClick = {
                                                selectedType = type
                                                selectedCategory = type.defaultCategory
                                                selectedPositions = VirtualDisplayPosition.defaultsFor(type).toSet()
                                            },
                                            label = { Text(type.label, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Text("Store Category (${VirtualStoreCategory.entries.size} Categories)", color = CeoLuxuryColors.InkSecondary, fontSize = 11.sp)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(VirtualStoreCategory.entries) { cat ->
                                        FilterChip(
                                            selected = selectedCategory == cat,
                                            onClick = { selectedCategory = cat },
                                            label = { Text(cat.label, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Upload PNG / GIF / WebP + Live Transparent Preview
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("2. Upload Transparent PNG / GIF / WebP", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Button(
                                        onClick = {
                                            pickAssetLauncher.launch(arrayOf("image/png", "image/gif", "image/webp"))
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.ObsidianBg),
                                        modifier = Modifier.testTag("ceo_pick_virtual_asset_btn")
                                    ) {
                                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (pickedUri != null) "Change File" else "Select PNG / GIF / WebP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    if (pickedUri != null) {
                                        TextButton(onClick = { pickedUri = null }) {
                                            Text("Clear", color = Color(0xFFF87171), fontSize = 12.sp)
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = directAssetUrl,
                                    onValueChange = { directAssetUrl = it },
                                    label = { Text("Or Paste Direct HTTPS PNG/GIF/WebP URL (optional)", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Live Transparent Mockup Preview
                                val previewModel: Any? = pickedUri ?: directAssetUrl.takeIf { it.startsWith("https://") }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.horizontalGradient(listOf(Color(0xFF161326), Color(0xFF231A10))))
                                        .border(1.dp, CeoLuxuryColors.GoldBorder, RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (previewModel == null) {
                                        Text("Live transparent preview will appear here", color = CeoLuxuryColors.InkSecondary, fontSize = 12.sp)
                                    } else {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            when (selectedType) {
                                                VirtualItemType.PROFILE_FRAME, VirtualItemType.LIVE_FRAME -> {
                                                    Box(modifier = Modifier.size((72f * scale).dp), contentAlignment = Alignment.Center) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(72.dp)
                                                                .clip(CircleShape)
                                                                .background(Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFEC4899)))),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text("VIP", color = Color.White, fontWeight = FontWeight.ExtraBold)
                                                        }
                                                        VirtualAssetImage(
                                                            model = previewModel,
                                                            contentDescription = "Frame preview",
                                                            contentScale = ContentScale.Fit,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                }
                                                VirtualItemType.ID_FRAME -> {
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(Color(0xE614121E))
                                                            .border(1.dp, CeoLuxuryColors.LuxuryGold, RoundedCornerShape(14.dp))
                                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        VirtualAssetImage(model = previewModel, contentDescription = "ID frame preview", modifier = Modifier.size(28.dp))
                                                        Text("ID 1111", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.ExtraBold)
                                                    }
                                                }
                                                else -> {
                                                    VirtualAssetImage(
                                                        model = previewModel,
                                                        contentDescription = "Asset preview",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.fillMaxWidth().height(100.dp)
                                                    )
                                                }
                                            }
                                            Text("Scale: ${String.format("%.2f", scale)}x • Preserves Full PNG/GIF Transparency", color = CeoLuxuryColors.InkSecondary, fontSize = 10.sp)
                                        }
                                    }
                                }

                                // Scale slider
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Frame Scale (${String.format("%.2f", scale)}x)", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Slider(
                                        value = scale,
                                        onValueChange = { scale = it },
                                        valueRange = 1.0f..1.75f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // 3. Metadata & Display Positions
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("3. Name, Description & Display Placement", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                OutlinedTextField(
                                    value = itemName,
                                    onValueChange = { itemName = it },
                                    label = { Text("Item Name (e.g. Royal Dragon Gold Frame)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("ceo_vstore_name_input")
                                )
                                OutlinedTextField(
                                    value = itemDesc,
                                    onValueChange = { itemDesc = it },
                                    label = { Text("Short Description (optional)") },
                                    maxLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Display Placements", color = CeoLuxuryColors.InkSecondary, fontSize = 11.sp)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(VirtualDisplayPosition.entries) { pos ->
                                        val active = pos.code in selectedPositions
                                        FilterChip(
                                            selected = active,
                                            onClick = {
                                                selectedPositions = if (active) selectedPositions - pos.code else selectedPositions + pos.code
                                            },
                                            label = { Text(pos.label, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                // Entry Animation Specific Controls
                                if (selectedType == VirtualItemType.ENTRY_ANIMATION) {
                                    HorizontalDivider(color = CeoLuxuryColors.GoldBorder.copy(alpha = 0.35f))
                                    Text("Entry Animation Settings", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("top", "center", "bottom").forEach { pos ->
                                            FilterChip(
                                                selected = entryPosition == pos,
                                                onClick = { entryPosition = pos },
                                                label = { Text("Pos: ${pos.uppercase()}", fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("gold_shimmer" to "Gold", "royal_glow" to "Royal", "neon_pulse" to "Neon").forEach { (code, lbl) ->
                                            FilterChip(
                                                selected = textEffect == code,
                                                onClick = { textEffect = code },
                                                label = { Text(lbl, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Duration: ${animDurationMs / 1000f}s", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Slider(
                                            value = animDurationMs.toFloat(),
                                            onValueChange = { animDurationMs = it.toInt() },
                                            valueRange = 2000f..10000f,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = showUserId, onCheckedChange = { showUserId = it })
                                            Text("Show ID", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = showNickname, onCheckedChange = { showNickname = it })
                                            Text("Nickname", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = soundEnabled, onCheckedChange = { soundEnabled = it })
                                            Text("Sound", color = CeoLuxuryColors.InkPrimary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Custom Price & Duration System (1d, 3d, 7d, 15d, 25d, 30d, 90d, 365d, Permanent + Custom)
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("4. Custom Price & Duration Options", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Enable/disable any duration independently and customize exact coin prices.", color = CeoLuxuryColors.InkSecondary, fontSize = 11.sp)

                                durationOptions.forEachIndexed { idx, opt ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0x18D4AF37))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Switch(
                                            checked = opt.active,
                                            onCheckedChange = { checked ->
                                                durationOptions = durationOptions.toMutableList().also {
                                                    it[idx] = opt.copy(active = checked)
                                                }
                                            }
                                        )
                                        Text(
                                            text = opt.label,
                                            color = if (opt.active) CeoLuxuryColors.InkPrimary else CeoLuxuryColors.InkSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.width(76.dp)
                                        )
                                        OutlinedTextField(
                                            value = opt.priceCoins.toString(),
                                            onValueChange = { raw ->
                                                val parsed = raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                                durationOptions = durationOptions.toMutableList().also {
                                                    it[idx] = opt.copy(priceCoins = parsed)
                                                }
                                            },
                                            singleLine = true,
                                            label = { Text("Coins", fontSize = 10.sp) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                // Add Custom Duration Row
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = customDaysInput,
                                        onValueChange = { customDaysInput = it.filter { c -> c.isDigit() }.take(4) },
                                        label = { Text("Custom Days", fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = customPriceInput,
                                        onValueChange = { customPriceInput = it.filter { c -> c.isDigit() }.take(9) },
                                        label = { Text("Coins", fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            val days = customDaysInput.toIntOrNull() ?: return@Button
                                            val coins = customPriceInput.toLongOrNull() ?: return@Button
                                            if (days > 0 && coins > 0L) {
                                                val optId = "opt_custom_${days}d"
                                                val newOpt = VirtualItemDurationOption(optId, "$days Days", days, coins, active = true)
                                                durationOptions = (durationOptions.filterNot { it.durationDays == days } + newOpt)
                                                    .sortedBy { if (it.durationDays == 0) Int.MAX_VALUE else it.durationDays }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.AntiqueGold, contentColor = Color.White),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                                    ) {
                                        Text("+ Add", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // 5. Publish Controls & Submit
                    item {
                        CeoGoldCard {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("5. Store Publishing & Badges", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item { FilterChip(selected = published, onClick = { published = !published }, label = { Text("Publish to Store") }) }
                                    item { FilterChip(selected = featured, onClick = { featured = !featured }, label = { Text("Featured") }) }
                                    item { FilterChip(selected = newArrival, onClick = { newArrival = !newArrival }, label = { Text("New Arrival") }) }
                                    item { FilterChip(selected = popular, onClick = { popular = !popular }, label = { Text("Popular") }) }
                                    item { FilterChip(selected = limitedEdition, onClick = { limitedEdition = !limitedEdition }, label = { Text("Limited Edition") }) }
                                }
                                Button(
                                    onClick = {
                                        onCreateItem(
                                            itemName, itemDesc, selectedType, selectedCategory,
                                            pickedUri, directAssetUrl.takeIf { it.isNotBlank() },
                                            selectedPositions.toList(), scale, 0f, 0f,
                                            animDurationMs, animDurationMs, entryPosition, textEffect,
                                            showUserId, showNickname, soundEnabled,
                                            listOf("all"), listOf("video", "audio", "party"),
                                            durationOptions, featured, limitedEdition, newArrival, popular, published
                                        )
                                        itemName = ""
                                        itemDesc = ""
                                        pickedUri = null
                                        directAssetUrl = ""
                                    },
                                    enabled = isCeo && !busy && itemName.isNotBlank() && (pickedUri != null || directAssetUrl.startsWith("https://")),
                                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.ObsidianBg),
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("ceo_vstore_publish_btn")
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CeoLuxuryColors.ObsidianBg, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (published) "Save & Publish to Dynamic Store" else "Save Draft to Permanent Library",
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Tab 1 (Permanent Library) & Tab 2 (Store Status)
                val filteredItems = remember(allItems, libraryQuery, libraryTypeFilter, selectedTab) {
                    val q = libraryQuery.trim().lowercase()
                    allItems.filter { item ->
                        val tabMatch = if (selectedTab == 2) item.published && !item.archived else true
                        val typeMatch = libraryTypeFilter == null || item.resolvedType() == libraryTypeFilter
                        val qMatch = q.isBlank() || item.name.lowercase().contains(q) || item.itemId.lowercase().contains(q) || item.category.lowercase().contains(q)
                        tabMatch && typeMatch && qMatch
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        CeoGoldSearchField(
                            value = libraryQuery,
                            onValueChange = { libraryQuery = it },
                            placeholder = "Search by Item ID (FRAME-000001) or Name..."
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = libraryTypeFilter == null,
                                    onClick = { libraryTypeFilter = null },
                                    label = { Text("All (${allItems.size})", fontSize = 11.sp) }
                                )
                            }
                            items(VirtualItemType.entries) { t ->
                                FilterChip(
                                    selected = libraryTypeFilter == t,
                                    onClick = { libraryTypeFilter = if (libraryTypeFilter == t) null else t },
                                    label = { Text(t.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    if (filteredItems.isEmpty()) {
                        item {
                            CeoGoldCard {
                                Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold, modifier = Modifier.size(36.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("No custom items in this view yet.", color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold)
                                    Text("Upload a PNG, GIF, or WebP in the Create & Upload tab.", color = CeoLuxuryColors.InkSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    items(filteredItems, key = { it.itemId }) { item ->
                        CeoGoldCard {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF151220))
                                            .border(1.dp, CeoLuxuryColors.GoldBorder, RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        VirtualAssetImage(
                                            model = item.resolvedPreviewUrl(),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(56.dp)
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(item.name, color = CeoLuxuryColors.InkPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            CeoGoldPill(text = item.fileFormat.uppercase())
                                        }
                                        Text("${item.itemId} • ${item.resolvedType().label} • ${item.resolvedCategory().label}", color = CeoLuxuryColors.LuxuryGold, fontSize = 11.sp)
                                        Text(
                                            text = "From ${item.startingPriceCoins()} Coins • ${item.activeOptions().size} active durations",
                                            color = CeoLuxuryColors.InkSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateItem(
                                                item, item.name, item.description, item.category, item.scale, item.durationOptions,
                                                item.featured, item.limitedEdition, item.popular,
                                                !item.published, item.archived, null
                                            )
                                        },
                                        border = BorderStroke(1.dp, if (item.published) Color(0xFF4ADE80) else CeoLuxuryColors.GoldBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (item.published) "Published" else "Publish", fontSize = 11.sp, color = if (item.published) Color(0xFF4ADE80) else CeoLuxuryColors.LuxuryGold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            replaceTargetItem = item
                                            replaceAssetLauncher.launch(arrayOf("image/png", "image/gif", "image/webp"))
                                        },
                                        border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Replace Asset", fontSize = 11.sp, color = CeoLuxuryColors.InkPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = { editingItem = item },
                                        border = BorderStroke(1.dp, CeoLuxuryColors.LuxuryGold),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Edit / Archive", fontSize = 11.sp, color = CeoLuxuryColors.LuxuryGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full Edit / Category / Price / Status / Archive Dialog
    editingItem?.let { current ->
        var editName by remember(current.itemId) { mutableStateOf(current.name) }
        var editDescription by remember(current.itemId) { mutableStateOf(current.description) }
        var editCategory by remember(current.itemId) { mutableStateOf(current.resolvedCategory()) }
        var editScale by remember(current.itemId) { mutableFloatStateOf(current.scale) }
        var editFeatured by remember(current.itemId) { mutableStateOf(current.featured) }
        var editLimited by remember(current.itemId) { mutableStateOf(current.limitedEdition) }
        var editPopular by remember(current.itemId) { mutableStateOf(current.popular) }
        var editPublished by remember(current.itemId) { mutableStateOf(current.published) }
        var editArchived by remember(current.itemId) { mutableStateOf(current.archived) }
        var editOptions by remember(current.itemId) { mutableStateOf(current.durationOptions) }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = CeoLuxuryColors.ObsidianSurface,
            title = { Text("Edit ${current.itemId}", color = CeoLuxuryColors.LuxuryGold, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                    item {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Item Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = editDescription,
                            onValueChange = { editDescription = it },
                            label = { Text("Description") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Text("Category", color = CeoLuxuryColors.InkSecondary, fontSize = 11.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(VirtualStoreCategory.entries) { cat ->
                                FilterChip(
                                    selected = editCategory == cat,
                                    onClick = { editCategory = cat },
                                    label = { Text(cat.label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = editFeatured, onClick = { editFeatured = !editFeatured }, label = { Text("Featured", fontSize = 10.sp) })
                            FilterChip(selected = editLimited, onClick = { editLimited = !editLimited }, label = { Text("Limited", fontSize = 10.sp) })
                            FilterChip(selected = editPopular, onClick = { editPopular = !editPopular }, label = { Text("Popular", fontSize = 10.sp) })
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = editPublished, onCheckedChange = { editPublished = it })
                                Text("Published", color = Color(0xFF4ADE80), fontSize = 12.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = editArchived, onCheckedChange = { editArchived = it })
                                Text("Archived", color = Color(0xFFF87171), fontSize = 12.sp)
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = {
                                replaceTargetItem = current
                                editingItem = null
                                replaceAssetLauncher.launch(arrayOf("image/png", "image/gif", "image/webp"))
                            },
                            border = BorderStroke(1.dp, CeoLuxuryColors.GoldBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Replace PNG / GIF / WebP Asset", color = CeoLuxuryColors.LuxuryGold, fontSize = 12.sp)
                        }
                    }
                    items(editOptions.indices.toList()) { idx ->
                        val o = editOptions[idx]
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Switch(
                                checked = o.active,
                                onCheckedChange = { c ->
                                    editOptions = editOptions.toMutableList().also { it[idx] = o.copy(active = c) }
                                }
                            )
                            Text(o.label, color = CeoLuxuryColors.InkPrimary, fontSize = 11.sp, modifier = Modifier.width(66.dp))
                            OutlinedTextField(
                                value = o.priceCoins.toString(),
                                onValueChange = { r ->
                                    val p = r.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    editOptions = editOptions.toMutableList().also { it[idx] = o.copy(priceCoins = p) }
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateItem(
                            current, editName, editDescription, editCategory.code, editScale, editOptions,
                            editFeatured, editLimited, editPopular,
                            !editArchived && editPublished, editArchived, null
                        )
                        editingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CeoLuxuryColors.LuxuryGold, contentColor = CeoLuxuryColors.ObsidianBg)
                ) {
                    Text("Save Changes", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("Cancel", color = CeoLuxuryColors.InkSecondary) }
            }
        )
    }
}

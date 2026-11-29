package com.example.ui.enterprise

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LiveRoom
import com.example.data.UserProfile
import com.example.data.level.*
import com.example.data.live.ActiveSeatLock
import com.example.data.media.MediaUploadState
import com.example.ui.components.CompactLevelBadge
import com.example.ui.components.CompactVipTierBadge
import com.example.viewmodel.EnterpriseViewModel

private val CeoBg = Color(0xFF0B0D17)
private val CeoCard = Color(0xFF141729)
private val CeoBorder = Color(0xFF282E4A)
private val CeoGold = Color(0xFFF59E0B)
private val CeoCyan = Color(0xFF38BDF8)
private val CeoEmerald = Color(0xFF10B981)
private val CeoDanger = Color(0xFFEF4444)

/**
 * CEO Super Admin — Level 1–100 Progression, Curve Multiplier, 100 Badge Artwork,
 * Impact Preview, Version History, Rollback, and JSON Export/Import Control Center.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoLevelManagerScreen(
    vm: EnterpriseViewModel,
    onBack: () -> Unit
) {
    val liveConfig by vm.levelConfig.collectAsState()
    val versions by vm.levelConfigVersions.collectAsState()
    val allUsers by vm.allUsers.collectAsState()
    val badgeUploadState by vm.badgeUploadState.collectAsState()

    var activeTab by remember { mutableIntStateOf(0) }
    var draftThresholds by remember(liveConfig.version) {
        mutableStateOf(LevelProgressionEngine.safeThresholds(liveConfig.thresholds))
    }
    var draftMultiplier by remember(liveConfig.version) { mutableStateOf(liveConfig.curveMultiplier.toString()) }
    var draftRewardsEnabled by remember(liveConfig.version) { mutableStateOf(liveConfig.levelRewardsEnabled) }
    var draftCustomUrls by remember(liveConfig.version) { mutableStateOf(liveConfig.customBadgeUrls) }
    var changeNote by remember { mutableStateOf("") }

    var editingLevel by remember { mutableStateOf<Int?>(null) }
    var editingThresholdText by remember { mutableStateOf("") }
    var badgeUploadTargetLevel by remember { mutableStateOf<Int?>(null) }

    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val badgePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val lvl = badgeUploadTargetLevel
        if (uri != null && lvl != null) {
            vm.uploadCustomLevelBadgeArtwork(lvl, uri) { url ->
                draftCustomUrls = draftCustomUrls + (lvl.toString() to url)
            }
        }
    }

    val impactPreview = remember(allUsers, liveConfig.thresholds, draftThresholds) {
        LevelProgressionEngine.previewThresholdImpact(
            userGiftedTotals = allUsers.map { it.totalGiftedCoins },
            oldThresholds = liveConfig.thresholds,
            newThresholds = draftThresholds
        )
    }

    Scaffold(
        containerColor = CeoBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CeoCard, titleContentColor = Color.White),
                title = {
                    Column {
                        Text("CEO Level 1–100 Manager", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Active Config v${liveConfig.version} • Free Gifting Progression", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_level_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { showExportDialog = true }, modifier = Modifier.testTag("ceo_level_export_btn")) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Export JSON", tint = CeoCyan)
                    }
                    IconButton(onClick = { showImportDialog = true }, modifier = Modifier.testTag("ceo_level_import_btn")) {
                        Icon(Icons.Default.FileUpload, contentDescription = "Import JSON", tint = CeoGold)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = activeTab, containerColor = CeoCard, contentColor = CeoGold) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Thresholds", fontSize = 12.sp) })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("100 Badges", fontSize = 12.sp) })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Versions (${versions.size})", fontSize = 12.sp) })
            }

            if (badgeUploadState is MediaUploadState.Uploading || badgeUploadState is MediaUploadState.Preparing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CeoGold)
            }

            when (activeTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Formula & Controls Card
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = CeoCard,
                                border = BorderStroke(1.dp, CeoBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Curve Formula: multiplier × (level - 1)²", color = CeoGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = draftMultiplier,
                                            onValueChange = { draftMultiplier = it.filter(Char::isDigit).take(7) },
                                            label = { Text("Multiplier") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val mult = draftMultiplier.toLongOrNull()?.coerceAtLeast(1L) ?: DEFAULT_CURVE_MULTIPLIER
                                                draftThresholds = LevelProgressionEngine.generateDefaultThresholds(mult)
                                                validationError = null
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                                        ) {
                                            Text("Apply Curve")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Enable Level-Up Rewards", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text("Optional bonus notes shown on milestone levels", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                        }
                                        Switch(checked = draftRewardsEnabled, onCheckedChange = { draftRewardsEnabled = it })
                                    }

                                    // Real-time Impact Preview
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF1D223B),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Impact Preview (${impactPreview.totalUsersEvaluated} users scanned)", color = CeoCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text(
                                                "↑ ${impactPreview.usersLevelIncreased} upgraded • ↓ ${impactPreview.usersLevelDecreased} lowered • = ${impactPreview.usersUnchanged} unchanged",
                                                color = Color(0xFFE2E8F0),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = changeNote,
                                        onValueChange = { changeNote = it.take(180) },
                                        label = { Text("Release / Audit Note") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    validationError?.let { err ->
                                        Text(err, color = CeoDanger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    Button(
                                        onClick = {
                                            val check = LevelProgressionEngine.validateThresholds(draftThresholds)
                                            if (check.isFailure) {
                                                validationError = check.exceptionOrNull()?.message
                                            } else {
                                                validationError = null
                                                val draft = liveConfig.copy(
                                                    curveMultiplier = draftMultiplier.toLongOrNull()?.coerceAtLeast(1L) ?: DEFAULT_CURVE_MULTIPLIER,
                                                    thresholds = draftThresholds,
                                                    levelRewardsEnabled = draftRewardsEnabled,
                                                    customBadgeUrls = draftCustomUrls
                                                )
                                                vm.publishLevelConfig(draft, changeNote)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoEmerald),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ceo_level_publish_btn")
                                    ) {
                                        Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Publish Level 1–100 Config (New Version)", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Editable 1..100 Threshold Rows
                        items((1..100).toList(), key = { it }) { lvl ->
                            val coinsReq = draftThresholds.getOrElse(lvl - 1) { 0L }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CeoCard,
                                border = BorderStroke(1.dp, CeoBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        CompactLevelBadge(level = lvl, customArtworkUrl = draftCustomUrls[lvl.toString()])
                                        Column {
                                            Text(LevelProgressionEngine.badgeTitleForLevel(lvl), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text("Required: $coinsReq coins", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                        }
                                    }
                                    if (lvl > 1) {
                                        TextButton(onClick = {
                                            editingLevel = lvl
                                            editingThresholdText = coinsReq.toString()
                                        }) {
                                            Text("Edit", color = CeoCyan)
                                        }
                                    } else {
                                        Text("Fixed 0", color = Color(0xFF64748B), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CeoCard,
                                border = BorderStroke(1.dp, CeoBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Upload custom artwork for any Level 1–100 badge via Cloud Storage, then tap Save.",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            val draft = liveConfig.copy(
                                                thresholds = draftThresholds,
                                                customBadgeUrls = draftCustomUrls
                                            )
                                            vm.publishLevelConfig(draft, "Updated custom level badge artwork")
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoEmerald)
                                    ) {
                                        Text("Save")
                                    }
                                }
                            }
                        }
                        items((1..100).toList(), key = { "badge_$it" }) { lvl ->
                            val hasCustom = !draftCustomUrls[lvl.toString()].isNullOrBlank()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CeoCard,
                                border = BorderStroke(1.dp, CeoBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        CompactLevelBadge(level = lvl, customArtworkUrl = draftCustomUrls[lvl.toString()])
                                        Column {
                                            Text(LevelProgressionEngine.badgeTitleForLevel(lvl), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Text(if (hasCustom) "Custom Cloud Artwork" else "Built-in Compact Crest", color = if (hasCustom) CeoEmerald else Color(0xFF94A3B8), fontSize = 11.sp)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (hasCustom) {
                                            TextButton(onClick = { draftCustomUrls = draftCustomUrls - lvl.toString() }) {
                                                Text("Reset", color = CeoDanger, fontSize = 12.sp)
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            badgeUploadTargetLevel = lvl
                                            badgePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }) {
                                            Text("Upload", fontSize = 12.sp, color = CeoGold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (versions.isEmpty()) {
                            item {
                                Text("No archived versions yet. Publish a level update to create version history.", color = Color(0xFF94A3B8), fontSize = 13.sp)
                            }
                        }
                        items(versions, key = { it.id.ifBlank { "v_${it.version}" } }) { ver ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = CeoCard,
                                border = BorderStroke(1.dp, CeoBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("Version v${ver.version} • Mult ${ver.curveMultiplier}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(ver.changeNote.ifBlank { "Published by ${ver.publishedByName}" }, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                                        Text("L100 = ${ver.thresholds.lastOrNull() ?: 0L} coins", color = CeoGold, fontSize = 11.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { vm.rollbackLevelConfig(ver) },
                                        modifier = Modifier.testTag("ceo_level_rollback_${ver.version}")
                                    ) {
                                        Text("Rollback", color = CeoCyan)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingLevel?.let { lvl ->
        AlertDialog(
            onDismissRequest = { editingLevel = null },
            title = { Text("Edit Level $lvl Threshold") },
            text = {
                OutlinedTextField(
                    value = editingThresholdText,
                    onValueChange = { editingThresholdText = it.filter(Char::isDigit).take(12) },
                    label = { Text("Required cumulative gifted coins") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val value = editingThresholdText.toLongOrNull()
                    if (value != null) {
                        val copy = draftThresholds.toMutableList()
                        copy[lvl - 1] = value
                        draftThresholds = copy
                    }
                    editingLevel = null
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { editingLevel = null }) { Text("Cancel") } }
        )
    }

    if (showExportDialog) {
        val json = remember(draftThresholds, draftMultiplier, draftRewardsEnabled, draftCustomUrls) {
            LevelProgressionEngine.exportConfigJson(
                liveConfig.copy(
                    curveMultiplier = draftMultiplier.toLongOrNull()?.coerceAtLeast(1L) ?: DEFAULT_CURVE_MULTIPLIER,
                    thresholds = draftThresholds,
                    levelRewardsEnabled = draftRewardsEnabled,
                    customBadgeUrls = draftCustomUrls
                )
            )
        }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export Level 1–100 JSON") },
            text = {
                OutlinedTextField(
                    value = json,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.height(260.dp)
                )
            },
            confirmButton = { Button(onClick = { showExportDialog = false }) { Text("Done") } }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Level 1–100 JSON") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste exported LevelConfig JSON") },
                    modifier = Modifier.height(220.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    LevelProgressionEngine.importConfigJson(importJsonText)
                        .onSuccess { parsed ->
                            draftThresholds = parsed.thresholds
                            draftMultiplier = parsed.curveMultiplier.toString()
                            draftRewardsEnabled = parsed.levelRewardsEnabled
                            draftCustomUrls = parsed.customBadgeUrls
                            validationError = null
                            showImportDialog = false
                        }
                        .onFailure { err ->
                            validationError = err.message
                            showImportDialog = false
                        }
                }) { Text("Load Draft") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancel") } }
        )
    }
}

/**
 * CEO Super Admin — Separate Paid VIP 1–10 Catalog & Member Grant/Revoke Manager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoVipManagerScreen(
    vm: EnterpriseViewModel,
    onBack: () -> Unit
) {
    val vipConfig by vm.vipConfig.collectAsState()
    val allUsers by vm.allUsers.collectAsState()
    val allMemberships by vm.allVipMemberships.collectAsState()

    var draftTiers by remember(vipConfig) { mutableStateOf(vipConfig.tiers.sortedBy { it.tier }) }
    var editingTier by remember { mutableStateOf<VipTierConfig?>(null) }
    var grantTargetUser by remember { mutableStateOf<UserProfile?>(null) }
    var grantTier by remember { mutableStateOf("3") }
    var grantDays by remember { mutableStateOf("30") }
    var searchUser by remember { mutableStateOf("") }

    Scaffold(
        containerColor = CeoBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CeoCard, titleContentColor = Color.White),
                title = {
                    Column {
                        Text("CEO VIP 1–10 Manager", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Paid VIP Membership • Separate from Level 1–100", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_vip_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    TextButton(
                        onClick = { vm.saveVipConfig(vipConfig.copy(tiers = draftTiers)) },
                        modifier = Modifier.testTag("ceo_vip_save_btn")
                    ) {
                        Text("Save Plans", color = CeoEmerald, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("VIP 1–10 Pricing & Plans (${allMemberships.count { it.tier > 0 }} active members)", color = CeoGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            items(draftTiers, key = { it.tier }) { tier ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CeoCard,
                    border = BorderStroke(1.dp, CeoBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompactVipTierBadge(vipTier = tier.tier, active = tier.enabled)
                                Text(tier.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text(
                                "${tier.priceCoins} Coins • ${tier.durationDays} days • ${if (tier.enabled) "Active" else "Disabled"}",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = { editingTier = tier }) {
                            Text("Edit", color = CeoCyan)
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = CeoBorder, modifier = Modifier.padding(vertical = 4.dp))
                Text("Grant / Revoke User VIP", color = CeoGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchUser,
                    onValueChange = { searchUser = it },
                    label = { Text("Search user by name or Lala ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val filteredUsers = allUsers.filter { u ->
                searchUser.isBlank() ||
                    u.displayName.contains(searchUser, ignoreCase = true) ||
                    u.lalaId.contains(searchUser, ignoreCase = true)
            }.take(25)

            items(filteredUsers, key = { it.userId }) { user ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CeoCard,
                    border = BorderStroke(1.dp, CeoBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${user.displayName} (ID ${user.lalaId})", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                "User Lv.${user.userLevel} • VIP ${user.vipTier}",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                        OutlinedButton(onClick = {
                            grantTargetUser = user
                            grantTier = user.vipTier.coerceAtLeast(1).toString()
                            grantDays = "30"
                        }) {
                            Text("Manage VIP", color = CeoGold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    editingTier?.let { t ->
        var priceTxt by remember(t) { mutableStateOf(t.priceCoins.toString()) }
        var daysTxt by remember(t) { mutableStateOf(t.durationDays.toString()) }
        var enabledVal by remember(t) { mutableStateOf(t.enabled) }
        AlertDialog(
            onDismissRequest = { editingTier = null },
            title = { Text("Edit ${t.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceTxt,
                        onValueChange = { priceTxt = it.filter(Char::isDigit).take(9) },
                        label = { Text("Price (Coins)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = daysTxt,
                        onValueChange = { daysTxt = it.filter(Char::isDigit).take(4) },
                        label = { Text("Duration (Days)") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Enabled for purchase")
                        Switch(checked = enabledVal, onCheckedChange = { enabledVal = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = t.copy(
                        priceCoins = priceTxt.toIntOrNull()?.coerceAtLeast(100) ?: t.priceCoins,
                        durationDays = daysTxt.toIntOrNull()?.coerceIn(1, 3650) ?: t.durationDays,
                        enabled = enabledVal
                    )
                    draftTiers = draftTiers.map { if (it.tier == updated.tier) updated else it }
                    editingTier = null
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { editingTier = null }) { Text("Cancel") } }
        )
    }

    grantTargetUser?.let { target ->
        AlertDialog(
            onDismissRequest = { grantTargetUser = null },
            title = { Text("VIP for ${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = grantTier,
                        onValueChange = { grantTier = it.filter(Char::isDigit).take(2) },
                        label = { Text("VIP Tier (0 = Revoke, 1–10 = Grant)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = grantDays,
                        onValueChange = { grantDays = it.filter(Char::isDigit).take(4) },
                        label = { Text("Duration (Days)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val tierVal = grantTier.toIntOrNull()?.coerceIn(0, 10) ?: 0
                    val daysVal = grantDays.toIntOrNull()?.coerceIn(1, 3650) ?: 30
                    vm.ceoGrantOrRevokeVip(target, tierVal, daysVal, "CEO Super Admin VIP update")
                    grantTargetUser = null
                }) { Text("Save VIP") }
            },
            dismissButton = { TextButton(onClick = { grantTargetUser = null }) { Text("Cancel") } }
        )
    }
}

/**
 * CEO Super Admin — Real-time Global Live Room & Single-Seat Exclusivity Monitor.
 * Shows every active room and every occupied seat lock (`activeSeatLocks/{uid}`) with 1-tap Force Release & Force End Room.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoSeatMonitoringScreen(
    vm: EnterpriseViewModel,
    onBack: () -> Unit
) {
    val activeLocks by vm.allActiveSeatLocks.collectAsState()
    val allRooms by vm.allLiveRooms.collectAsState()
    val liveRooms = remember(allRooms) { allRooms.filter { it.status == "live" } }
    var endingRoom by remember { mutableStateOf<LiveRoom?>(null) }
    var endReason by remember { mutableStateOf("Policy violation / Admin moderation") }

    Scaffold(
        containerColor = CeoBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CeoCard, titleContentColor = Color.White),
                title = {
                    Column {
                        Text("Live & Seat Monitoring", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${liveRooms.size} Live Rooms • ${activeLocks.size} Active Seat Locks",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_seat_monitor_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Global Single-Seat Locks (ONE USER = ONE SEAT)", color = CeoCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            if (activeLocks.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(12.dp), color = CeoCard, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No occupied seats right now. When hosts or guests take a mic seat, their atomic lock appears here live.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(activeLocks, key = { it.userId.ifBlank { it.id } }) { lock ->
                    val leaseLeftSec = ((lock.leaseExpiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CeoCard,
                        border = BorderStroke(1.dp, if (lock.backgrounded) CeoGold else CeoBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ceo_seat_lock_card_${lock.userId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "${lock.userName} • Seat #${lock.seatNumber}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "Room: ${lock.roomTitle.ifBlank { lock.roomId }}",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${if (lock.backgrounded) "Minimized/BG" else "Foreground"} • Lease ${leaseLeftSec}s left • Session ${lock.sessionId.take(10)}",
                                    color = if (lock.backgrounded) CeoGold else CeoEmerald,
                                    fontSize = 10.sp
                                )
                            }
                            OutlinedButton(
                                onClick = { vm.ceoForceReleaseSeat(lock) },
                                border = BorderStroke(1.dp, CeoDanger),
                                modifier = Modifier.testTag("ceo_force_release_${lock.userId}")
                            ) {
                                Text("Release", color = CeoDanger, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = CeoBorder, modifier = Modifier.padding(vertical = 4.dp))
                Text("Active Live & Party Rooms (${liveRooms.size})", color = CeoGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            items(liveRooms, key = { it.id }) { room ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CeoCard,
                    border = BorderStroke(1.dp, CeoBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(room.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Host: ${room.hostName} • ${room.roomType} • ${room.viewerCount} viewers", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        Button(
                            onClick = { endingRoom = room },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoDanger),
                            modifier = Modifier.testTag("ceo_force_end_room_${room.id}")
                        ) {
                            Text("End Room", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    endingRoom?.let { room ->
        AlertDialog(
            onDismissRequest = { endingRoom = null },
            title = { Text("Force End \"${room.title}\"?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This will immediately end the broadcast and release all occupied seats & locks in this room.")
                    OutlinedTextField(
                        value = endReason,
                        onValueChange = { endReason = it.take(120) },
                        label = { Text("Moderation reason (audit logged)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.ceoForceEndRoomWithReason(room, endReason)
                        endingRoom = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CeoDanger)
                ) { Text("Force End & Release Seats") }
            },
            dismissButton = { TextButton(onClick = { endingRoom = null }) { Text("Cancel") } }
        )
    }
}

package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import com.example.viewmodel.SocialEconomyViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoGiftAndEconomyScreen(
    isCeo: Boolean,
    appSettings: AppSettings,
    socialVm: SocialEconomyViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val giftCatalog by socialVm.giftCatalog.collectAsState()
    val finance by socialVm.platformFinance.collectAsState()
    val commissions by socialVm.agencyCommissions.collectAsState()
    val agencyRequests by socialVm.agencyJoinRequests.collectAsState()

    var tab by remember { mutableIntStateOf(0) } // 0=Gift Manager, 1=Platform Finance & Commissions, 2=Agency Join Queue
    var editingGift by remember { mutableStateOf<GiftCenterItem?>(null) }
    var showCreateGift by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("CEO Gift Center & Economy", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Split ${appSettings.receiverRewardPercent}% / ${appSettings.platformSharePercent}% • Agency ${appSettings.defaultAgencyCommission}%",
                            color = ChampagneGold,
                            fontSize = 12.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_economy_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OnDarkPrimary)
                    }
                },
                actions = {
                    if (isCeo && tab == 0) {
                        IconButton(onClick = { showCreateGift = true }, modifier = Modifier.testTag("ceo_add_gift_btn")) {
                            Icon(Icons.Default.Add, contentDescription = "Add Gift", tint = ChampagneGold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepVioletSurface)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab, containerColor = DeepVioletSurface, contentColor = ChampagneGold) {
                listOf("Gift Catalog (${giftCatalog.size})", "Revenue & 4% Comm", "Agency Requests (${agencyRequests.count { it.status == "pending" }})").forEachIndexed { idx, label ->
                    Tab(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        text = {
                            Text(
                                label,
                                color = if (tab == idx) ChampagneGold else OnDarkSecondary,
                                fontWeight = if (tab == idx) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        }
                    )
                }
            }

            when (tab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(giftCatalog, key = { it.id }) { gift ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = VelvetCardDark,
                                border = BorderStroke(1.dp, if (gift.enabled) VelvetOutlineDark else RoseSpark.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(gift.emoji, fontSize = 28.sp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(gift.name, color = OnDarkPrimary, fontWeight = FontWeight.Bold)
                                        Text("${gift.category} • ${gift.coinCost} Coins", color = ChampagneGold, fontSize = 12.sp)
                                    }
                                    if (isCeo) {
                                        TextButton(onClick = { editingGift = gift }) {
                                            Text("Edit", color = SkyCyan)
                                        }
                                        Switch(
                                            checked = gift.enabled,
                                            onCheckedChange = { checked ->
                                                socialVm.ceoSaveGift(
                                                    gift.id, gift.name, gift.category, gift.coinCost,
                                                    gift.emoji, gift.effectLabel ?: "", checked
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = VelvetCardDark,
                                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Platform Revenue & Economy Wallet", color = ChampagneGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("Total Gift Coins Volume: ${finance.totalCoinsSpent}", color = OnDarkPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("Receiver Rewards Distributed (${appSettings.receiverRewardPercent}%): ${finance.totalReceiverRewards} pts", color = EmeraldLive, fontSize = 13.sp)
                                    Text("Platform Share Revenue (${appSettings.platformSharePercent}%): ${finance.totalPlatformRevenue} coins", color = SkyCyan, fontSize = 13.sp)
                                    Text("Separate Agency Commissions Paid: ${finance.totalAgencyCommissions} pts", color = NeonOrchid, fontSize = 13.sp)
                                    Text("Total Gifts Transacted: ${finance.totalGiftCount}", color = OnDarkMuted, fontSize = 12.sp)
                                }
                            }
                        }
                        item {
                            Text("Agency Commission Ledger (${commissions.size})", color = OnDarkPrimary, fontWeight = FontWeight.Bold)
                        }
                        items(commissions.take(30), key = { it.id }) { rec ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = VelvetCardDark,
                                border = BorderStroke(1.dp, VelvetOutlineDark)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${rec.agencyName} • Host ${rec.hostName}", color = OnDarkPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("Gift ${rec.giftCoinsSpent} coins • Rate ${rec.commissionRate}% • Tx ${rec.giftTxId.take(10)}", color = OnDarkMuted, fontSize = 11.sp)
                                    }
                                    Text("+${rec.commissionPoints} pts", color = EmeraldLive, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(agencyRequests, key = { it.id }) { req ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = VelvetCardDark,
                                border = BorderStroke(1.dp, VelvetOutlineDark)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${req.userName} (${req.userLalaId}) → ${req.targetAgencyName}", color = OnDarkPrimary, fontWeight = FontWeight.Bold)
                                    Text("Type: ${req.requestType.uppercase()} • Code: ${req.targetAgencyCode} • Status: ${req.status.uppercase()}", color = OnDarkSecondary, fontSize = 12.sp)
                                    if (req.status == "pending") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { socialVm.reviewAgencyRequest(req, true) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MidnightObsidian),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Approve", fontWeight = FontWeight.Bold) }
                                            OutlinedButton(
                                                onClick = { socialVm.reviewAgencyRequest(req, false) },
                                                border = BorderStroke(1.dp, RoseSpark),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Reject", color = RoseSpark) }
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

    if (showCreateGift || editingGift != null) {
        val current = editingGift
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var category by remember(current) { mutableStateOf(current?.category ?: SocialEconomyCatalogs.giftCategories.first()) }
        var cost by remember(current) { mutableStateOf((current?.coinCost ?: 1000).toString()) }
        var emoji by remember(current) { mutableStateOf(current?.emoji ?: "🎁") }
        var effect by remember(current) { mutableStateOf(current?.effectLabel ?: "Luxury Sparkle") }
        var enabled by remember(current) { mutableStateOf(current?.enabled ?: true) }

        AlertDialog(
            onDismissRequest = {
                showCreateGift = false
                editingGift = null
            },
            containerColor = DeepVioletSurface,
            titleContentColor = OnDarkPrimary,
            textContentColor = OnDarkSecondary,
            title = { Text(if (current == null) "Upload New Gift" else "Edit Gift", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Gift Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = it.filter { c -> c.isDigit() } },
                        label = { Text("Coin Price") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = emoji,
                            onValueChange = { emoji = it },
                            label = { Text("Icon/Emoji") },
                            singleLine = true,
                            modifier = Modifier.width(100.dp)
                        )
                        OutlinedTextField(
                            value = effect,
                            onValueChange = { effect = it },
                            label = { Text("Effect Label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SocialEconomyCatalogs.giftCategories) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            socialVm.ceoSaveGift(
                                current?.id,
                                name,
                                category,
                                cost.toIntOrNull()?.coerceAtLeast(1) ?: 100,
                                emoji,
                                effect,
                                enabled
                            )
                            showCreateGift = false
                            editingGift = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = MidnightObsidian)
                ) { Text("Save Gift", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateGift = false
                    editingGift = null
                }) { Text("Cancel", color = OnDarkSecondary) }
            }
        )
    }
}

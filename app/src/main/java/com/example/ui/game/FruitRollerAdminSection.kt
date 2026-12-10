package com.example.ui.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.game.FruitEconomyMode
import com.example.data.game.FruitRollerConfig
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitSlotConfig
import com.example.ui.screens.AdminBorder
import com.example.ui.screens.AdminCardBg
import com.example.ui.screens.AdminCrimson
import com.example.ui.screens.AdminEmerald
import com.example.ui.screens.AdminGold
import com.example.ui.screens.AdminMuted
import com.example.ui.screens.AdminPurple
import com.example.viewmodel.FruitRollerViewModel

/**
 * In-APK CEO / Authorized Admin panel tab for FRUIT ROLLER.
 * Allows live adjustment of game switches, staging test mode, min/max bets, chips,
 * round timer, per-fruit multipliers/percentages/probabilities/limits, and displays live stats & audit logs.
 * Strict fairness policy: NO controls exist to force wins/losses or alter running rounds.
 */
@Composable
fun FruitRollerAdminSection(
    fruitRollerVm: FruitRollerViewModel,
    actorUid: String,
    actorName: String
) {
    val uiState by fruitRollerVm.uiState.collectAsStateWithLifecycle()
    val liveConfig = uiState.config

    var enabled by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.enabled) }
    var bettingEnabled by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.bettingEnabled) }
    var maintenanceMode by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.maintenanceMode) }
    var stagingTestMode by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.stagingTestMode) }
    var minBetText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.minBet.toString()) }
    var maxBetText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.maxBet.toString()) }
    var chipsText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.availableChips.joinToString(",")) }
    var roundDurationText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.roundDurationSeconds.toString()) }
    var maxPayoutText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.maxPayoutPerRound.toString()) }
    var dailyLimitText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.dailyUserBetLimit.toString()) }
    var bigLuckWeightText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.bigLuckWeight.toString()) }
    var superLuckWeightText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.superLuckWeight.toString()) }
    var economyMode by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.parsedEconomyMode) }
    var targetWinRate by remember(liveConfig.configVersion) { mutableFloatStateOf(liveConfig.targetWinRatePercent.toFloat().coerceIn(15f, 80f)) }
    var smallBetThresholdText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.smallBetThreshold.toString()) }
    var midBetThresholdText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.midBetThreshold.toString()) }
    var smallBetCapText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.smallBetPayoutCap.toString()) }
    var midBetCapText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.midBetPayoutCap.toString()) }
    var highBetCapText by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.highBetPayoutCap.toString()) }
    var highBetRiskControl by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.highBetRiskControlEnabled) }
    var editableFruits by remember(liveConfig.configVersion) { mutableStateOf(liveConfig.fruits) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val totalRecentBets = remember(uiState.recentRounds) { uiState.recentRounds.sumOf { it.totalTableBetCoins } }
    val totalLeaderboardRewards = remember(uiState.leaderboard) { uiState.leaderboard.sumOf { it.totalWonCoins } }

    LaunchedEffect(saveFeedback) {
        if (saveFeedback != null) {
            kotlinx.coroutines.delay(3500L)
            saveFeedback = null
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = AdminGold,
        unfocusedBorderColor = AdminBorder,
        focusedLabelColor = AdminGold,
        unfocusedLabelColor = AdminMuted
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_fruit_roller_section"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Fairness Compliance Banner
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AdminEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AdminEmerald)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Fairness Lock Active (v${liveConfig.configVersion})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            "Provably auditable SHA-256 round engine. Config changes apply to upcoming rounds only; no hidden win/loss rigging controls exist.",
                            color = AdminMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Live KPI Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminStatPill("Active Players", "${uiState.activePlayersCount}", AdminGold, Modifier.weight(1f))
                AdminStatPill("Recent Bets", FruitRollerEngine.formatCompactCoins(totalRecentBets), Color(0xFF38BDF8), Modifier.weight(1f))
                AdminStatPill("Total Rewards", FruitRollerEngine.formatCompactCoins(totalLeaderboardRewards), AdminEmerald, Modifier.weight(1f))
            }
        }

        // Game Mode & Lifecycle Switches
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Game Status & Controls", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    AdminSwitchRow("Enable Fruit Roller Game", enabled) { enabled = it }
                    AdminSwitchRow("Enable Live Betting", bettingEnabled) { bettingEnabled = it }
                    AdminSwitchRow("Maintenance Mode", maintenanceMode) { maintenanceMode = it }
                    AdminSwitchRow("Staging Test Coins Mode (Safe QA)", stagingTestMode) { stagingTestMode = it }
                }
            }
        }

        // Economy Win Rate % / House Loss Rate % & Small / Mid / High Bet-Tier Controls
        item {
            val winPctRounded = kotlin.math.round(targetWinRate).toInt()
            val lossPctRounded = (100 - winPctRounded).coerceIn(20, 85)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AdminCardBg,
                border = BorderStroke(1.2.dp, AdminGold.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Economy Control: Win % / Loss % & Bet Tiers", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text(
                        "Transparently tunes fruit probability weights, BIG/SUPER LUCK frequency, and Small/Mid/High bet payout caps across upcoming rounds.",
                        color = AdminMuted,
                        fontSize = 11.sp
                    )

                    // Economy Preset Selector Grid (2x2)
                    val modes = FruitEconomyMode.entries
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        modes.chunked(2).forEach { rowModes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowModes.forEach { mode ->
                                    val selected = economyMode == mode
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                economyMode = mode
                                                val presetWin = when (mode) {
                                                    FruitEconomyMode.BALANCED -> 45.0
                                                    FruitEconomyMode.MID_TIER_FOCUS -> 48.0
                                                    FruitEconomyMode.HIGH_HOUSE_RESERVE -> 30.0
                                                    FruitEconomyMode.PROMO_BOOST -> 60.0
                                                }
                                                targetWinRate = presetWin.toFloat()
                                                val applied = FruitRollerEngine.applyEconomyProfile(
                                                    config = liveConfig.copy(fruits = editableFruits),
                                                    mode = mode,
                                                    targetWinRatePercent = presetWin
                                                )
                                                editableFruits = applied.fruits
                                                bigLuckWeightText = applied.bigLuckWeight.toString()
                                                superLuckWeightText = applied.superLuckWeight.toString()
                                                smallBetCapText = applied.smallBetPayoutCap.toString()
                                                midBetCapText = applied.midBetPayoutCap.toString()
                                                highBetCapText = applied.highBetPayoutCap.toString()
                                            }
                                            .testTag("admin_economy_preset_${mode.name.lowercase()}"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) AdminPurple.copy(alpha = 0.35f) else Color(0xFF14111E),
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) AdminGold else AdminBorder
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                                            Text(
                                                text = mode.label,
                                                color = if (selected) AdminGold else Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = mode.subtitle,
                                                color = AdminMuted,
                                                fontSize = 9.5.sp,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Target Win Rate % vs House Loss Rate % Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Win Rate: $winPctRounded%", color = AdminEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                        Text("House Margin / Loss: $lossPctRounded%", color = AdminCrimson, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                    }
                    Slider(
                        value = targetWinRate,
                        onValueChange = { next ->
                            targetWinRate = next
                            val applied = FruitRollerEngine.applyEconomyProfile(
                                config = liveConfig.copy(fruits = editableFruits),
                                mode = economyMode,
                                targetWinRatePercent = next.toDouble()
                            )
                            editableFruits = applied.fruits
                            bigLuckWeightText = applied.bigLuckWeight.toString()
                            superLuckWeightText = applied.superLuckWeight.toString()
                        },
                        valueRange = 15f..80f,
                        colors = SliderDefaults.colors(
                            thumbColor = AdminGold,
                            activeTrackColor = AdminEmerald,
                            inactiveTrackColor = AdminCrimson.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag("admin_win_rate_slider")
                    )

                    HorizontalDivider(color = AdminBorder)
                    AdminSwitchRow("Small / Mid / High Bet-Tier Payout Caps", highBetRiskControl) { highBetRiskControl = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = smallBetThresholdText,
                            onValueChange = { smallBetThresholdText = it.filter(Char::isDigit) },
                            label = { Text("Small Bet <=") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = midBetThresholdText,
                            onValueChange = { midBetThresholdText = it.filter(Char::isDigit) },
                            label = { Text("Mid Bet <=") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = smallBetCapText,
                            onValueChange = { smallBetCapText = it.filter(Char::isDigit) },
                            label = { Text("Small Cap") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = midBetCapText,
                            onValueChange = { midBetCapText = it.filter(Char::isDigit) },
                            label = { Text("Mid Cap") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = highBetCapText,
                            onValueChange = { highBetCapText = it.filter(Char::isDigit) },
                            label = { Text("High Cap") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Betting Limits, Chips & Timer
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Betting Rules, Chips & Round Timing", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minBetText,
                            onValueChange = { minBetText = it.filter(Char::isDigit) },
                            label = { Text("Min Bet") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxBetText,
                            onValueChange = { maxBetText = it.filter(Char::isDigit) },
                            label = { Text("Max Bet") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = chipsText,
                        onValueChange = { chipsText = it },
                        label = { Text("Available Chips (comma-separated)") },
                        colors = fieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = roundDurationText,
                            onValueChange = { roundDurationText = it.filter(Char::isDigit) },
                            label = { Text("Bet Timer (sec)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxPayoutText,
                            onValueChange = { maxPayoutText = it.filter(Char::isDigit) },
                            label = { Text("Max Payout/Rnd") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dailyLimitText,
                            onValueChange = { dailyLimitText = it.filter(Char::isDigit) },
                            label = { Text("Daily Bet Limit") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = bigLuckWeightText,
                            onValueChange = { bigLuckWeightText = it },
                            label = { Text("BIG LUCK Wt") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = superLuckWeightText,
                            onValueChange = { superLuckWeightText = it },
                            label = { Text("SUPER Wt") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        }

        // Editable 8 Fruits (Name, Multiplier, Probability Weight, Area Limit)
        item {
            Text("8 Fruit Areas (Multipliers, Probabilities & Limits)", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        itemsIndexed(editableFruits) { idx, slot ->
            val preview = FruitRollerEngine.calculatePayoutBreakdown(
                100L,
                slot,
                liveConfig.copy(fruits = editableFruits)
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${slot.emoji} ${slot.name} (${slot.id})",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Win ${FruitRollerEngine.formatDecimal(preview.winProbabilityPercent)}% • 100 -> ${preview.totalReturnCoins} (+${preview.netProfitCoins})",
                            color = AdminEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = slot.name,
                            onValueChange = { v ->
                                editableFruits = editableFruits.toMutableList().also { it[idx] = slot.copy(name = v) }
                            },
                            label = { Text("Name") },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = FruitRollerEngine.formatDecimal(slot.payoutMultiplier),
                            onValueChange = { v ->
                                v.toDoubleOrNull()?.let { mult ->
                                    editableFruits = editableFruits.toMutableList().also {
                                        it[idx] = slot.copy(payoutMultiplier = mult.coerceAtLeast(1.0), returnRatePercent = mult * 100.0)
                                    }
                                }
                            },
                            label = { Text("Mult (x)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = FruitRollerEngine.formatDecimal(slot.winProbabilityWeight),
                            onValueChange = { v ->
                                v.toDoubleOrNull()?.let { wt ->
                                    editableFruits = editableFruits.toMutableList().also {
                                        it[idx] = slot.copy(winProbabilityWeight = wt.coerceAtLeast(0.0))
                                    }
                                }
                            },
                            label = { Text("Weight") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        }

        // Save Action
        item {
            if (saveFeedback != null) {
                Text(
                    text = saveFeedback.orEmpty(),
                    color = if (saveFeedback!!.startsWith("Saved")) AdminEmerald else AdminCrimson,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Button(
                onClick = {
                    val chips = chipsText.split(",")
                        .mapNotNull { it.trim().toLongOrNull() }
                        .filter { it > 0L }
                        .ifEmpty { listOf(100L, 1_000L, 5_000L, 10_000L, 100_000L) }
                    val updated = liveConfig.copy(
                        enabled = enabled,
                        bettingEnabled = bettingEnabled,
                        maintenanceMode = maintenanceMode,
                        stagingTestMode = stagingTestMode,
                        minBet = minBetText.toLongOrNull() ?: liveConfig.minBet,
                        maxBet = maxBetText.toLongOrNull() ?: liveConfig.maxBet,
                        availableChips = chips,
                        roundDurationSeconds = roundDurationText.toIntOrNull()?.coerceIn(10, 60) ?: 15,
                        maxPayoutPerRound = maxPayoutText.toLongOrNull() ?: liveConfig.maxPayoutPerRound,
                        dailyUserBetLimit = dailyLimitText.toLongOrNull() ?: liveConfig.dailyUserBetLimit,
                        bigLuckWeight = bigLuckWeightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: liveConfig.bigLuckWeight,
                        superLuckWeight = superLuckWeightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: liveConfig.superLuckWeight,
                        economyMode = economyMode.name,
                        targetWinRatePercent = targetWinRate.toDouble().coerceIn(15.0, 80.0),
                        smallBetThreshold = smallBetThresholdText.toLongOrNull()?.coerceAtLeast(100L) ?: liveConfig.smallBetThreshold,
                        midBetThreshold = midBetThresholdText.toLongOrNull()?.coerceAtLeast(500L) ?: liveConfig.midBetThreshold,
                        smallBetPayoutCap = smallBetCapText.toLongOrNull()?.coerceAtLeast(1_000L) ?: liveConfig.smallBetPayoutCap,
                        midBetPayoutCap = midBetCapText.toLongOrNull()?.coerceAtLeast(10_000L) ?: liveConfig.midBetPayoutCap,
                        highBetPayoutCap = highBetCapText.toLongOrNull()?.coerceAtLeast(50_000L) ?: liveConfig.highBetPayoutCap,
                        highBetRiskControlEnabled = highBetRiskControl,
                        fruits = editableFruits
                    )
                    saving = true
                    fruitRollerVm.saveAdminConfig(
                        actorUid = actorUid,
                        actorName = actorName,
                        newConfig = updated,
                        summary = "Published Fruit Roller (${economyMode.label}, Win ${kotlin.math.round(targetWinRate).toInt()}%, timer=${updated.roundDurationSeconds}s)"
                    ) { res ->
                        saving = false
                        saveFeedback = if (res.isSuccess) {
                            "Saved! Live across all devices (v${res.getOrNull()?.configVersion})."
                        } else {
                            "Failed: ${res.exceptionOrNull()?.message}"
                        }
                    }
                },
                enabled = !saving,
                colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_fruit_roller_save_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (saving) "Saving..." else "Publish Fruit Roller Configuration", color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Recent Audit Logs
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Admin Audit Trail", color = AdminGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    HorizontalDivider(color = AdminBorder)
                    if (uiState.auditLogs.isEmpty()) {
                        Text("No configuration changes recorded yet.", color = AdminMuted, fontSize = 11.sp)
                    } else {
                        uiState.auditLogs.take(8).forEach { log ->
                            Text(
                                text = "v${log.configVersion} • ${log.actorName}: ${log.summary}",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = AdminMuted, fontSize = 10.sp)
            Text(value, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun AdminSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

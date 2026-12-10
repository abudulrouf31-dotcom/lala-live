package com.example.ui.agent

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import com.example.data.AgentProfile
import com.example.data.PublicProfile
import com.example.data.WalletTransaction
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgentCommissionLedgerEntry
import com.example.data.agent.SubAgentVerificationCodeRecord
import com.example.data.policy.ExchangeTransactionRecord
import com.example.data.policy.HostViolationRecord
import com.example.data.policy.PlatformPolicyConfig
import com.example.data.policy.PlatformPolicyEngine
import kotlinx.coroutines.delay

/**
 * Screenshot 9: "My Income" — Agency Wallet & Coin Exchange Screen.
 * Supports exchanging Gems to User Wallet OR Agent Wallet (Tradable Coins),
 * displays 3-column balance strip, live conversion preview, Exchange Rules table,
 * and clickable "View Coin Details" & "View Exchange History" tabs.
 */
@Composable
fun AgencyWalletExchangeScreen(
    availableGems: Long,
    userWalletCoins: Long,
    agentWalletCoins: Long,
    policy: PlatformPolicyConfig,
    exchangeHistory: List<ExchangeTransactionRecord>,
    walletTransactions: List<WalletTransaction>,
    onExecuteExchange: (gemsAmount: Long, targetWalletType: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var targetWallet by remember { mutableStateOf("agent_tradable_coins") } // user_coins | agent_tradable_coins
    var gemsInput by remember { mutableStateOf("") }
    var activeHistoryModal by remember { mutableStateOf<String?>(null) } // "coin_details" | "exchange_history"

    val parsedGems = gemsInput.toLongOrNull() ?: 0L
    val mappedBackendTarget = if (targetWallet == "user_coins") "user_coins" else "agency_tradable_coins"
    val quoteResult = remember(parsedGems, availableGems, mappedBackendTarget, policy) {
        if (parsedGems <= 0L) null
        else PlatformPolicyEngine.computeTieredGemToCoinExchange(
            gemsToExchange = parsedGems,
            availableGems = availableGems,
            targetWalletType = mappedBackendTarget,
            config = policy
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AcCanvasBg)
            .navigationBarsPadding()
    ) {
        Surface(color = Color.White, shadowElevation = 1.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).testTag("my_income_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AcInkDark)
                }
                Text(
                    text = "My Income",
                    color = AcInkDark,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Exchange To Selector (Screenshot 9 purple-bordered cards)
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Exchange to", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExchangeTargetCard(
                                title = "User wallet",
                                subtitle = "Spend on gifts & store",
                                selected = targetWallet == "user_coins",
                                onClick = { targetWallet = "user_coins" },
                                modifier = Modifier.weight(1f).testTag("exchange_target_user")
                            )
                            ExchangeTargetCard(
                                title = "Agent wallet",
                                subtitle = "Tradable agency coins",
                                selected = targetWallet == "agent_tradable_coins",
                                onClick = { targetWallet = "agent_tradable_coins" },
                                modifier = Modifier.weight(1f).testTag("exchange_target_agent")
                            )
                        }

                        // 3-Column "Your balance" strip
                        Text("Your balance", color = AcInkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFF7F6FC))
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            BalanceMiniCol("Gems", acFmt(availableGems), AcGemPink, Modifier.weight(1f))
                            BalanceMiniCol("User wallet", acFmt(userWalletCoins), AcCoinGold, Modifier.weight(1f))
                            BalanceMiniCol("Agent wallet", acFmt(agentWalletCoins), AcPurpleDeep, Modifier.weight(1f))
                        }

                        // Amount input + "All"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = gemsInput,
                                onValueChange = { s -> gemsInput = s.filter { it.isDigit() } },
                                placeholder = { Text("Please enter gems amount", color = AcInkMuted, fontSize = 13.5.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFFF6F5FA),
                                    unfocusedContainerColor = Color(0xFFF6F5FA),
                                    focusedBorderColor = AcPurplePrimary,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier.weight(1f).testTag("exchange_gems_input")
                            )
                            OutlinedButton(
                                onClick = { gemsInput = availableGems.toString() },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, AcPurplePrimary),
                                modifier = Modifier.height(52.dp).testTag("exchange_all_btn")
                            ) {
                                Text("All", color = AcPurplePrimary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Live conversion preview
                        quoteResult?.onSuccess { q ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AcGoldCreamBg,
                                border = BorderStroke(1.dp, AcGoldCreamBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Exchange ratio", color = AcInkMuted, fontSize = 12.sp)
                                        Text("1 : ${q.appliedMultiplier}", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("You will receive", color = AcInkMuted, fontSize = 12.sp)
                                        Text("${acFmt(q.coinsOutput)} Coins", color = AcEmerald, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Destination", color = AcInkMuted, fontSize = 12.sp)
                                        Text(
                                            if (targetWallet == "user_coins") "User Wallet" else "Agent Wallet (Tradable)",
                                            color = AcPurpleDeep,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp
                                        )
                                    }
                                }
                            }
                        }?.onFailure { err ->
                            Text(err.message ?: "Invalid amount", color = AcPinkNoticeText, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                if (parsedGems > 0L) {
                                    onExecuteExchange(parsedGems, mappedBackendTarget)
                                    gemsInput = ""
                                }
                            },
                            enabled = quoteResult?.isSuccess == true,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_exchange_btn")
                        ) {
                            Text("Confirm to exchange", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { activeHistoryModal = "coin_details" }, modifier = Modifier.testTag("view_coin_details_btn")) {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("View Coin Details", color = AcPurplePrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            }
                            TextButton(onClick = { activeHistoryModal = "exchange_history" }, modifier = Modifier.testTag("view_exchange_history_btn")) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("View Exchange History", color = AcPurplePrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }

            // Exchange Rules Table (Screenshot 9)
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Exchange rules", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF6F5FA))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tier", color = AcInkMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("Min Gems", color = AcInkMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("Ratio", color = AcInkMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                        }
                        policy.exchangePolicy.tiers.filter { it.enabled }.forEach { tier ->
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tier.label, color = AcInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(acFmt(tier.minGems), color = AcInkMuted, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                                Text("1 : ${tier.coinMultiplier}", color = AcPurpleDeep, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                            }
                            HorizontalDivider(color = Color(0xFFF4F2F9))
                        }
                    }
                }
            }
        }
    }

    if (activeHistoryModal != null) {
        Dialog(onDismissRequest = { activeHistoryModal = null }) {
            Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (activeHistoryModal == "coin_details") "Coin Wallet Details" else "Exchange History",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = AcInkDark
                        )
                        IconButton(onClick = { activeHistoryModal = null }) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                    }
                    if (activeHistoryModal == "exchange_history") {
                        if (exchangeHistory.isEmpty()) {
                            Text("No exchange transactions yet.", color = AcInkMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
                        } else {
                            LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(exchangeHistory, key = { it.id }) { ex ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF7F6FC), modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Text("${acFmt(ex.gemsSpent)} Gems → ${acFmt(ex.coinsCredited)} Coins", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AcInkDark)
                                                Text("${ex.targetWalletType.replace('_', ' ')} • Ratio 1:${ex.appliedMultiplier}", color = AcInkMuted, fontSize = 11.5.sp)
                                            }
                                            Text(ex.status.uppercase(), color = AcEmerald, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (walletTransactions.isEmpty()) {
                            Text("No coin transactions yet.", color = AcInkMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
                        } else {
                            LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(walletTransactions.take(30), key = { it.id }) { tx ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tx.title.ifBlank { tx.type }, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = AcInkDark)
                                            Text("${tx.accountType} • ${tx.status}", color = AcInkMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        val isPositive = tx.direction != "spend" && tx.amount >= 0
                                        Text("${if (isPositive) "+" else "-"}${acFmt(kotlin.math.abs(tx.amount))}", color = if (isPositive) AcEmerald else AcPinkNoticeText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    }
                                    HorizontalDivider(color = Color(0xFFF3F1F8))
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
private fun ExchangeTargetCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) AcPurpleSoft else Color(0xFFF8F8FC),
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) AcPurplePrimary else Color(0xFFE6E3F0)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(title, color = if (selected) AcPurpleDeep else AcInkDark, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(16.dp))
            }
            Text(subtitle, color = AcInkMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun BalanceMiniCol(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = AcInkMuted, fontSize = 11.sp)
        Spacer(Modifier.height(3.dp))
        Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Screenshot 10: Agency Badge Settings Modal.
 * - Live Gold/Purple Badge Preview
 * - Max 20 characters input
 * - Monthly limit: 2 modifications/month
 * - Last 30-day host commissionable income progress bar (default 5,000,000, configurable)
 * - Submits to `agency_badges/{agencyUid}` with status="pending" for CEO/Admin review.
 */
@Composable
fun AgencyBadgeSettingsDialog(
    agency: AgentProfile,
    existingBadge: AgencyBadgeRecord?,
    current30dIncome: Long,
    minIncomeRequired: Long = AgencyCenterEngine.DEFAULT_BADGE_MIN_30D_INCOME,
    busy: Boolean,
    onSubmitBadge: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var badgeInput by remember(existingBadge) { mutableStateOf(existingBadge?.badgeText ?: agency.agencyName.take(16)) }
    val monthKey = remember { AgencyCenterEngine.currentMonthKey() }
    val usedMods = if (existingBadge?.monthKey == monthKey) existingBadge.modificationsThisMonth else 0
    val progress = (current30dIncome.toFloat() / minIncomeRequired.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    val validation = remember(badgeInput, existingBadge, current30dIncome, minIncomeRequired) {
        AgencyCenterEngine.validateBadgeSubmission(badgeInput, existingBadge, current30dIncome, minIncomeRequired)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = AcCoinGold)
                        Text("Agent Badge Settings", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = AcInkDark)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }

                // Live Preview Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF281247), Color(0xFF4C1D95))))
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AgencyBadgeChip(text = badgeInput.ifBlank { "My Agency" })
                        val statusText = when (existingBadge?.status) {
                            "approved" -> "Status: APPROVED (Live on profiles)"
                            "pending" -> "Status: PENDING CEO/ADMIN REVIEW"
                            "rejected" -> "Status: REJECTED — ${existingBadge.reviewNote}"
                            else -> "Preview — Requires CEO/Admin Approval"
                        }
                        Text(statusText, color = Color(0xFFE5D4FF), fontSize = 11.5.sp)
                    }
                }

                OutlinedTextField(
                    value = badgeInput,
                    onValueChange = { if (it.length <= AgencyCenterEngine.MAX_BADGE_TEXT_LENGTH) badgeInput = it },
                    label = { Text("Badge Name (${badgeInput.length}/${AgencyCenterEngine.MAX_BADGE_TEXT_LENGTH} chars)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("badge_name_input")
                )

                // Progress towards 30-day host commissionable income requirement
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF7F6FC), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("30-Day Commissionable Income", color = AcInkDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${(progress * 100).toInt()}%", color = AcPurpleDeep, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                            color = AcPurplePrimary,
                            trackColor = Color.White
                        )
                        Text(
                            text = "Current Progress: ${acFmt(current30dIncome)} / ${acFmt(minIncomeRequired)} gems",
                            color = AcInkMuted,
                            fontSize = 11.5.sp
                        )
                        Text(
                            text = "Monthly modifications used: $usedMods / ${AgencyCenterEngine.MAX_BADGE_MODIFICATIONS_PER_MONTH}",
                            color = AcInkMuted,
                            fontSize = 11.5.sp
                        )
                    }
                }

                validation.exceptionOrNull()?.let { err ->
                    Text(err.message ?: "", color = AcPinkNoticeText, fontSize = 12.sp)
                }

                Button(
                    onClick = { onSubmitBadge(badgeInput.trim()) },
                    enabled = !busy && validation.isSuccess,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_badge_btn")
                ) {
                    Text(if (busy) "Submitting..." else "Submit for CEO Approval", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Screenshot 8: Unique Agent Registration & Referral Link Poster Share Modal.
 */
@Composable
fun AgencyInviteReferralDialog(
    agency: AgentProfile,
    onNotify: (String) -> Unit,
    onOpenSubAgentRegistration: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val bundle = remember(agency) { AgencyCenterEngine.buildUniqueAgentReferralLink(agency) }

    fun shareToApp(pkg: String?, label: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, bundle.shareMessage)
            if (!pkg.isNullOrBlank()) setPackage(pkg)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share via $label"))
        }.onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, bundle.shareMessage)
            }
            runCatching { context.startActivity(Intent.createChooser(fallback, "Share Invite Link")) }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Recruitment Poster Header matching Screenshot 8
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFF8B5CF6), Color(0xFFEC4899))))
                        .padding(18.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.TopEnd).size(30.dp)
                    ) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }

                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("LALA LIVE PARTNER PROGRAM", color = AcRoyalGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        Text("Give Sub-Agency & Earn", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Surface(shape = RoundedCornerShape(999.dp), color = AcRoyalGold) {
                            Text("Up to 20% Commission", color = Color(0xFF2B1C06), fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Surface(shape = RoundedCornerShape(14.dp), color = Color.White.copy(alpha = 0.18f)) {
                            Row(
                                modifier = Modifier
                                    .clickable {
                                        clipboard.setText(AnnotatedString(bundle.inviteCode))
                                        onNotify("Agent ID ${bundle.inviteCode} copied!")
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Sponsor Agent ID: ${bundle.inviteCode}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                        Text(bundle.shareUrl, color = Color.White.copy(alpha = 0.9f), fontSize = 10.5.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "Share this link → User enters their User ID → Taps Get Code (sent to their Inbox) → Becomes your Sub-Agent!",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.5.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 14.sp
                        )
                    }
                }

                // Real Android Share Buttons (WhatsApp, Messenger, Facebook, Telegram, Copy link, Other)
                val shareRows = listOf(
                    Triple("WhatsApp", "com.whatsapp", Color(0xFF25D366)),
                    Triple("Messenger", "com.facebook.orca", Color(0xFF0084FF)),
                    Triple("Facebook", "com.facebook.katana", Color(0xFF1877F2)),
                    Triple("Telegram", "org.telegram.messenger", Color(0xFF26A5E4))
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    shareRows.forEach { (label, pkg, clr) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { shareToApp(pkg, label) }.testTag("share_${label.lowercase()}")
                        ) {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(clr), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Share, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(label, fontSize = 11.sp, color = AcInkDark)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(bundle.shareUrl))
                            onNotify("Unique agent link copied!")
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).testTag("copy_referral_link_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy link", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { shareToApp(null, "Other") },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                        modifier = Modifier.weight(1f).testTag("share_other_btn")
                    ) {
                        Text("Share Link", fontWeight = FontWeight.Bold)
                    }
                }

                if (onOpenSubAgentRegistration != null) {
                    HorizontalDivider(color = Color(0xFFF0EDF7))
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenSubAgentRegistration()
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_sub_agent_otp_flow_btn")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Sub-Agent Now (User ID + Get Code)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * Interactive Sub-Agent Registration Modal:
 * - Supports opening via shared Agent Link / Sponsor Agent ID (from My Agency or deep link)
 *   OR directly from an active Agent's own Agent Center.
 * - Step 1: Verify Sponsor Agent (auto-locked when opened by sponsor or auto-resolved from link).
 * - Step 2: Enter User ID (the person becoming/creating the new agency) + Search to verify.
 * - Step 3: Tap "Get Code" → sends a 6-digit verification code directly to THAT user's Inbox.
 * - Step 4: Enter the 6-digit Inbox code & tap "Verify & Open Agency" → activates their Agency
 *   under the Sponsor, sets their numeric User ID as their Agency Code, and unlocks their Agent panel!
 */
@Composable
fun SubAgentOtpRegistrationDialog(
    fixedSponsor: AgentProfile?,
    initialSponsorLinkOrCode: String = "",
    defaultTargetUserId: String = "",
    defaultCountry: String = "Pakistan",
    resolvedSponsor: AgentProfile?,
    resolvedTargetUser: PublicProfile?,
    codeRecord: SubAgentVerificationCodeRecord?,
    busy: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    onLookupSponsor: (String) -> Unit,
    onLookupTargetUser: (String) -> Unit,
    onRequestCode: (sponsor: AgentProfile, targetUserIdInput: String) -> Unit,
    onVerifyAndOpen: (
        sponsor: AgentProfile,
        targetUserIdInput: String,
        verificationCode: String,
        agencyName: String,
        country: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var sponsorInput by remember(initialSponsorLinkOrCode) { mutableStateOf(initialSponsorLinkOrCode) }
    var targetUserIdInput by remember(defaultTargetUserId) { mutableStateOf(defaultTargetUserId) }
    var agencyNameInput by remember { mutableStateOf("") }
    var verificationCodeInput by remember { mutableStateOf("") }
    var cooldownSeconds by remember { mutableIntStateOf(0) }

    val activeSponsor = fixedSponsor ?: resolvedSponsor

    LaunchedEffect(initialSponsorLinkOrCode, fixedSponsor) {
        if (fixedSponsor == null && initialSponsorLinkOrCode.trim().length >= 3) {
            onLookupSponsor(initialSponsorLinkOrCode.trim())
        }
    }

    LaunchedEffect(defaultTargetUserId) {
        if (defaultTargetUserId.trim().length >= 3 && resolvedTargetUser == null) {
            onLookupTargetUser(defaultTargetUserId.trim())
        }
    }

    LaunchedEffect(resolvedTargetUser?.userId) {
        resolvedTargetUser?.let { u ->
            if (agencyNameInput.isBlank()) {
                agencyNameInput = "${u.displayName.ifBlank { "Official" }} Agency"
            }
        }
    }

    LaunchedEffect(codeRecord?.expiresAtMillis) {
        if (codeRecord != null) {
            cooldownSeconds = 60
        }
    }

    LaunchedEffect(cooldownSeconds) {
        if (cooldownSeconds > 0) {
            delay(1000L)
            cooldownSeconds -= 1
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sub_agent_otp_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AcPurpleSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("Open Sub-Agency", fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp, color = AcInkDark)
                            Text("Link + User ID + Inbox Code", fontSize = 11.sp, color = AcInkMuted)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("sub_agent_dialog_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AcInkDark)
                    }
                }

                // Step 1: Sponsor Agent Link / ID
                if (fixedSponsor == null) {
                    Text("1. Sponsor Agent Link or Agent ID", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = sponsorInput,
                            onValueChange = { sponsorInput = it },
                            placeholder = { Text("Paste agent link or enter Sponsor ID", fontSize = 12.5.sp, color = AcInkMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("sub_agent_sponsor_input")
                        )
                        Button(
                            onClick = { onLookupSponsor(sponsorInput) },
                            enabled = !busy && sponsorInput.trim().length >= 3,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                            modifier = Modifier.height(52.dp).testTag("sub_agent_sponsor_verify_btn")
                        ) {
                            Text("Verify", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }

                if (activeSponsor != null) {
                    val sponsorCode = AgencyCenterEngine.resolveCanonicalAgencyCode(
                        activeSponsor.ownerLalaId ?: activeSponsor.agencyIdCode ?: activeSponsor.inviteCode,
                        activeSponsor.agentUid
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF3ECFF),
                        border = BorderStroke(1.dp, AcPurplePrimary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sponsor Agency: ${activeSponsor.agencyName}",
                                    color = AcInkDark,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "Sponsor ID: $sponsorCode • Rate: ${activeSponsor.commissionRate}%",
                                    color = AcPurpleDeep,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Step 2: Target User ID Search (the person opening the agency)
                Text("2. User ID (Account Opening New Agency)", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = targetUserIdInput,
                        onValueChange = { targetUserIdInput = it.take(32) },
                        placeholder = { Text("Enter User ID", fontSize = 13.sp, color = AcInkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("sub_agent_target_uid_input")
                    )
                    OutlinedButton(
                        onClick = { onLookupTargetUser(targetUserIdInput) },
                        enabled = !busy && targetUserIdInput.trim().length >= 3,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AcPurplePrimary),
                        modifier = Modifier.height(52.dp).testTag("sub_agent_target_search_btn")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search ID", tint = AcPurplePrimary, modifier = Modifier.size(18.dp))
                    }
                }

                resolvedTargetUser?.let { target ->
                    val targetCode = AgencyCenterEngine.resolveCanonicalAgencyCode(target.lalaId, target.userId)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, AcEmerald.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AcAvatar(uri = target.avatarUri, name = target.displayName, size = 36.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(target.displayName.ifBlank { "User" }, color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("New Agency Code = User ID: $targetCode", color = AcEmerald, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                            }
                        }
                    }
                }

                // Optional Agency Name
                OutlinedTextField(
                    value = agencyNameInput,
                    onValueChange = { agencyNameInput = it.take(60) },
                    label = { Text("New Agency Name", fontSize = 12.sp) },
                    placeholder = { Text("e.g. Royal Star Agency", fontSize = 12.5.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sub_agent_agency_name_input")
                )

                // Step 3: Get Verification Code (delivered to NEW agency creator's Inbox!)
                Text("3. Inbox Verification Code", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFF8E6),
                    border = BorderStroke(0.8.dp, AcGoldCreamBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.MailOutline, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                        Text(
                            text = "Tap Get Code to receive a 6-digit code in the Inbox of the user creating this agency.",
                            color = Color(0xFF92400E),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = verificationCodeInput,
                        onValueChange = { verificationCodeInput = it.filter(Char::isDigit).take(6) },
                        placeholder = { Text("6-digit Inbox code", fontSize = 13.sp, color = AcInkMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("sub_agent_otp_code_input")
                    )
                    Button(
                        onClick = {
                            if (activeSponsor != null && targetUserIdInput.trim().length >= 3) {
                                onRequestCode(activeSponsor, targetUserIdInput.trim())
                            }
                        },
                        enabled = !busy && activeSponsor != null && targetUserIdInput.trim().length >= 3 && cooldownSeconds == 0,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        modifier = Modifier.height(52.dp).testTag("sub_agent_get_code_btn")
                    ) {
                        Text(
                            text = if (cooldownSeconds > 0) "${cooldownSeconds}s" else "Get Code",
                            color = Color(0xFF1F1600),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp
                        )
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFECFDF5),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage,
                            color = Color(0xFF047857),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AcPinkNoticeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            color = AcPinkNoticeText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (activeSponsor != null) {
                            onVerifyAndOpen(
                                activeSponsor,
                                targetUserIdInput.trim(),
                                verificationCodeInput.trim(),
                                agencyNameInput.trim(),
                                resolvedTargetUser?.countryName?.ifBlank { defaultCountry } ?: defaultCountry
                            )
                        }
                    },
                    enabled = !busy && activeSponsor != null && targetUserIdInput.trim().length >= 3 && verificationCodeInput.length == 6,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sub_agent_verify_submit_btn")
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = if (busy) "Verifying..." else "Verify Code & Become Agent",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.5.sp
                    )
                }
            }
        }
    }
}

/**
 * Host Violation Record & Operation Record Modals.
 */
@Composable
fun HostViolationRecordDialog(
    violations: List<HostViolationRecord>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.GppBad, contentDescription = null, tint = AcPinkNoticeText)
                        Text("Host Violation Record", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AcInkDark)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                if (violations.isEmpty()) {
                    Text("All hosts in your agency are currently in good standing.", color = AcEmerald, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(violations, key = { it.id.ifBlank { "${it.hostUid}_${it.createdAtMillis}" } }) { v ->
                            val duration = when {
                                v.permanentBan -> "Permanent Ban"
                                v.banDurationHours > 0 -> "${v.banDurationHours}h Temporary Ban"
                                else -> v.severity.uppercase()
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AcPinkNoticeBg.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, AcPinkNoticeText.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(v.hostName.ifBlank { v.hostUid.take(8) }, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 13.5.sp)
                                        Text(duration, color = AcPinkNoticeText, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                                    }
                                    Text("Reason: ${v.reason.ifBlank { v.penaltySummary.ifBlank { v.violationType } }}", color = AcInkDark, fontSize = 12.sp)
                                    Text("Date: ${acFmtLongDate(v.createdAtMillis.takeIf { it > 0L } ?: (v.createdAt?.toDate()?.time ?: 0L))}", color = AcInkMuted, fontSize = 11.sp)
                                    if (v.issuedByName.isNotBlank()) {
                                        Text("Action by: ${v.issuedByName}", color = AcInkMuted, fontSize = 11.sp)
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

@Composable
fun OperationRecordDialog(
    agentLedger: List<AgentCommissionLedgerEntry>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Operation Record", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AcInkDark)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                if (agentLedger.isEmpty()) {
                    Text("No commission or agency operations recorded yet.", color = AcInkMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(agentLedger.take(40), key = { it.id }) { entry ->
                            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF7F6FC), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            entry.sourceHostName.ifBlank { entry.childAgencyName.ifBlank { entry.commissionCategory } },
                                            fontWeight = FontWeight.Bold,
                                            color = AcInkDark,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            "${entry.commissionCategory.replace('_', ' ')} • ${acFmtDate(entry.createdAt?.toDate()?.time ?: entry.createdAtMillis)}",
                                            color = AcInkMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Text("+${acFmt(entry.commissionCoins)} gems", color = AcEmerald, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

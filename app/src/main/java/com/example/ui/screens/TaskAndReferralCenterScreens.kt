package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HostRecord
import com.example.data.UserProfile
import com.example.data.policy.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val TaskBg = Color(0xFF0A0912)
private val TaskCard = Color(0xFF151223)
private val TaskGold = Color(0xFFF5C451)
private val TaskGoldSoft = Color(0xFFFFE6A3)
private val TaskPurple = Color(0xFF8B5CF6)
private val TaskPink = Color(0xFFEC4899)
private val TaskEmerald = Color(0xFF22C55E)
private val TaskCyan = Color(0xFF38BDF8)
private val TaskMuted = Color(0xFFA7A1B8)

private fun fmtTaskNum(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

/**
 * Complete 5-Category Server-Verified LALA LIVE Task & Reward Center:
 * 1. Golden Host Task (Rule 1 Double Lucky + Rule 2 Independent Tracks + Apply for Golden Host)
 * 2. 7-Day Task (Rolling 7-day Live+Party Lv0–Lv8 + strict exclusion policy + GMT+8 timer)
 * 3. Invite Friends Task (7-day dual journey up to 2,800 coins + Top-up + Host Activity up to 230,100)
 * 4. Lala Bond Task (My Crush / Lala Bond intimacy & duo events)
 * 5. Regular User & Games Task (PK, Lucky Gifts, Hunter/Fruit/Coin Hunt room bonuses, check-in)
 * + Claim History
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyTaskCenterScreen(
    profile: UserProfile?,
    hostRecord: HostRecord?,
    policy: PlatformPolicyConfig,
    taskClaims: List<TaskClaimRecord>,
    goldenApplications: List<GoldenHostApplicationRecord>,
    onClaimTask: (PlatformTaskItemConfig) -> Unit,
    onApplyGoldenHost: (avgMinutes: Int, targetTier: String, note: String) -> Unit,
    onOpenReferralHub: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val categories = listOf(
        "golden_host" to "01 Golden Host",
        "seven_day" to "02 7-Day Task",
        "invite_friends" to "03 Invite Friends",
        "lala_bond" to "04 Lala Bond",
        "regular_user" to "05 User & Games",
        "history" to "Claim History"
    )
    var selectedCategory by remember { mutableStateOf("golden_host") }
    var showApplyGoldenDialog by remember { mutableStateOf(false) }

    val todayGmt8 = remember {
        SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT+8") }.format(Date())
    }
    val claimedTodayIds = remember(taskClaims, todayGmt8) {
        taskClaims.filter { it.cycleKey == todayGmt8 }.map { it.taskId }.toSet()
    }
    val totalClaimedRewards = remember(taskClaims) { taskClaims.sumOf { it.rewardAmount } }
    val sevenDayEval = remember(profile?.totalEarnedDiamonds, policy) {
        PlatformPolicyEngine.evaluateSevenDayTaskLevel(
            liveGiftGems7d = profile?.totalEarnedDiamonds ?: 0L,
            partyGiftGems7d = 0L,
            luckyGiftGems7d = 0L,
            config = policy
        )
    }

    Scaffold(
        containerColor = TaskBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF120F1E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = TaskGold
                ),
                title = { Text("LALA LIVE Task & Reward Center", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("policy_task_center_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF3E1266), Color(0xFF6B1872), Color(0xFF3C2607))))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("TASKS FOR REWARDS • POLICY v${policy.version}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TaskGoldSoft, letterSpacing = 1.sp)
                        Text("Complete Tasks — Earn More Rewards", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Text(
                            "Total Claimed: ${fmtTaskNum(totalClaimedRewards)} • Cycle Timezone: ${policy.taskPolicy.goldenHostCycleTimezone} • Claim: ${policy.taskPolicy.goldenHostClaimWindow}",
                            fontSize = 11.5.sp,
                            color = TaskGold
                        )
                    }
                }
            }

            // 5 Category Selector + History
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { (key, label) ->
                        FilterChip(
                            selected = selectedCategory == key,
                            onClick = { selectedCategory = key },
                            label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("task_cat_$key")
                        )
                    }
                }
            }

            when (selectedCategory) {
                "golden_host" -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = TaskCard,
                            border = BorderStroke(1.2.dp, TaskGold.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("👑 Golden Host Program", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TaskGold)
                                    val latestApp = goldenApplications.firstOrNull()
                                    Surface(shape = RoundedCornerShape(8.dp), color = TaskPurple.copy(alpha = 0.25f)) {
                                        Text(
                                            text = latestApp?.status?.uppercase() ?: "OPEN",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TaskGoldSoft,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "• Rule 1: Hit Lucky Gift target to unlock DOUBLE Golden Host reward.\n" +
                                        "• Rule 2: Regular Gift & Lucky Gift reward tracks evaluate independently.\n" +
                                        "• Valid Day: ${policy.hostPolicy.validLiveDayMinMinutes} min live broadcast (Mon–Sun ${policy.taskPolicy.goldenHostCycleTimezone}).\n" +
                                        "• Agent Bonus scales by custom A1–A5 level (A1 20% → A5 100%).",
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    lineHeight = 16.sp
                                )
                                Button(
                                    onClick = { showApplyGoldenDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = TaskGold, contentColor = Color.Black),
                                    modifier = Modifier.fillMaxWidth().testTag("apply_golden_host_btn")
                                ) {
                                    Icon(Icons.Default.WorkspacePremium, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Apply for Golden Host", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                    items(policy.taskPolicy.goldenHostTiers, key = { it.tierId }) { tier ->
                        Surface(shape = RoundedCornerShape(14.dp), color = TaskCard, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tier.tierGroup} • ${tier.label}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text("+${fmtTaskNum(tier.hostRewardGems)} 💎", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = TaskGold)
                                }
                                Text(
                                    text = "Valid Days: ${tier.requiredValidDays}d • Regular: ${fmtTaskNum(tier.requiredRegularGems)} • Lucky: ${fmtTaskNum(tier.requiredLuckyGems)}",
                                    fontSize = 11.sp,
                                    color = TaskMuted
                                )
                                Text(
                                    text = "Agency Bonus Pool: +${fmtTaskNum(tier.agentBonusGems)} Gems ${if (tier.doubleOnLuckyTarget) "• 2x Lucky Eligible" else ""}",
                                    fontSize = 10.5.sp,
                                    color = TaskEmerald
                                )
                            }
                        }
                    }
                }

                "seven_day" -> {
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = TaskCard, border = BorderStroke(1.dp, TaskPink.copy(alpha = 0.45f))) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("📅 7-Day Live & Party Task", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TaskPink)
                                Text(
                                    text = "Current Level: ${sevenDayEval.qualifiedLevel.label} • Hourly Reward: +${fmtTaskNum(sevenDayEval.hourlyRewardGems)} Gems/h • Daily Lucky Bonus: +${fmtTaskNum(sevenDayEval.dailyLuckyBonusGems)} Gems",
                                    fontSize = 12.sp,
                                    color = TaskGoldSoft,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Strictly counts Live + Party Gifts & Lucky Gifts over the rolling 7-day GMT+8 window. Excludes video chat, private gifts, game sharing, and official/event rewards.",
                                    fontSize = 11.sp,
                                    color = TaskMuted
                                )
                            }
                        }
                    }
                    items(policy.taskPolicy.sevenDayTaskLevels, key = { it.level }) { lv ->
                        val active = lv.level == sevenDayEval.qualifiedLevel.level
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) TaskPink.copy(alpha = 0.16f) else TaskCard,
                            border = BorderStroke(1.dp, if (active) TaskPink else Color.White.copy(alpha = 0.08f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${lv.label} ${if (active) "• ACTIVE" else ""}", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = if (active) TaskPink else Color.White)
                                    Text("7-Day Live+Party Target: ${fmtTaskNum(lv.rolling7DayMinGems)} Gems", fontSize = 11.sp, color = TaskMuted)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${fmtTaskNum(lv.hourlyRewardGems)} 💎/hr", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TaskGold)
                                    Text("+${fmtTaskNum(lv.dailyLuckyBonusGems)} Lucky/d", fontSize = 10.5.sp, color = TaskEmerald)
                                }
                            }
                        }
                    }
                }

                "history" -> {
                    if (taskClaims.isEmpty()) {
                        item {
                            Surface(shape = RoundedCornerShape(14.dp), color = TaskCard) {
                                Text("No task claims yet. Complete tasks in any of the 5 categories to see verified reward receipts here.", fontSize = 12.sp, color = TaskMuted, modifier = Modifier.padding(14.dp))
                            }
                        }
                    } else {
                        items(taskClaims, key = { it.id }) { claim ->
                            val dateStr = if (claim.createdAtMillis > 0L) SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(claim.createdAtMillis)) else "Today"
                            Surface(shape = RoundedCornerShape(14.dp), color = TaskCard) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(claim.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text("${claim.category.replace("_", " ").uppercase()} • $dateStr • v${claim.policyVersion}", fontSize = 10.5.sp, color = TaskMuted)
                                    }
                                    Text("+${fmtTaskNum(claim.rewardAmount)} ${claim.rewardCurrency}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = TaskEmerald)
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Invite Friends | Lala Bond | Regular User & Games
                    if (selectedCategory == "invite_friends") {
                        item {
                            Surface(shape = RoundedCornerShape(16.dp), color = TaskCard, border = BorderStroke(1.dp, TaskPurple.copy(alpha = 0.45f))) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("💌 Invite Friends — Dual Rewards", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TaskGold)
                                    Text(
                                        "7-Day Onboarding: up to ${fmtTaskNum(policy.taskPolicy.inviteDualOnboardingMaxCoins)} Coins each • First Top-Up Bonus: up to ${fmtTaskNum(policy.taskPolicy.inviteTopUpMaxBonusCoins)} Coins • Invited Host Activity: up to ${fmtTaskNum(policy.taskPolicy.inviteHostActivityMaxGems)} Gems.",
                                        fontSize = 11.5.sp,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                    FilledTonalButton(onClick = onOpenReferralHub, modifier = Modifier.fillMaxWidth()) {
                                        Text("Open My Referral Code & Funnel Hub", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    if (selectedCategory == "regular_user") {
                        item {
                            Surface(shape = RoundedCornerShape(16.dp), color = TaskCard, border = BorderStroke(1.dp, TaskCyan.copy(alpha = 0.45f))) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("🎮 Room Games & Active User Bonus", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TaskCyan)
                                    Text(
                                        "Players in Your Room: +${policy.revenueTopUpPolicy.roomGamePlayerBonusPoints} Bonus Pts • Invite Player to Game: +${policy.revenueTopUpPolicy.inviteGamePlayerBonusPoints} Bonus Pts • Jungle Hunter, Coin Hunt, Fruit Party, Sea Hunter.",
                                        fontSize = 11.5.sp,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }

                    val catTasks = policy.taskPolicy.tasks.filter { it.enabled && it.category == selectedCategory }
                    items(catTasks, key = { it.taskId }) { task ->
                        val isClaimed = task.taskId in claimedTodayIds
                        Surface(shape = RoundedCornerShape(14.dp), color = TaskCard, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (task.dayNumber > 0) {
                                        Text("DAY ${task.dayNumber}", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = TaskPink)
                                    }
                                    Text(task.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(task.description, fontSize = 11.sp, color = TaskMuted)
                                    Spacer(Modifier.height(3.dp))
                                    Text("+${fmtTaskNum(task.rewardAmount)} ${task.rewardCurrency}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = TaskGold)
                                }
                                Button(
                                    onClick = { onClaimTask(task) },
                                    enabled = !isClaimed,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isClaimed) Color.DarkGray else TaskGold,
                                        contentColor = if (isClaimed) Color.LightGray else Color.Black
                                    ),
                                    modifier = Modifier.testTag("claim_task_${task.taskId}")
                                ) {
                                    Text(if (isClaimed) "Claimed" else "Claim", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showApplyGoldenDialog) {
        var avgMin by remember { mutableStateOf("120") }
        var tierChoice by remember { mutableStateOf("Starter") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showApplyGoldenDialog = false },
            containerColor = TaskCard,
            title = { Text("Apply for Golden Host", color = TaskGold, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Commit to weekly valid live days (Mon–Sun GMT+8) to unlock Golden Host weekly salary & double Lucky Gift rewards.", fontSize = 12.sp, color = TaskMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Starter", "Growth", "Advanced", "Elite").forEach { t ->
                            FilterChip(selected = tierChoice == t, onClick = { tierChoice = t }, label = { Text(t, fontSize = 10.sp) })
                        }
                    }
                    OutlinedTextField(
                        value = avgMin,
                        onValueChange = { avgMin = it.filter(Char::isDigit) },
                        label = { Text("Avg Daily Live Minutes") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Schedule / Talent Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showApplyGoldenDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onApplyGoldenHost(avgMin.toIntOrNull() ?: 60, tierChoice, note)
                        showApplyGoldenDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TaskGold, contentColor = Color.Black)
                ) { Text("Submit Application", fontWeight = FontWeight.Bold) }
            }
        )
    }
}

/**
 * Referral & Invitation Earnings Hub with Unique Code/Link, Funnel Progress, Anti-Fraud Notice & Code Binding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyReferralHubScreen(
    profile: UserProfile?,
    policy: PlatformPolicyConfig,
    referrals: List<ReferralRecord>,
    onBindReferralCode: (String) -> Unit,
    onCopiedMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val myCode = profile?.lalaId?.ifBlank { profile.userId.take(8) } ?: "LALA"
    val shareLink = "https://lalalive.app/invite/$myCode"
    var inputCode by remember { mutableStateOf("") }

    val totalReferralCoins = referrals.sumOf { it.rewardEarnedCoins }
    val verifiedCount = referrals.count { it.stage in listOf("verified", "active_7d", "qualified", "paid") }
    val paidCount = referrals.count { it.stage == "paid" }

    Scaffold(
        containerColor = TaskBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF120F1E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = TaskGold
                ),
                title = { Text("Invite & Referral Earnings", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("referral_hub_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF28104E), Color(0xFF5A1682), Color(0xFF3E2606))))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("MY UNIQUE LALA REFERRAL ID", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TaskGoldSoft)
                        Text(myCode, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = TaskGold)
                        Text(shareLink, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.8f))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    clipboard.setText(AnnotatedString(myCode))
                                    onCopiedMessage("Referral ID $myCode copied!")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TaskGold, contentColor = Color.Black),
                                modifier = Modifier.weight(1f).testTag("copy_referral_code_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy ID", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareText = "Join me on LALA LIVE! Use my invite ID $myCode to unlock 7-day dual welcome bonuses: $shareLink"
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(intent, "Share LALA LIVE Invite")) }
                                        .onFailure {
                                            clipboard.setText(AnnotatedString(shareText))
                                            onCopiedMessage("Invite link copied!")
                                        }
                                },
                                border = BorderStroke(1.dp, TaskGold),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = TaskGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Link", color = TaskGold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Funnel Stats
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RefStatBox("Invited", "${referrals.size}", TaskCyan, Modifier.weight(1f))
                    RefStatBox("Verified", "$verifiedCount", TaskPurple, Modifier.weight(1f))
                    RefStatBox("Paid", "$paidCount", TaskEmerald, Modifier.weight(1f))
                    RefStatBox("Earned", fmtTaskNum(totalReferralCoins), TaskGold, Modifier.weight(1f))
                }
            }

            // Enter Inviter Code + Anti-Fraud Notice
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = TaskCard, border = BorderStroke(1.dp, TaskGold.copy(alpha = 0.35f))) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Bind an Inviter Referral ID", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TaskGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = inputCode,
                                onValueChange = { inputCode = it },
                                placeholder = { Text("Enter Inviter's LALA ID") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = TaskGold,
                                    unfocusedBorderColor = TaskGold.copy(alpha = 0.35f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.weight(1f).testTag("bind_referral_code_input")
                            )
                            Button(
                                onClick = {
                                    if (inputCode.trim().length >= 4) {
                                        onBindReferralCode(inputCode.trim())
                                        inputCode = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TaskGold, contentColor = Color.Black),
                                modifier = Modifier.height(54.dp).testTag("bind_referral_code_submit")
                            ) { Text("Bind", fontWeight = FontWeight.Bold) }
                        }
                        Text(
                            text = "Anti-Fraud Active: Self-referrals, duplicate claims, and unverified accounts are automatically rejected. Agency referrals earn up to ${policy.referralPolicy.maxAgencyReferralCommissionPercent}% override.",
                            fontSize = 10.5.sp,
                            color = TaskMuted
                        )
                    }
                }
            }

            // Referral List
            item { Text("My Referral Funnel (${referrals.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            if (referrals.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = TaskCard) {
                        Text("No referrals yet. Share your ID ($myCode) with friends, hosts, or agents to earn Coins and Gems across their 7-day onboarding & live milestones.", fontSize = 12.sp, color = TaskMuted, modifier = Modifier.padding(14.dp))
                    }
                }
            } else {
                items(referrals, key = { it.id }) { r ->
                    Surface(shape = RoundedCornerShape(14.dp), color = TaskCard) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.inviteeName.ifBlank { "Invited Creator" }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("Type: ${r.referralType.uppercase()} • Stage: ${r.stage.uppercase()}", fontSize = 10.5.sp, color = TaskMuted)
                            }
                            Text("+${fmtTaskNum(r.rewardEarnedCoins)} 🪙", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = TaskEmerald)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefStatBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = TaskCard, border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, fontSize = 10.sp, color = TaskMuted, maxLines = 1)
        }
    }
}

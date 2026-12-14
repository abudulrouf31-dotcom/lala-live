package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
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
 * Focused LALA LIVE Host Daily Live Task Center:
 * - Audio Live 1 Hour (60 min) -> Claim +1,000 Points
 * - Video Live 1 Hour (60 min) -> Claim +1,000 Points
 * - Total Daily Potential: 2 Hours = 2,000 Points (GMT+8 daily reset)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyTaskCenterScreen(
    profile: UserProfile?,
    hostRecord: HostRecord?,
    policy: PlatformPolicyConfig,
    taskClaims: List<TaskClaimRecord>,
    goldenApplications: List<GoldenHostApplicationRecord>,
    dailyAudioMinutes: Int = 0,
    dailyVideoMinutes: Int = 0,
    onClaimTask: (PlatformTaskItemConfig) -> Unit,
    onApplyGoldenHost: (avgMinutes: Int, targetTier: String, note: String) -> Unit,
    onOpenReferralHub: () -> Unit,
    onBack: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION")
    hostRecord; policy; goldenApplications; onApplyGoldenHost; onOpenReferralHub
    BackHandler(onBack = onBack)

    val todayGmt8 = remember {
        SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT+8") }.format(Date())
    }
    val claimedTodayIds = remember(taskClaims, todayGmt8) {
        taskClaims.filter { it.cycleKey == todayGmt8 }.map { it.taskId }.toSet()
    }

    val audioTask = remember {
        PlatformTaskItemConfig(
            taskId = "daily_audio_live_1h",
            category = "host_daily_live",
            title = "Audio Live — 1 Hour",
            description = "Host 60 minutes of Audio / Party Live today to earn 1,000 Points.",
            targetCount = 60L,
            rewardAmount = 1_000L,
            rewardCurrency = "POINTS",
            dayNumber = 0,
            enabled = true
        )
    }
    val videoTask = remember {
        PlatformTaskItemConfig(
            taskId = "daily_video_live_1h",
            category = "host_daily_live",
            title = "Video Live — 1 Hour",
            description = "Host 60 minutes of Video Live today to earn 1,000 Points.",
            targetCount = 60L,
            rewardAmount = 1_000L,
            rewardCurrency = "POINTS",
            dayNumber = 0,
            enabled = true
        )
    }

    val audioClaimed = audioTask.taskId in claimedTodayIds
    val videoClaimed = videoTask.taskId in claimedTodayIds
    val audioMinsClamped = dailyAudioMinutes.coerceIn(0, 60)
    val videoMinsClamped = dailyVideoMinutes.coerceIn(0, 60)
    val totalTodayMinutes = (audioMinsClamped + videoMinsClamped).coerceIn(0, 120)
    val claimedTodayPoints = (if (audioClaimed) 1_000L else 0L) + (if (videoClaimed) 1_000L else 0L)

    Scaffold(
        containerColor = TaskBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF120F1E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = TaskGold
                ),
                title = { Text("Host Task Center", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("policy_task_center_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF3E1266), Color(0xFF7C1F8B), Color(0xFF3D2408))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "DAILY HOST LIVE REWARDS",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TaskGoldSoft,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "Go Live 2 Hours • Earn 2,000 Points",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Audio Live 1 hr = 1,000 Points  •  Video Live 1 hr = 1,000 Points",
                            fontSize = 12.sp,
                            color = TaskGold,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.28f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "$totalTodayMinutes / 120 min",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text("Today's Live Time", fontSize = 10.5.sp, color = TaskMuted)
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.28f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${fmtTaskNum(claimedTodayPoints)} / 2,000",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TaskGold
                                    )
                                    Text("Claimed Points Today", fontSize = 10.5.sp, color = TaskMuted)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "task_card_audio_1h") {
                DailyLiveTaskCard(
                    badgeLabel = "AUDIO LIVE",
                    title = audioTask.title,
                    subtitle = audioTask.description,
                    completedMinutes = audioMinsClamped,
                    targetMinutes = 60,
                    rewardPoints = audioTask.rewardAmount,
                    accentColor = TaskPurple,
                    isClaimed = audioClaimed,
                    testTagId = "claim_task_${audioTask.taskId}",
                    onClaim = { onClaimTask(audioTask) }
                )
            }

            item(key = "task_card_video_1h") {
                DailyLiveTaskCard(
                    badgeLabel = "VIDEO LIVE",
                    title = videoTask.title,
                    subtitle = videoTask.description,
                    completedMinutes = videoMinsClamped,
                    targetMinutes = 60,
                    rewardPoints = videoTask.rewardAmount,
                    accentColor = TaskPink,
                    isClaimed = videoClaimed,
                    testTagId = "claim_task_${videoTask.taskId}",
                    onClaim = { onClaimTask(videoTask) }
                )
            }

            item(key = "task_rules_footer") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = TaskCard,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "How Host Daily Rewards Work",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TaskGoldSoft
                        )
                        Text(
                            text = "• Complete 1 hour (60 min) in Audio / Party Live to claim 1,000 Points.\n" +
                                "• Complete 1 hour (60 min) in Video Live to claim 1,000 Points.\n" +
                                "• Complete both (2 hours total) to claim 2,000 Points every day.\n" +
                                "• Claimed Points are credited directly to your wallet (Balance: ${fmtTaskNum(profile?.rewardPointsBalance ?: 0L)} Pts). Daily progress resets at 00:00 GMT+8.",
                            fontSize = 11.5.sp,
                            color = TaskMuted,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyLiveTaskCard(
    badgeLabel: String,
    title: String,
    subtitle: String,
    completedMinutes: Int,
    targetMinutes: Int,
    rewardPoints: Long,
    accentColor: Color,
    isClaimed: Boolean,
    testTagId: String,
    onClaim: () -> Unit
) {
    val progress = (completedMinutes.toFloat() / targetMinutes.toFloat()).coerceIn(0f, 1f)
    val isReady = completedMinutes >= targetMinutes && !isClaimed
    val remaining = (targetMinutes - completedMinutes).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = TaskCard,
        border = BorderStroke(
            width = if (isReady) 1.4.dp else 1.dp,
            color = when {
                isClaimed -> TaskEmerald.copy(alpha = 0.45f)
                isReady -> TaskGold
                else -> accentColor.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "+${fmtTaskNum(rewardPoints)} Points",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TaskGold
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(subtitle, fontSize = 12.sp, color = TaskMuted)
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$completedMinutes / $targetMinutes min",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = when {
                            isClaimed -> "Claimed Today ✓"
                            isReady -> "Target Reached!"
                            else -> "$remaining min remaining"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isClaimed -> TaskEmerald
                            isReady -> TaskGold
                            else -> TaskMuted
                        }
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (isClaimed) TaskEmerald else accentColor,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            Button(
                onClick = onClaim,
                enabled = isReady,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isClaimed) TaskEmerald.copy(alpha = 0.22f) else TaskGold,
                    contentColor = if (isClaimed) TaskEmerald else Color.Black,
                    disabledContainerColor = if (isClaimed) TaskEmerald.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
                    disabledContentColor = if (isClaimed) TaskEmerald else TaskMuted
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag(testTagId)
            ) {
                Text(
                    text = when {
                        isClaimed -> "Claimed (+${fmtTaskNum(rewardPoints)} Points) ✓"
                        isReady -> "Claim +${fmtTaskNum(rewardPoints)} Points"
                        else -> "Complete 1 Hour to Claim"
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp
                )
            }
        }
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

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RefStatBox("Invited", "${referrals.size}", TaskCyan, Modifier.weight(1f))
                    RefStatBox("Verified", "$verifiedCount", TaskPurple, Modifier.weight(1f))
                    RefStatBox("Paid", "$paidCount", TaskEmerald, Modifier.weight(1f))
                    RefStatBox("Earned", fmtTaskNum(totalReferralCoins), TaskGold, Modifier.weight(1f))
                }
            }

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

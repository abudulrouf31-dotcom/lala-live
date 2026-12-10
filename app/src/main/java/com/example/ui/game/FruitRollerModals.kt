package com.example.ui.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.UserProfile
import com.example.data.game.FruitRollerBet
import com.example.data.game.FruitRollerConfig
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitRollerPayout
import com.example.data.game.FruitRollerRankEntry
import com.example.data.game.FruitRollerRound
import com.example.data.game.SpecialLuckMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun LuxuryGameModalShell(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF2B1206),
            border = BorderStroke(2.dp, FrGoldPrimary)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF7B144A), Color(0xFFA81D63), Color(0xFF7B144A))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = title,
                        color = FrGoldLight,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(32.dp)
                            .testTag("fruit_modal_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = FrGoldLight
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * Gold-framed Rank modal featuring Top 3 Gold/Silver/Bronze medals + full Top Winners list + User's own rank.
 */
@Composable
fun FruitRollerRankDialog(
    leaderboard: List<FruitRollerRankEntry>,
    myProfile: UserProfile,
    onDismiss: () -> Unit
) {
    val myIndex = leaderboard.indexOfFirst { it.uid == myProfile.userId }
    val myEntry = if (myIndex >= 0) leaderboard[myIndex] else null

    LuxuryGameModalShell(title = "Top Winners Rank", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (leaderboard.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No winners ranked yet. Place a bet and claim the #1 Trophy!",
                        color = Color(0xFFFDE68A),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Top 3 Podium Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val podiumColors = listOf(
                        Color(0xFFFFD700),
                        Color(0xFFE2E8F0),
                        Color(0xFFCD7F32)
                    )
                    leaderboard.take(3).forEachIndexed { idx, entry ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF421C09),
                            border = BorderStroke(1.5.dp, podiumColors[idx])
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    color = podiumColors[idx],
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                )
                                PlayerAvatarSmall(entry.avatarUri, entry.displayName, size = 38.dp)
                                Text(
                                    text = entry.displayName,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = FruitRollerEngine.formatCompactCoins(entry.totalWonCoins),
                                    color = FrGoldLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // Remaining Ranked Players
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(leaderboard) { idx, entry ->
                        val medalColor = when (idx) {
                            0 -> Color(0xFFFFD700)
                            1 -> Color(0xFFE2E8F0)
                            2 -> Color(0xFFCD7F32)
                            else -> Color(0xFFFDE68A).copy(alpha = 0.7f)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (entry.uid == myProfile.userId) Color(0xFF5A250C) else Color(0xFF3A1707),
                            border = BorderStroke(1.dp, FrGoldPrimary.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = medalColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.width(26.dp)
                                )
                                PlayerAvatarSmall(entry.avatarUri, entry.displayName, size = 30.dp)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.displayName,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "ID ${entry.lalaId.ifBlank { entry.uid.take(6) }} • ${entry.roundsWon}W/${entry.roundsPlayed}R",
                                        color = Color(0xFFFDE68A).copy(alpha = 0.7f),
                                        fontSize = 10.sp
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.MonetizationOn,
                                        contentDescription = null,
                                        tint = FrGoldPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = FruitRollerEngine.formatCompactCoins(entry.totalWonCoins),
                                        color = FrGoldLight,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Current User Pinned Rank Footer
            HorizontalDivider(color = FrGoldPrimary.copy(alpha = 0.4f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF4C1F0A), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = FrGoldLight,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${myProfile.displayName.ifBlank { "You" }} (Your Rank)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (myIndex >= 0) "Rank #${myIndex + 1}" else "Not ranked yet",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = FruitRollerEngine.formatCompactCoins(myEntry?.totalWonCoins ?: 0L),
                    color = FrGoldLight,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

/**
 * My Records modal showing user's recent Fruit Roller rounds: Time | Bets | Prize | Reward.
 */
@Composable
fun FruitRollerRecordsDialog(
    userBets: List<FruitRollerBet>,
    userPayouts: List<FruitRollerPayout>,
    config: FruitRollerConfig,
    onDismiss: () -> Unit
) {
    val fruitMap = config.fruits.associateBy { it.id }
    val payoutByRound = userPayouts.associateBy { it.roundId }
    val grouped = userBets.groupBy { it.roundId }.entries
        .sortedByDescending { it.value.maxOfOrNull { b -> b.createdAtMillis } ?: 0L }
        .take(25)
    val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    LuxuryGameModalShell(title = "My Betting Records", onDismiss = onDismiss) {
        if (grouped.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No bets recorded yet. Tap any fruit during the 15s countdown to play!",
                    color = Color(0xFFFDE68A),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF4C1F0A), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("Time", color = FrGoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                    Text("Bets", color = FrGoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.3f))
                    Text("Prize", color = FrGoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.0f))
                    Text("Reward", color = FrGoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(grouped) { _, (roundId, bets) ->
                        val payout = payoutByRound[roundId]
                        val ts = bets.maxOfOrNull { it.createdAtMillis } ?: 0L
                        val betSummary = bets.groupBy { it.fruitId }
                            .entries.joinToString(" ") { (fid, list) ->
                                "${fruitMap[fid]?.emoji ?: "•"}${FruitRollerEngine.formatCompactCoins(list.sumOf { it.amount })}"
                            }
                        val prizeSummary = payout?.winningFruitIds
                            ?.joinToString("") { fruitMap[it]?.emoji ?: "•" }
                            ?.ifBlank { "Pending" } ?: "Pending"
                        val rewardCoins = payout?.payoutCoins ?: 0L

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF3A1707), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (ts > 0L) timeFmt.format(Date(ts)) else "--",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                modifier = Modifier.weight(0.9f)
                            )
                            Text(
                                text = betSummary,
                                color = Color.White,
                                fontSize = 10.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1.3f)
                            )
                            Text(
                                text = prizeSummary,
                                color = FrGoldLight,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1.0f)
                            )
                            Text(
                                text = if (payout == null) "..." else if (rewardCoins > 0L) "+${FruitRollerEngine.formatCompactCoins(rewardCoins)}" else "0",
                                color = if (rewardCoins > 0L) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rules & Payout Transparency Modal displaying exact Fruit Roller mechanics + full per-fruit
 * Win Probability %, Multiplier, Net Profit, and Total Return breakdown.
 */
@Composable
fun FruitRollerRulesDialog(
    config: FruitRollerConfig,
    onDismiss: () -> Unit
) {
    LuxuryGameModalShell(title = "Rules & Payout Math", onDismiss = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "Betting Stage (${config.roundDurationSeconds}s)",
                    color = FrGoldLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "The fruit wheel has 8 betting areas, and players can bet in any area using their Wallet Coins; each betting area has a betting limit, and you cannot continue betting after reaching the limit. You can choose multiple areas to bet in a single game. BIG LUCK and SUPER LUCK are special reward modes and cannot be bet on.",
                    color = Color(0xFFFFF3CD),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            item {
                Text(
                    text = "Prize-Awarding Stage",
                    color = FrGoldLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "After the countdown ends, the fruit turntable spins and the position where the pointer finally stops is the winning area of this round:\n" +
                        "• BIG LUCK: When the pointer stops at BIG LUCK, the special reward mode is triggered — the pointer splits into 2, restarts the turntable, and the final 2 positions are both the current reward area.\n" +
                        "• SUPER LUCK: When the pointer stops at SUPER LUCK, the special reward mode is triggered — the pointer splits into 3, restarts the turntable, and the final 3 positions are all the current reward area.\n" +
                        "• Special mode will not hit BIG or SUPER LUCK again, and the reward areas in special mode will not be repeated.",
                    color = Color(0xFFFFF3CD),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            item {
                Text(
                    text = "Awarding Stage (Win & Loss)",
                    color = FrGoldLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "• Win: Users who placed bets on the final winning reward area receive (Bet Amount × Multiplier) credited immediately to their Wallet Coins.\n" +
                        "• Loss: If the pointer stops on another fruit and your bet fruit does not win, your bet is lost and the staked coins remain deducted from your wallet.",
                    color = Color(0xFFFFF3CD),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            item {
                Text(
                    text = "Waiting for the Next Game to Start",
                    color = FrGoldLight,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Wait for the awarding banner to finish — all betting areas reset cleanly to 0 and a brand-new synchronized round begins automatically.",
                    color = Color(0xFFFFF3CD),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Transparent Payout Breakdown (Per 100 Coins Bet)",
                        color = Color(0xFF4ADE80),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF3A1707),
                    border = BorderStroke(1.dp, FrGoldPrimary.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("Fruit", color = FrGoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.3f))
                            Text("Win %", color = FrGoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                            Text("Payout", color = FrGoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                            Text("Profit", color = FrGoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                            Text("Return", color = FrGoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                        }
                        HorizontalDivider(color = FrGoldPrimary.copy(alpha = 0.25f))
                        config.fruits.forEach { slot ->
                            val b = FruitRollerEngine.calculatePayoutBreakdown(100L, slot, config)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${slot.emoji} ${slot.name}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.3f)
                                )
                                Text(
                                    text = "${FruitRollerEngine.formatDecimal(b.winProbabilityPercent)}%",
                                    color = Color(0xFF93C5FD),
                                    fontSize = 10.sp,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.75f)
                                )
                                Text(
                                    text = "x${FruitRollerEngine.formatDecimal(b.effectiveMultiplier)}",
                                    color = FrGoldLight,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.8f)
                                )
                                Text(
                                    text = "+${b.netProfitCoins}",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 10.sp,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.85f)
                                )
                                Text(
                                    text = "${b.totalReturnCoins}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.85f)
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    text = "Provably Auditable Fairness: Every round uses a deterministic SHA-256 hash sealed at betting close. No user or admin can alter an active or completed round outcome.",
                    color = Color(0xFFFDE68A).copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
fun FruitRollerRoundHistoryDialog(
    recentRounds: List<FruitRollerRound>,
    config: FruitRollerConfig,
    onDismiss: () -> Unit
) {
    val fruitMap = config.fruits.associateBy { it.id }
    LuxuryGameModalShell(title = "Recent Round Results", onDismiss = onDismiss) {
        if (recentRounds.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 30.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Waiting for first completed round...", color = FrGoldLight, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(recentRounds) { _, round ->
                    val mode = round.parsedSpecialMode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF3A1707),
                        border = BorderStroke(
                            1.dp,
                            when (mode) {
                                SpecialLuckMode.SUPER_LUCK -> FrPurpleLuck
                                SpecialLuckMode.BIG_LUCK -> FrCyanLuck
                                else -> FrGoldPrimary.copy(alpha = 0.3f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Round #${round.roundNumber % 100000}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (mode != SpecialLuckMode.NONE) "${mode.label} • SHA ${round.auditHash.take(8)}" else "SHA ${round.auditHash.take(10)}",
                                    color = Color(0xFFFDE68A).copy(alpha = 0.72f),
                                    fontSize = 10.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                round.winningFruitIds.forEach { fid ->
                                    FruitVisualBadge(slot = fruitMap[fid], size = 28.dp)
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
fun FruitRollerInsufficientCoinsDialog(
    currentBalance: Long,
    onBuyCoins: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF2B1206),
            border = BorderStroke(2.dp, FrGoldPrimary)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MonetizationOn,
                    contentDescription = "Coins",
                    tint = FrGoldPrimary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Insufficient Coins",
                    color = FrGoldLight,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Your balance is ${FruitRollerEngine.formatCompactCoins(currentBalance)} coins. Recharge coins from verified Coin Sellers to continue playing Fruit Roller!",
                    color = Color(0xFFFFF3CD),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Later", color = Color(0xFFFDE68A))
                    }
                    Button(
                        onClick = onBuyCoins,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("fruit_buy_coins_dialog_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Buy Coins", color = Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerAvatarSmall(
    avatarUri: String,
    name: String,
    size: androidx.compose.ui.unit.Dp = 32.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF581C87))
            .border(1.2.dp, FrGoldPrimary, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (avatarUri.isNotBlank()) {
            AsyncImage(
                model = avatarUri,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "P",
                color = Color.White,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

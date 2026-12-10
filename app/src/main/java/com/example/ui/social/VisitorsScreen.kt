package com.example.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ProfileVisitRecord
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.example.ui.components.FramedUserAvatar
import com.example.viewmodel.SocialEconomyViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val VisitorInk = Color(0xFF161822)
private val VisitorMuted = Color(0xFF8C909E)
private val VisitorAmber = Color(0xFFE68A00)
private val VisitorOnlineGreen = Color(0xFF22C55E)

/**
 * Real Profile Visitors Screen matching Reference Screenshot 5:
 * - Clean white canvas, top bar with < back and centered bold "Visitors"
 * - Lists real Firestore `users/{uid}/visitors` joined with live `publicProfiles`
 * - Shows framed avatar, live green dot when online, display name, gender & level pills,
 *   warm amber "Visited N times", separator "•", and green "Online" / "Active within X mins" / MM/dd HH:mm
 * - Includes quick Follow / Mutual Friends (⇄) action pill on the right!
 */
@Composable
fun VisitorsScreen(
    myProfile: UserProfile,
    socialVm: SocialEconomyViewModel,
    onOpenChatWithUser: (PublicProfile) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val visitors by socialVm.myVisitors.collectAsStateWithLifecycle()
    val allProfiles by socialVm.publicProfiles.collectAsStateWithLifecycle()
    val follows by socialVm.follows.collectAsStateWithLifecycle()
    val friendships by socialVm.friendships.collectAsStateWithLifecycle()

    val profileByUid = remember(allProfiles) { allProfiles.associateBy { it.userId } }
    val followingSet = remember(follows, myProfile.userId) {
        follows.filter { it.followerUid == myProfile.userId }.map { it.targetUid }.toSet()
    }
    val followerSet = remember(follows, myProfile.userId) {
        follows.filter { it.targetUid == myProfile.userId }.map { it.followerUid }.toSet()
    }
    val mutualFriendsSet = remember(followingSet, followerSet, friendships, myProfile.userId) {
        val explicit = friendships
            .filter { myProfile.userId in it.userUids }
            .mapNotNull { f -> f.userUids.firstOrNull { it != myProfile.userId } }
            .toSet()
        explicit + followingSet.intersect(followerSet)
    }

    val dateFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.US) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("visitors_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar: < + centered "Visitors"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("visitors_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = VisitorInk,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "Visitors",
                    color = VisitorInk,
                    fontSize = 18.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            HorizontalDivider(color = Color(0xFFF2F3F7), thickness = 1.dp)

            if (visitors.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF6F0FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = Color(0xFF9333EA),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "No profile visitors yet",
                            color = VisitorInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "When people view your LALA LIVE profile, their visit count and online status will appear here in real time.",
                            color = VisitorMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(visitors, key = { it.visitorUid.ifBlank { it.id } }) { visit ->
                        val liveProfile = profileByUid[visit.visitorUid]
                        val targetPublic = liveProfile ?: PublicProfile(
                            userId = visit.visitorUid,
                            lalaId = visit.visitorLalaId,
                            displayName = visit.visitorName.ifBlank { "Lala User" },
                            avatarUri = visit.visitorAvatarUri,
                            userLevel = visit.visitorLevel,
                            vipTier = visit.visitorVipTier,
                            online = false
                        )
                        val isOnline = liveProfile?.online == true
                        val isMutual = visit.visitorUid in mutualFriendsSet
                        val isFollowing = visit.visitorUid in followingSet

                        VisitorRowItem(
                            visit = visit,
                            liveProfile = targetPublic,
                            isOnline = isOnline,
                            isMutualFriend = isMutual,
                            isFollowing = isFollowing,
                            dateFmt = dateFmt,
                            onRowClick = { onOpenChatWithUser(targetPublic) },
                            onActionClick = { socialVm.toggleFollow(myProfile, targetPublic) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitorRowItem(
    visit: ProfileVisitRecord,
    liveProfile: PublicProfile,
    isOnline: Boolean,
    isMutualFriend: Boolean,
    isFollowing: Boolean,
    dateFmt: SimpleDateFormat,
    onRowClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val isFemale = visit.visitorGender.equals("female", ignoreCase = true)
    val level = maxOf(liveProfile.userLevel, visit.visitorLevel).coerceIn(1, 100)
    val statusLabel = remember(isOnline, visit.lastVisitedAtMillis) {
        if (isOnline) {
            "Online"
        } else {
            val diffMins = ((System.currentTimeMillis() - visit.lastVisitedAtMillis) / 60_000L).coerceAtLeast(1L)
            when {
                diffMins < 60L -> "Active within $diffMins mins"
                diffMins < 24L * 60L -> "Active ${diffMins / 60L}h ago"
                visit.lastVisitedAtMillis > 0L -> dateFmt.format(Date(visit.lastVisitedAtMillis))
                else -> "Recently"
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            FramedUserAvatar(
                avatarUri = liveProfile.avatarUri ?: visit.visitorAvatarUri,
                displayName = liveProfile.displayName.ifBlank { visit.visitorName },
                frameId = liveProfile.equippedFrameId,
                frameAssetUrl = liveProfile.equippedFrameUrl,
                frameScale = liveProfile.equippedFrameScale,
                size = 54.dp,
                userLevel = level,
                vipTier = liveProfile.vipTier
            )
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(VisitorOnlineGreen)
                        .border(2.dp, Color.White, CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = liveProfile.displayName.ifBlank { visit.visitorName.ifBlank { "Lala Creator" } },
                    color = VisitorInk,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                // Gender Pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isFemale) Color(0xFFFF80B5) else Color(0xFF68B6FF)
                ) {
                    Icon(
                        imageVector = if (isFemale) Icons.Default.Female else Icons.Default.Male,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .size(11.dp)
                    )
                }

                // Level Pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFFB366FF)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "$level",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // "Visited N times • Online" (Ref 5)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Visited ${visit.visitCount.coerceAtLeast(1)} ${if (visit.visitCount == 1) "time" else "times"}",
                    color = VisitorAmber,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "•",
                    color = VisitorMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = statusLabel,
                    color = if (isOnline) VisitorOnlineGreen else VisitorMuted,
                    fontSize = 12.5.sp,
                    fontWeight = if (isOnline) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right Circle Button: ⇄ if mutual friends, + if not yet following
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isMutualFriend -> Color(0xFFF1F2F6)
                        isFollowing -> Color(0xFFF1F2F6)
                        else -> Color(0xFFF3E8FF)
                    }
                )
                .clickable(onClick = onActionClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMutualFriend) Icons.Rounded.SwapHoriz else Icons.Default.Add,
                contentDescription = if (isMutualFriend) "Mutual Friends" else "Follow",
                tint = if (isMutualFriend || isFollowing) Color(0xFF9EA2B0) else Color(0xFF9333EA),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

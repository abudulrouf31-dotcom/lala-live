package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.AppPreferences
import com.example.data.AgentProfile
import com.example.data.CountryCatalog
import com.example.data.GiftCenterItem
import com.example.data.SquarePost
import com.example.data.UserProfile
import com.example.data.level.LevelConfig
import com.example.ui.components.*
import com.example.ui.social.ProfilePhotoCropPreviewDialog
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush

private val ProfileInkDark: Color
    @Composable get() = LocalLalaBrand.current.inkPrimary
private val ProfileInkMuted: Color
    @Composable get() = LocalLalaBrand.current.inkMuted
private val ProfileSoftBg: Color
    @Composable get() = LocalLalaBrand.current.canvasBottom
private val ProfileDivider: Color
    @Composable get() = LocalLalaBrand.current.cardBorder

val LalaInterestTagCatalog = listOf(
    "Music", "Singing", "Gaming", "Travel", "Dance", "Chatting",
    "Movies", "Fitness", "Foodie", "Photography", "Live Host", "Fashion",
    "Comedy", "Cricket", "Art", "Night Owl"
)

val LalaCountryOptions = listOf(
    "PK" to "Pakistan",
    "US" to "United States",
    "PH" to "Philippines",
    "NP" to "Nepal",
    "AE" to "UAE",
    "SA" to "Saudi Arabia",
    "GB" to "United Kingdom",
    "IN" to "India",
    "ID" to "Indonesia",
    "TR" to "Turkey"
)

/**
 * Calculates live profile completeness percentage (40% base + 10% per completed field up to 100%).
 */
fun calculateProfileCompleteness(profile: UserProfile?, prefs: AppPreferences): Int {
    var score = 40
    if (!profile?.displayName.isNullOrBlank()) score += 10
    if (!profile?.avatarUri.isNullOrBlank() || prefs.profilePhotoWall.isNotEmpty()) score += 10
    if (!profile?.gender.isNullOrBlank() && profile?.gender != "unspecified") score += 10
    if (prefs.profileDob.isNotBlank()) score += 10
    if (!profile?.bio.isNullOrBlank()) score += 10
    if (prefs.profileInterestTags.isNotEmpty()) score += 10
    return score.coerceIn(40, 100)
}

fun formatPureNumericId(rawId: String?): String {
    val cleaned = rawId.orEmpty()
        .trim()
        .replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
        .removePrefix("#")
        .replace(Regex("[^a-zA-Z0-9_-]"), "")
    return cleaned.ifBlank { "5751172" }
}

fun calculateAgeFromDob(dob: String): Int {
    val year = dob.take(4).toIntOrNull() ?: return 21
    return (2026 - year).coerceIn(18, 85)
}

/**
 * Full-screen Poppo-style Personal Profile View for Lala Live (matching Reference Screenshot 3).
 * Features a full-bleed cover hero, circular avatar with golden winged LALA emblem, Online badge,
 * level pills, copyable ID, Following/Followers counts, frosted Gift Gallery bar, curved white
 * sheet with 4 icon tabs, Contribution List laurel card, photo gallery strip, and Personal Info chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserProfileDetailScreen(
    profile: UserProfile?,
    prefs: AppPreferences,
    agentProfile: AgentProfile?,
    myPosts: List<SquarePost>,
    giftCatalog: List<GiftCenterItem> = emptyList(),
    levelConfig: LevelConfig = LevelConfig(),
    onCopyMessage: (String) -> Unit,
    onToggleOnline: (Boolean) -> Unit,
    onAddPhotoToWall: (Uri) -> Unit,
    onOpenEditData: () -> Unit,
    onOpenGiftCenter: () -> Unit,
    onOpenRanking: () -> Unit,
    onOpenSocialTab: (Int) -> Unit,
    onOpenAuthentication: () -> Unit,
    onOpenMyAgency: () -> Unit,
    onOpenMedalWall: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedSubTab by remember { mutableIntStateOf(2) } // Default to Profile tab (index 2)
    var levelPopupIsWealth by remember { mutableStateOf<Boolean?>(null) }
    var showGiftWallSheet by remember { mutableStateOf(false) }

    val photoWallPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAddPhotoToWall(uri)
    }

    val displayName = profile?.displayName?.ifBlank { "Lala Creator" } ?: "Lala Creator"
    val lalaId = formatPureNumericId(profile?.lalaId)
    val isOnline = profile?.online ?: true
    val sendingLv = maxOf(profile?.userLevel ?: 1, profile?.wealthLevel ?: 1).coerceIn(1, 100)
    val charmLv = (profile?.charmLevel ?: 1).coerceIn(1, 100)
    val streamingLv = (profile?.streamingLevel ?: 1).coerceIn(1, 25)
    val followingCount = profile?.followingCount ?: 0
    val followersCount = profile?.followersCount ?: 0
    val activeCatalogCount = remember(giftCatalog) { giftCatalog.count { it.isAvailableForPurchase() }.coerceAtLeast(1) }
    val litGifts = (profile?.receivedGiftsCount ?: 0).coerceAtLeast(0)
    val gender = profile?.gender?.lowercase() ?: "female"
    val age = calculateAgeFromDob(prefs.profileDob)
    val countryCode = profile?.countryCode?.ifBlank { "PK" } ?: "PK"
    val allPhotos = remember(profile?.avatarUri, prefs.profilePhotoWall) {
        buildList {
            profile?.avatarUri?.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(prefs.profilePhotoWall.filter { it.isNotBlank() })
        }.distinct().take(6)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("user_profile_detail_screen"),
        color = LalaLuxuryColors.LavenderCanvas
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // 1. Royal Cosmic Full-Bleed Cover Hero Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF280668), Color(0xFF4C11C8), Color(0xFF1A053D))
                            )
                        )
                ) {
                    val heroImage = profile?.coverUri?.takeIf { it.isNotBlank() }
                        ?: profile?.avatarUri?.takeIf { it.isNotBlank() }
                    if (heroImage != null) {
                        LalaAsyncImage(
                            model = heroImage,
                            contentDescription = "Profile cover background",
                            contentScale = ContentScale.Crop,
                            allowRetryOnError = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    // Cosmic Royal Purple & Gold editorial scrim
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x88240658),
                                        Color(0x883A0D7A),
                                        Color(0xDD1A053B)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top Navigation Bar: Glass Back | Share + Edit Data (with red dot)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LalaGlassCircleIconButton(
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back",
                                onClick = onBack,
                                iconSize = 26.dp,
                                modifier = Modifier.testTag("profile_detail_back_btn")
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                LalaGlassCircleIconButton(
                                    icon = Icons.Outlined.Share,
                                    contentDescription = "Share profile",
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Check out $displayName (ID: $lalaId) on Lala Live!"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Lala Live Profile"))
                                    },
                                    modifier = Modifier.testTag("profile_detail_share_btn")
                                )

                                Box {
                                    LalaGlassCircleIconButton(
                                        icon = Icons.Outlined.Edit,
                                        contentDescription = "Edit Data",
                                        onClick = onOpenEditData,
                                        modifier = Modifier.testTag("profile_detail_edit_btn")
                                    )
                                    if (calculateProfileCompleteness(profile, prefs) < 100) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 6.dp, end = 6.dp)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFFF2B56))
                                                .border(1.dp, Color.White, CircleShape)
                                        )
                                    }
                                }
                            }
                        }

                        // Middle Identity Block: Online pill + Avatar with winged LALA crest + Name + Pills + Following/Followers
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Equipped Dress Store Frame + Avatar + Winged LALA Crest
                                Box(modifier = Modifier.width(114.dp).height(88.dp), contentAlignment = Alignment.CenterStart) {
                                    Box(modifier = Modifier.clickable(onClick = onOpenEditData)) {
                                        com.example.ui.components.FramedUserAvatar(
                                            avatarUri = profile?.avatarUri,
                                            displayName = displayName,
                                            frameId = profile?.equippedFrameId,
                                            frameAssetUrl = profile?.equippedFrameUrl,
                                            frameScale = profile?.equippedFrameScale ?: 1f,
                                            size = 78.dp,
                                            userLevel = profile?.wealthLevel ?: profile?.userLevel ?: 1,
                                            vipTier = profile?.vipTier ?: 0
                                        )
                                    }
                                    // Winged golden LALA badge overlapping right of avatar
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFF6A828),
                                        border = BorderStroke(2.dp, Color(0xFFFFE58F)),
                                        shadowElevation = 4.dp,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .align(Alignment.CenterEnd)
                                            .offset(x = (-4).dp, y = 4.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "LA",
                                                color = Color.White,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }

                                // Online / Offline status toggle pill
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0x4D000000),
                                    modifier = Modifier
                                        .clickable { onToggleOnline(!isOnline) }
                                        .testTag("profile_detail_online_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (isOnline) Color(0xFF39E6B0) else Color(0xFF9EA4B4))
                                        )
                                        Text(
                                            text = if (isOnline) "Online" else "Offline",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                BlueTickBadge(
                                    blueTickVerified = profile?.blueTickVerified == true,
                                    faceVerificationStatus = profile?.faceVerificationStatus,
                                    size = 20.dp
                                )
                            }

                            // Unified Wealth Level + Charm Level + ID copy pill + Face Status
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactLevelBadge(
                                    level = sendingLv,
                                    onClick = { levelPopupIsWealth = true }
                                )
                                com.example.ui.components.CompactCharmLevelBadge(
                                    level = charmLv,
                                    onClick = { levelPopupIsWealth = false }
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0x3DFFFFFF),
                                    modifier = Modifier.clickable {
                                        clipboard.setText(AnnotatedString(lalaId))
                                        onCopyMessage("Copied Lala ID: $lalaId")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "ID:$lalaId",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        BlueTickBadge(
                                            blueTickVerified = profile?.blueTickVerified == true,
                                            faceVerificationStatus = profile?.faceVerificationStatus,
                                            size = 12.dp
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Copy ID",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                                FaceVerificationStatusChip(
                                    statusCode = profile?.faceVerificationStatus,
                                    blueTickVerified = profile?.blueTickVerified == true,
                                    darkSurface = true,
                                    modifier = Modifier.clickable(onClick = onOpenAuthentication)
                                )
                            }

                            // Following · Followers Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { onOpenSocialTab(3) }
                                ) {
                                    Text("$followingCount", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Following", color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp)
                                }
                                Text("·", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { onOpenSocialTab(2) }
                                ) {
                                    Text("$followersCount", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Followers", color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp)
                                }
                            }

                            // Glowing Violet-Rimmed Gift Gallery Glass Bar (Dynamic Gift Wall)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0x4A2B096B),
                                border = BorderStroke(1.dp, Color(0x99F3A8FF)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 18.dp)
                                    .clickable { showGiftWallSheet = true }
                                    .testTag("profile_detail_gift_gallery_bar")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CardGiftcard,
                                            contentDescription = null,
                                            tint = LalaLuxuryColors.GoldBright,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Text(
                                            text = "Gift Wall",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "$litGifts received • $activeCatalogCount gifts",
                                            color = LalaLuxuryColors.GoldBright,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Curved Pearl-Lavender Content Surface with 4 Icon Sub-Tabs
            item {
                Surface(
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    color = LalaLuxuryColors.LavenderCanvas,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-16).dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 4 Labeled Icon Tab Bar
                        val tabIcons = listOf(
                            Icons.Outlined.Explore to "Moments",
                            Icons.Outlined.FavoriteBorder to "Likes",
                            Icons.Outlined.PersonOutline to "Profile",
                            Icons.Outlined.Stars to "Medals"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LalaLuxuryColors.PearlSurface)
                                .padding(top = 12.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            tabIcons.forEachIndexed { idx, (icon, desc) ->
                                val selected = selectedSubTab == idx
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable { selectedSubTab = idx }
                                        .padding(horizontal = 14.dp, vertical = 5.dp)
                                        .testTag("profile_detail_tab_$idx")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) Color(0xFFEDE2FF) else Color.Transparent,
                                        border = BorderStroke(
                                            width = 1.5.dp,
                                            color = if (selected) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.LavenderBorderStrong
                                        ),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = desc,
                                                tint = if (selected) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.InkMuted,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = desc,
                                        color = if (selected) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.InkMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(42.dp)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                            )
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = ProfileDivider)

                        when (selectedSubTab) {
                            2 -> {
                                // DEFAULT TAB: Contribution List + Photo Album Strip + Personal Information
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    // Contribution List Royal Lavender-Gold Trophy Card
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.2.dp, LalaLuxuryColors.LavenderBorderStrong),
                                        shadowElevation = 2.5.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFFF6EAFF), Color(0xFFFFEDF7))
                                                )
                                            )
                                            .clickable(onClick = onOpenRanking)
                                            .testTag("profile_contribution_list_card")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFF4A2200), modifier = Modifier.size(22.dp))
                                                }
                                                Column {
                                                    Text(
                                                        text = "Contribution List",
                                                        color = LalaLuxuryColors.InkPrimary,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 15.sp
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = "Ranked Participants: ${profile?.receivedGiftsCount ?: 0}",
                                                        color = LalaLuxuryColors.InkSecondary,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                LaurelBadge(Color(0xFFF3B73F), "1")
                                                LaurelBadge(Color(0xFF91B8D6), "2")
                                                LaurelBadge(Color(0xFFD09878), "3")
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(LalaLuxuryColors.RoyalPurple),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Horizontal Photo Strip + Glowing Purple-Gold `+` Add Tile
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(allPhotos) { photoUri ->
                                            LalaAsyncImage(
                                                model = photoUri,
                                                contentDescription = "Profile gallery photo",
                                                contentScale = ContentScale.Crop,
                                                allowRetryOnError = false,
                                                modifier = Modifier
                                                    .size(88.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .border(1.2.dp, LalaLuxuryColors.LavenderBorderStrong, RoundedCornerShape(16.dp))
                                                    .clickable(onClick = onOpenEditData)
                                            )
                                        }
                                        if (allPhotos.size < 6) {
                                            item {
                                                Box(
                                                    modifier = Modifier
                                                        .size(88.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(
                                                            Brush.linearGradient(listOf(Color(0xFFEDE2FF), Color(0xFFFCEBFF)))
                                                        )
                                                        .border(
                                                            1.4.dp,
                                                            Brush.linearGradient(listOf(LalaLuxuryColors.RoyalPurple, LalaLuxuryColors.GoldChampion)),
                                                            RoundedCornerShape(16.dp)
                                                        )
                                                        .clickable {
                                                            photoWallPicker.launch(
                                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                            )
                                                        }
                                                        .testTag("profile_detail_add_photo_btn"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Add,
                                                        contentDescription = "Add profile photo",
                                                        tint = LalaLuxuryColors.RoyalPurple,
                                                        modifier = Modifier.size(32.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Royal Personal Information Card
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = LalaLuxuryColors.PearlSurface,
                                        border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(Color(0xFF4C11C8), Color(0xFF8B1EF5), Color(0xFFD91BFF))
                                                        )
                                                    )
                                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                                            ) {
                                                Text(
                                                    text = "Personal Information",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 15.sp
                                                )
                                            }

                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    // Gender + Age Pill
                                                    val isMale = gender == "male"
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color(0xFFF4ECFF),
                                                        border = BorderStroke(0.8.dp, LalaLuxuryColors.LavenderBorder),
                                                        modifier = Modifier.clickable(onClick = onOpenEditData)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Text(
                                                                text = if (isMale) "♂" else "♀",
                                                                color = if (isMale) Color(0xFF3E7BFF) else Color(0xFFE95C8A),
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 13.sp
                                                            )
                                                            Text(
                                                                text = "$age",
                                                                color = if (isMale) Color(0xFF3E7BFF) else Color(0xFFE95C8A),
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 13.sp
                                                            )
                                                        }
                                                    }

                                                    // Country Pill
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color(0xFFF4ECFF),
                                                        border = BorderStroke(0.8.dp, LalaLuxuryColors.LavenderBorder),
                                                        modifier = Modifier.clickable(onClick = onOpenEditData)
                                                    ) {
                                                        Text(
                                                            text = "${countryFlag(profile?.countryName ?: countryCode)} $countryCode",
                                                            color = ProfileInkDark,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 13.sp,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                        )
                                                    }

                                                    // Facial Authentication Chip
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color(0xFFF4ECFF),
                                                        border = BorderStroke(0.8.dp, LalaLuxuryColors.LavenderBorder),
                                                        modifier = Modifier
                                                            .clickable(onClick = onOpenAuthentication)
                                                            .testTag("profile_detail_facial_auth_chip")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Verified,
                                                                contentDescription = null,
                                                                tint = LalaLuxuryColors.RoyalPurple,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Text(
                                                                text = "Facial Authentication",
                                                                color = ProfileInkDark,
                                                                fontWeight = FontWeight.SemiBold,
                                                                fontSize = 13.sp
                                                            )
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                                contentDescription = null,
                                                                tint = LalaLuxuryColors.RoyalPurple,
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                // Bio / Self-Introduction
                                                Text(
                                                    text = profile?.bio?.takeIf { it.isNotBlank() }
                                                        ?: "She/He was lazy and left nothing behind.",
                                                    color = ProfileInkMuted,
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 20.sp,
                                                    modifier = Modifier.clickable(onClick = onOpenEditData)
                                                )

                                                // Interest Tags if selected
                                                if (prefs.profileInterestTags.isNotEmpty()) {
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        prefs.profileInterestTags.forEach { tag ->
                                                            Surface(
                                                                shape = RoundedCornerShape(999.dp),
                                                                color = Color(0xFFEDE2FF)
                                                            ) {
                                                                Text(
                                                                    text = "# $tag",
                                                                    color = LalaLuxuryColors.RoyalPurple,
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                // Agency Info pill if present
                                                val shownAgency = agentProfile?.agencyName ?: profile?.agencyName
                                                if (!shownAgency.isNullOrBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color(0xFFFFF8E8),
                                                        border = BorderStroke(1.dp, Color(0xFFF2D492)),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable(onClick = onOpenMyAgency)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(Icons.Default.Apartment, contentDescription = null, tint = Color(0xFFD68A1E), modifier = Modifier.size(18.dp))
                                                                Spacer(Modifier.width(8.dp))
                                                                Text(
                                                                    text = "My Agency: $shownAgency (${agentProfile?.inviteCode ?: profile?.agencyCode ?: "LALA"})",
                                                                    color = Color(0xFF5A3B0D),
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFD68A1E))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Signature Royal Crowned Wave Footer Flourish
                                    Spacer(Modifier.height(4.dp))
                                    LalaLuxuryFooterWave(
                                        modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                    )
                                }
                            }

                            0 -> {
                                // Moments Tab
                                var profilePlayingVideo by remember { mutableStateOf<Pair<String, String>?>(null) }
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("My Square Moments (${myPosts.size})", color = ProfileInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    if (myPosts.isEmpty()) {
                                        Text("No Square posts shared yet. Share photos or videos from the Moments tab!", color = ProfileInkMuted, fontSize = 13.sp)
                                    } else {
                                        myPosts.take(10).forEach { post ->
                                            val validMedia = remember(post.mediaUris) { post.mediaUris.filter { it.isNotBlank() } }
                                            val isVideo = post.mediaType == "video" || post.mediaType == "reel"
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = ProfileSoftBg,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    if (post.content.isNotBlank()) {
                                                        Text(post.content, color = ProfileInkDark, fontSize = 13.sp)
                                                    }
                                                    val firstMedia = validMedia.firstOrNull()
                                                    if (!firstMedia.isNullOrBlank()) {
                                                        if (isVideo) {
                                                            com.example.ui.components.LalaVideoThumbnailCard(
                                                                videoSource = firstMedia,
                                                                badgeLabel = if (post.mediaType == "reel") "REEL" else "VIDEO",
                                                                onPlayClick = {
                                                                    profilePlayingVideo = firstMedia to post.content.take(40).ifBlank { "My Video" }
                                                                },
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(180.dp)
                                                            )
                                                        } else {
                                                            com.example.ui.components.LalaAsyncImage(
                                                                model = firstMedia,
                                                                contentDescription = "Moment photo",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(160.dp)
                                                                    .clip(RoundedCornerShape(10.dp))
                                                            )
                                                        }
                                                    }
                                                    Text("${post.likesCount} likes • ${post.commentsCount} comments", color = ProfileInkMuted, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                                profilePlayingVideo?.let { (vUrl, vTitle) ->
                                    com.example.ui.components.LalaFullScreenVideoDialog(
                                        videoUrl = vUrl,
                                        title = vTitle,
                                        onDismiss = { profilePlayingVideo = null }
                                    )
                                }
                            }

                            1 -> {
                                // Likes & Dynamic Gift Wall Tab
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("Received Gifts & Likes", color = ProfileInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Text("Total Likes: ${profile?.totalLikes ?: 0} • Gifts Received: ${profile?.receivedGiftsCount ?: 0}", color = ProfileInkMuted, fontSize = 13.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = { showGiftWallSheet = true }, shape = RoundedCornerShape(12.dp)) {
                                            Text("Open Gift Wall")
                                        }
                                        OutlinedButton(onClick = onOpenGiftCenter, shape = RoundedCornerShape(12.dp)) {
                                            Text("Gift Store")
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Clean Auto-Unlocking Level Medals Tab
                                val unlocked = remember(sendingLv, charmLv) {
                                    autoUnlockedLevelMedals(sendingLv, charmLv)
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Level Medals (${unlocked.size}/${LalaMilestoneLevelMedals.size})",
                                        color = ProfileInkDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = "Wealth Lv.$sendingLv • Charm Lv.$charmLv • Auto-unlocks at milestone levels.",
                                        color = ProfileInkMuted,
                                        fontSize = 13.sp
                                    )
                                    Button(onClick = onOpenMedalWall, shape = RoundedCornerShape(12.dp)) {
                                        Text("View Level Medals")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        levelPopupIsWealth?.let { isWealth ->
            val charmExp = maxOf(
                profile?.totalEarnedDiamonds ?: 0L,
                profile?.rewardPointsBalance ?: 0L
            ).coerceAtLeast(0L)
            LevelProgressQuickDialog(
                isWealth = isWealth,
                currentLevel = if (isWealth) sendingLv else charmLv,
                currentExp = if (isWealth) (profile?.totalGiftedCoins ?: 0L).coerceAtLeast(0L) else charmExp,
                thresholds = if (isWealth) levelConfig.effectiveWealthThresholds() else levelConfig.effectiveCharmThresholds(),
                onDismiss = { levelPopupIsWealth = null }
            )
        }

        if (showGiftWallSheet) {
            DynamicGiftWallBottomSheet(
                targetUid = profile?.userId.orEmpty(),
                displayName = displayName,
                giftCatalog = giftCatalog,
                onDismiss = { showGiftWallSheet = false }
            )
        }
    }
}

@Composable
private fun CompactLevelPill(text: String, bgColor: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = bgColor) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun LaurelBadge(color: Color, rank: String) {
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.5.dp, color),
        modifier = Modifier.size(30.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = "Rank $rank",
                tint = color,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Full-screen crisp white Poppo-style Edit Data screen (matching Reference Screenshots 4 & 5).
 * Includes asymmetrical 6-slot Photo Wall bento grid, live Profile Completeness %, Nickname,
 * Profile Link, Gender, Date of Birth, Country/Region, Self-Introduction, and Interest Tags.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditDataScreen(
    profile: UserProfile?,
    prefs: AppPreferences,
    onUpdateProfile: (name: String, bio: String, countryCode: String, countryName: String, gender: String) -> Unit,
    onUploadAvatar: (Uri) -> Unit,
    onUploadCover: ((Uri) -> Unit)? = null,
    onSaveDob: (String) -> Unit,
    onSaveInterestTags: (List<String>) -> Unit,
    onSavePhotoWall: (List<String>) -> Unit,
    onUploadPhotoWallSlot: ((Uri, Int) -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val completeness = calculateProfileCompleteness(profile, prefs)

    val currentName = profile?.displayName?.ifBlank { "Lala Creator" } ?: "Lala Creator"
    val currentBio = profile?.bio.orEmpty()
    val currentCountryCode = profile?.countryCode?.ifBlank { "PK" } ?: "PK"
    val currentCountryName = profile?.countryName?.ifBlank { "Pakistan" } ?: "Pakistan"
    val currentGender = profile?.gender?.lowercase()?.takeIf { it == "male" || it == "female" } ?: "female"
    val currentDob = prefs.profileDob.ifBlank { "2005-02-22" }
    val extraPhotos = prefs.profilePhotoWall // up to 5 extra slots (slots 1..5)
    val totalPhotosCount = (if (!profile?.avatarUri.isNullOrBlank()) 1 else 0) + extraPhotos.size

    var pendingAvatarCrop by remember { mutableStateOf<Uri?>(null) }
    var pendingCoverCrop by remember { mutableStateOf<Uri?>(null) }
    var targetWallSlot by remember { mutableIntStateOf(-1) }

    var showNicknameDialog by remember { mutableStateOf(false) }
    var showGenderDialog by remember { mutableStateOf(false) }
    var showDobDialog by remember { mutableStateOf(false) }
    var showCountryDialog by remember { mutableStateOf(false) }
    var showBioDialog by remember { mutableStateOf(false) }
    var showTagsDialog by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingAvatarCrop = uri
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingCoverCrop = uri
    }

    val wallSlotPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            if (onUploadPhotoWallSlot != null) {
                onUploadPhotoWallSlot(uri, targetWallSlot)
            } else {
                val updated = extraPhotos.toMutableList()
                if (targetWallSlot in 0 until updated.size) {
                    updated[targetWallSlot] = uri.toString()
                } else if (updated.size < 5) {
                    updated.add(uri.toString())
                }
                onSavePhotoWall(updated)
            }
        }
    }

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
            .testTag("profile_edit_data_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Pro Centered Two-Line Top Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(brand.navBarBg)
                    .padding(horizontal = 8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(48.dp)
                        .testTag("edit_data_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = ProfileInkDark,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Edit Data",
                        color = ProfileInkDark,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Profile Completeness $completeness%",
                        color = ProfileInkMuted,
                        fontSize = 13.sp
                    )
                }
            }
            HorizontalDivider(color = ProfileDivider)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                // 1. Photo Wall(X/6) Bento Grid matching Screenshot 4
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Photo Wall($totalPhotosCount/6)",
                            color = ProfileInkDark,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (onUploadCover != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(106.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFF28204B), Color(0xFF4F3B78))))
                                    .clickable {
                                        coverPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("edit_data_cover_banner_slot"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!profile?.coverUri.isNullOrBlank()) {
                                    LalaAsyncImage(
                                        model = profile!!.coverUri,
                                        contentDescription = "Profile banner cover",
                                        contentScale = ContentScale.Crop,
                                        allowRetryOnError = false,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0x88000000),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoCamera,
                                            contentDescription = "Change Banner",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (profile?.coverUri.isNullOrBlank()) "Upload Banner" else "Change Banner",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // Top Asymmetric Row: Big 2x2 Primary Avatar on Left + 2 Stacked Slots on Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Slot 0: Primary Profile Photo (weight 2f)
                            Box(
                                modifier = Modifier
                                    .weight(2f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(brand.subtleSurface)
                                    .border(1.dp, brand.cardBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("edit_data_primary_photo_slot")
                            ) {
                                if (!profile?.avatarUri.isNullOrBlank()) {
                                    LalaAsyncImage(
                                        model = profile!!.avatarUri,
                                        contentDescription = "Primary profile photo",
                                        contentScale = ContentScale.Crop,
                                        allowRetryOnError = false,
                                        fallbackContent = {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LalaAvatarBadge(name = currentName, size = 84.dp, highlightGold = true)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LalaAvatarBadge(name = currentName, size = 84.dp, highlightGold = true)
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(bottomEnd = 10.dp),
                                    color = Color(0x66000000),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "Profile",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Slots 1 & 2 Stacked on Right (weight 1f)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PhotoWallSmallSlot(
                                    uri = extraPhotos.getOrNull(0),
                                    onAddOrReplace = {
                                        targetWallSlot = 0
                                        wallSlotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onRemove = {
                                        val next = extraPhotos.toMutableList().apply { if (isNotEmpty()) removeAt(0) }
                                        onSavePhotoWall(next)
                                    }
                                )
                                PhotoWallSmallSlot(
                                    uri = extraPhotos.getOrNull(1),
                                    onAddOrReplace = {
                                        targetWallSlot = 1
                                        wallSlotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onRemove = {
                                        val next = extraPhotos.toMutableList().apply { if (size > 1) removeAt(1) }
                                        onSavePhotoWall(next)
                                    }
                                )
                            }
                        }

                        // Bottom Row: 3 Equal Square Slots (Slots 3, 4, 5)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (2..4).forEach { idx ->
                                Box(modifier = Modifier.weight(1f)) {
                                    PhotoWallSmallSlot(
                                        uri = extraPhotos.getOrNull(idx),
                                        onAddOrReplace = {
                                            targetWallSlot = idx
                                            wallSlotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        onRemove = {
                                            val next = extraPhotos.toMutableList().apply { if (size > idx) removeAt(idx) }
                                            onSavePhotoWall(next)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Soft Section Spacer Strip
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(ProfileSoftBg)
                    )
                }

                // 2. My Profile Rows matching Screenshot 5
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "My Profile",
                            color = ProfileInkDark,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        EditProfileFieldRow(
                            label = "Nickname",
                            value = currentName,
                            showInfoIcon = false,
                            showChevron = true,
                            testTag = "edit_data_nickname_row",
                            onClick = { showNicknameDialog = true }
                        )
                        EditProfileFieldRow(
                            label = "Profile Link",
                            value = "Go to Settings",
                            showInfoIcon = true,
                            showChevron = true,
                            testTag = "edit_data_profile_link_row",
                            onClick = {
                                onCopyMessage("Opening Settings for Profile Link & Privacy")
                                onOpenSettings()
                            }
                        )
                        EditProfileFieldRow(
                            label = "Gender (Male/Female)",
                            value = currentGender.replaceFirstChar { it.uppercase() },
                            showInfoIcon = true,
                            showChevron = false,
                            testTag = "edit_data_gender_row",
                            onClick = { showGenderDialog = true }
                        )
                        EditProfileFieldRow(
                            label = "Date of Birth",
                            value = currentDob,
                            showInfoIcon = false,
                            showChevron = true,
                            testTag = "edit_data_dob_row",
                            onClick = { showDobDialog = true }
                        )
                        EditProfileFieldRow(
                            label = "Country/Region",
                            value = currentCountryName,
                            showInfoIcon = true,
                            showChevron = false,
                            testTag = "edit_data_country_row",
                            onClick = { showCountryDialog = true }
                        )
                        EditProfileFieldRow(
                            label = "Self-Introduction",
                            value = currentBio.ifBlank { "Click to enter" },
                            showInfoIcon = false,
                            showChevron = true,
                            testTag = "edit_data_bio_row",
                            onClick = { showBioDialog = true }
                        )

                        // Interest Tags Header Row with Red "New" Pill Badge
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTagsDialog = true }
                                .padding(vertical = 14.dp)
                                .testTag("edit_data_interest_tags_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Interest Tags",
                                color = ProfileInkDark,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFFF63E56)
                                ) {
                                    Text(
                                        text = "New",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color(0xFFB5BAC9),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Dashed Add Tags Box matching Screenshot 5
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showTagsDialog = true }
                                .testTag("edit_data_add_tags_box")
                        ) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                drawRoundRect(
                                    color = Color(0xFFE3E6F0),
                                    cornerRadius = CornerRadius(12.dp.toPx()),
                                    style = Stroke(
                                        width = 1.4.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                    )
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp, horizontal = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (prefs.profileInterestTags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        prefs.profileInterestTags.forEach { tag ->
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xFFF2EEFF)
                                            ) {
                                                Text(
                                                    text = tag,
                                                    color = Color(0xFF6A4CE0),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "+ Add tags",
                                    color = Color(0xFF6B7080),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Add tags to find people who resonate",
                                    color = Color(0xFF9EA4B4),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // --- EDIT DIALOGS ---

    if (showNicknameDialog) {
        var draft by remember { mutableStateOf(currentName) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            title = { Text("Edit Nickname") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 40) draft = it },
                    label = { Text("Nickname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = { TextButton(onClick = { showNicknameDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onUpdateProfile(draft.trim(), currentBio, currentCountryCode, currentCountryName, currentGender)
                        }
                        showNicknameDialog = false
                    }
                ) { Text("Save") }
            }
        )
    }

    if (showGenderDialog) {
        AlertDialog(
            onDismissRequest = { showGenderDialog = false },
            title = { Text("Select Gender") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("female" to "Female", "male" to "Male").forEach { (code, label) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = {
                                if (currentGender == code) Icon(Icons.Default.Check, contentDescription = null)
                            },
                            modifier = Modifier.clickable {
                                onUpdateProfile(currentName, currentBio, currentCountryCode, currentCountryName, code)
                                showGenderDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showGenderDialog = false }) { Text("Close") } }
        )
    }

    if (showDobDialog) {
        var draftDob by remember { mutableStateOf(currentDob) }
        AlertDialog(
            onDismissRequest = { showDobDialog = false },
            title = { Text("Date of Birth (18+)") },
            text = {
                OutlinedTextField(
                    value = draftDob,
                    onValueChange = { if (it.length <= 10) draftDob = it },
                    label = { Text("YYYY-MM-DD") },
                    supportingText = { Text("Example: 2005-02-22 (Must be 18+)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = { TextButton(onClick = { showDobDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val yr = draftDob.take(4).toIntOrNull()
                        if (yr != null && yr in 1940..2008) {
                            onSaveDob(draftDob.trim())
                            showDobDialog = false
                        } else {
                            onCopyMessage("Please enter a valid 18+ date (YYYY-MM-DD)")
                        }
                    }
                ) { Text("Save") }
            }
        )
    }

    if (showCountryDialog) {
        var countryQuery by remember { mutableStateOf("") }
        val filteredCountries = remember(countryQuery) { CountryCatalog.search(countryQuery) }
        AlertDialog(
            onDismissRequest = { showCountryDialog = false },
            title = { Text("Select Country / Region (${CountryCatalog.allCountries.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = countryQuery,
                        onValueChange = { countryQuery = it },
                        placeholder = { Text("Search country or ISO code...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_country_search_input")
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(filteredCountries, key = { it.isoCode }) { info ->
                            ListItem(
                                headlineContent = { Text("${info.flag} ${info.name}") },
                                supportingContent = { Text("${info.isoCode} • ${info.currencyCode}", fontSize = 11.sp) },
                                trailingContent = {
                                    if (currentCountryCode.equals(info.isoCode, ignoreCase = true) ||
                                        currentCountryName.equals(info.name, ignoreCase = true)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                                modifier = Modifier.clickable {
                                    onUpdateProfile(currentName, currentBio, info.isoCode, info.name, currentGender)
                                    showCountryDialog = false
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCountryDialog = false }) { Text("Close") } }
        )
    }

    if (showBioDialog) {
        var draftBio by remember { mutableStateOf(currentBio) }
        AlertDialog(
            onDismissRequest = { showBioDialog = false },
            title = { Text("Self-Introduction") },
            text = {
                OutlinedTextField(
                    value = draftBio,
                    onValueChange = { if (it.length <= 240) draftBio = it },
                    label = { Text("Introduce yourself (${draftBio.length}/240)") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = { TextButton(onClick = { showBioDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(currentName, draftBio.trim(), currentCountryCode, currentCountryName, currentGender)
                        showBioDialog = false
                    }
                ) { Text("Save") }
            }
        )
    }

    if (showTagsDialog) {
        var selected by remember { mutableStateOf(prefs.profileInterestTags.toSet()) }
        AlertDialog(
            onDismissRequest = { showTagsDialog = false },
            title = { Text("Select Interest Tags (${selected.size}/8)") },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LalaInterestTagCatalog.forEach { tag ->
                        val isChosen = tag in selected
                        FilterChip(
                            selected = isChosen,
                            onClick = {
                                selected = if (isChosen) {
                                    selected - tag
                                } else if (selected.size < 8) {
                                    selected + tag
                                } else {
                                    selected
                                }
                            },
                            label = { Text(tag) }
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showTagsDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveInterestTags(selected.toList())
                        showTagsDialog = false
                    }
                ) { Text("Save Tags") }
            }
        )
    }

    pendingAvatarCrop?.let { uri ->
        ProfilePhotoCropPreviewDialog(
            imageUri = uri,
            isCover = false,
            onDismiss = { pendingAvatarCrop = null },
            onConfirm = { confirmedUri ->
                onUploadAvatar(confirmedUri)
                pendingAvatarCrop = null
            }
        )
    }

    pendingCoverCrop?.let { uri ->
        ProfilePhotoCropPreviewDialog(
            imageUri = uri,
            isCover = true,
            onDismiss = { pendingCoverCrop = null },
            onConfirm = { confirmedUri ->
                onUploadCover?.invoke(confirmedUri)
                pendingCoverCrop = null
            }
        )
    }
}

@Composable
private fun PhotoWallSmallSlot(
    uri: String?,
    onAddOrReplace: () -> Unit,
    onRemove: () -> Unit
) {
    val brand = LocalLalaBrand.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(brand.subtleSurface)
            .border(1.dp, brand.cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onAddOrReplace),
        contentAlignment = Alignment.Center
    ) {
        if (!uri.isNullOrBlank()) {
            LalaAsyncImage(
                model = uri,
                contentDescription = "Photo wall item",
                contentScale = ContentScale.Crop,
                allowRetryOnError = false,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0x88000000))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove photo",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add photo",
                tint = Color(0xFFCDD2DF),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun EditProfileFieldRow(
    label: String,
    value: String,
    showInfoIcon: Boolean,
    showChevron: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                color = ProfileInkDark,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (showInfoIcon) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = Color(0xFF9EA4B4),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.widthIn(max = 180.dp)
        ) {
            Text(
                text = value,
                color = Color(0xFF7D8393),
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color(0xFFB5BAC9),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

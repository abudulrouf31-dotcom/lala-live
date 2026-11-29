package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.AppPreferences
import com.example.data.*
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.ui.components.*
import com.example.ui.theme.LocalLalaBrand
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class ProfileDestination {
    SETTINGS, REWARD, RANK, STORE, INVITE, MEDAL_WALL,
    WALLET_COINS, WALLET_POINTS, VIP,
    AGENT_CENTER, AGENT_ADD_HOST, AGENT_INVITE, COINS_TRADING, AGENT_RANKING,
    STREAMER_CENTER, HELP_CENTER, WATCH_HISTORY, GUARDIAN, LEVEL,
    BAG, AUTHENTICATION, FOLLOW_US, CEO_CONTROL_ROOM,
    ENTERPRISE_DASHBOARD, COIN_SELLER_PORTAL, BD_PORTAL, HOST_PORTAL,
    SOCIAL_HUB, MY_AGENCY, GIFT_CENTER, CALL_HISTORY, COSMETICS_CENTER
}

private val MeCanvasBg = LalaLuxuryColors.LavenderCanvas
private val MeInkDark = LalaLuxuryColors.InkPrimary
private val MeInkMuted = LalaLuxuryColors.InkMuted
private val MeDivider = LalaLuxuryColors.LavenderBorder.copy(alpha = 0.7f)

/**
 * Refined, compact & smooth Poppo-style "Me" tab for Lala Live.
 * - Pure numeric ID (no "LL" prefix)
 * - Crisp, readable name, level pills, and slightly spaced metallic VIP badge
 * - Profile completeness alert automatically hides once profile reaches 100%
 * - Smooth pastel Coins (3D star coin) & Points (3D $ coin) cards
 * - Compact gold VIP strip + floating 2x4 icon grid + sleek rounded safety/promo poster
 * - Preserves 100% of CEO Panel, Admin/Manager, Coin Seller, Agency, Host, and Social features.
 */
@Composable
fun ProfileScreen(
    profile: UserProfile?,
    prefs: AppPreferences = AppPreferences(),
    effectiveCoins: Long,
    effectivePoints: Long,
    agentProfile: AgentProfile?,
    activeBanners: List<PromoBanner> = emptyList(),
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create(),
    isCeo: Boolean,
    myStaffRole: StaffRole? = null,
    myCoinSeller: CoinSeller? = null,
    myHostRecord: HostRecord? = null,
    levelConfig: LevelConfig = LevelConfig(),
    onCopyMessage: (String) -> Unit,
    onUpdateProfile: (String, String, String, String, String) -> Unit,
    onUploadAvatar: (Uri) -> Unit = {},
    onUploadCover: (Uri) -> Unit = {},
    onUpdatePrivacyAndOnline: (String?, Boolean?) -> Unit = { _, _ -> },
    onOpenSocialTab: (Int) -> Unit = {},
    onOpenProfileDetail: () -> Unit = {},
    onOpenEditData: () -> Unit = {},
    onNavigate: (ProfileDestination) -> Unit
) {
    val brand = LocalLalaBrand.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val levelSnapshot = remember(profile?.totalGiftedCoins, levelConfig.thresholds) {
        LevelProgressionEngine.calculateProgress(
            totalGiftedCoins = profile?.totalGiftedCoins ?: 0L,
            thresholds = levelConfig.thresholds
        )
    }
    val displayUserLevel = maxOf(profile?.userLevel ?: 1, levelSnapshot.level).coerceIn(1, 100)
    val vipActive = (profile?.vipTier ?: 0) > 0 &&
        ((profile?.vipExpiresAtMillis ?: 0L) == 0L || (profile?.vipExpiresAtMillis ?: 0L) > System.currentTimeMillis())

    var showQrModal by remember { mutableStateOf(false) }
    var visitorsPopup by remember { mutableStateOf(false) }
    var showZeroToleranceReader by remember { mutableStateOf(false) }

    val displayName = profile?.displayName?.ifBlank { "Lala Creator" } ?: "Lala Creator"
    val numericId = formatPureNumericId(profile?.lalaId)
    val completeness = calculateProfileCompleteness(profile, prefs)
    val totalPoints = effectivePoints

    if (showZeroToleranceReader) {
        LegalPolicyReaderScreen(
            section = LegalPolicySection.TERMS_OF_SERVICE,
            policy = legalPolicy,
            onBack = { showZeroToleranceReader = false }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LalaLuxuryColors.LavenderPageBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("profile_me_screen"),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // 1. Royal Purple → Electric Magenta Wave Header: "Me" + Crowned LaLa Logo + Share/QR/Settings
            item {
                LalaRoyalWaveHeader(bottomCornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Me",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(Color.White, LalaLuxuryColors.GoldBright)))
                            )
                        }

                        LalaCrownedLogoMark(compact = true)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val shareText = "Follow $displayName (ID: $numericId) on LALA LIVE! Level $displayUserLevel"
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "LALA LIVE Profile")
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Profile"))
                                    }.onFailure {
                                        clipboard.setText(AnnotatedString(shareText))
                                        onCopyMessage("Profile link copied to clipboard")
                                    }
                                },
                                modifier = Modifier.size(40.dp).testTag("profile_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share Profile",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { showQrModal = true },
                                modifier = Modifier.size(40.dp).testTag("profile_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCodeScanner,
                                    contentDescription = "QR Scanner",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = { onNavigate(ProfileDestination.SETTINGS) },
                                modifier = Modifier.size(40.dp).testTag("profile_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Luminous Pearl-Lavender Profile Identity Card (Golden-halo Avatar + Name + VIP + Sending & Streaming Levels + Numeric ID)
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = LalaLuxuryColors.PearlSurface,
                    border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .clickable(onClick = onOpenProfileDetail)
                        .testTag("profile_me_identity_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Golden-Halo Avatar with overlapping Purple Edit Pencil
                        Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier.size(78.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                FramedUserAvatar(
                                    avatarUri = profile?.avatarUri,
                                    displayName = displayName,
                                    frameId = profile?.equippedFrameId,
                                    frameAssetUrl = profile?.equippedFrameUrl,
                                    frameScale = profile?.equippedFrameScale,
                                    size = 60.dp,
                                    userLevel = displayUserLevel,
                                    vipTier = if (vipActive) (profile?.vipTier ?: 0) else 0
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(LalaLuxuryColors.RoyalPurple, LalaLuxuryColors.NeonMagenta)))
                                    .border(1.5.dp, Color.White, CircleShape)
                                    .clickable(onClick = onOpenEditData),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Profile",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            // Line 1: Crisp Name + Flag + Metallic Gold VIP badge
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = displayName,
                                    color = MeInkDark,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (profile?.hasActiveBlueTick() == true) {
                                    Spacer(Modifier.width(4.dp))
                                    BlueTickBadge(
                                        blueTickVerified = true,
                                        faceVerificationStatus = profile.faceVerificationStatus,
                                        size = 17.dp
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = countryFlag(profile?.countryName ?: profile?.countryCode ?: "PK"),
                                    fontSize = 14.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                if ((profile?.vipTier ?: 0) > 0) {
                                    CompactVipTierBadge(
                                        vipTier = profile?.vipTier ?: 0,
                                        active = vipActive,
                                        onClick = { onNavigate(ProfileDestination.VIP) }
                                    )
                                } else {
                                    CompactVipBadge(vipTier = 0)
                                }
                            }

                            // Line 2: Sending Level (1–100) + Streaming Level (1–25) ONLY
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactLevelBadge(
                                    level = displayUserLevel,
                                    customArtworkUrl = levelConfig.customBadgeUrls[displayUserLevel.toString()],
                                    onClick = { onNavigate(ProfileDestination.LEVEL) }
                                )
                                CompactStreamingLevelBadge(
                                    streamingLevel = (profile?.streamingLevel ?: 1).coerceIn(1, 25),
                                    onClick = { onNavigate(ProfileDestination.LEVEL) }
                                )
                            }

                            // Verified Identity Badges (Coin Seller, Official Host, Agency, BD, Custom CEO Badges)
                            val officialBadges = remember(profile) {
                                profile?.let { CeoAdminEconomyEngine.resolveDisplayBadges(it) }.orEmpty()
                            }
                            if (officialBadges.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.testTag("profile_verified_badges_row")
                                ) {
                                    officialBadges.take(3).forEach { badge ->
                                        val label = "${badge.emoji} ${badge.name}"
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF1A1407),
                                            border = BorderStroke(0.8.dp, Color(0xFFD4AF37))
                                        ) {
                                            Text(
                                                text = label,
                                                color = Color(0xFFF5D061),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Line 3: Pure Numeric ID + Blue Tick + Copy Icon + Face Status Chip
                            if (!profile?.equippedIdFrameId.isNullOrBlank() || !profile?.equippedIdFrameUrl.isNullOrBlank()) {
                                com.example.ui.components.FramedUserIdPill(
                                    lalaId = numericId,
                                    idFrameId = profile?.equippedIdFrameId,
                                    idFrameUrl = profile?.equippedIdFrameUrl,
                                    blueTickVerified = profile?.hasActiveBlueTick() == true,
                                    modifier = Modifier.testTag("profile_numeric_id_copy"),
                                    onClick = {
                                        clipboard.setText(AnnotatedString(numericId))
                                        onCopyMessage("Copied ID: $numericId")
                                    }
                                )
                            } else Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(numericId))
                                        onCopyMessage("Copied ID: $numericId")
                                    }
                                    .padding(vertical = 1.dp)
                                    .testTag("profile_numeric_id_copy")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(17.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFA799CC)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "ID",
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = numericId,
                                    color = LalaLuxuryColors.InkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                BlueTickBadge(
                                    blueTickVerified = profile?.blueTickVerified == true,
                                    faceVerificationStatus = profile?.faceVerificationStatus,
                                    size = 14.dp
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy ID",
                                    tint = LalaLuxuryColors.RoyalPurple.copy(alpha = 0.7f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Profile",
                            tint = LalaLuxuryColors.RoyalPurple.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 2a. AI Face Verification & Blue Tick Status Banner
            item {
                FaceVerificationProfileBanner(
                    statusCode = profile?.faceVerificationStatus,
                    blueTickVerified = profile?.blueTickVerified == true,
                    faceRegistrationBlocked = profile?.faceRegistrationBlocked == true,
                    onOpenFaceVerification = { onNavigate(ProfileDestination.AUTHENTICATION) },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // 2b. Sleek Compact Level 1–100 Progress Strip (tappable -> 100-Badge Gallery)
            item {
                val nf = remember { NumberFormat.getNumberInstance(Locale.US) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(0.8.dp, Color(levelSnapshot.tier.borderHex).copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable { onNavigate(ProfileDestination.LEVEL) }
                        .testTag("profile_level_progress_strip")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactLevelBadge(
                                    level = displayUserLevel,
                                    customArtworkUrl = levelConfig.customBadgeUrls[displayUserLevel.toString()]
                                )
                                Text(
                                    text = LevelProgressionEngine.badgeTitleForLevel(displayUserLevel),
                                    color = MeInkDark,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (levelSnapshot.isMaxLevel) {
                                    "MAX Lv.100"
                                } else {
                                    "${nf.format(levelSnapshot.remainingCoinsToNext)} coins to Lv.${levelSnapshot.level + 1}"
                                },
                                color = Color(0xFF6366F1),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { levelSnapshot.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(levelSnapshot.tier.primaryHex),
                            trackColor = Color(0xFFE9ECF5)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Streaming Level ${profile?.streamingLevel ?: 1} • ${profile?.validStreamingMinutes ?: 0}m live",
                                color = MeInkMuted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "My Frames & Entry Effects →",
                                color = Color(0xFF7C3AED),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onNavigate(ProfileDestination.COSMETICS_CENTER) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("profile_open_cosmetics_btn")
                            )
                        }
                    }
                }
            }

            // 3. Soft Pink Profile Completeness Banner — COMPLETELY HIDES when 100% completed!
            if (completeness < 100) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFCEBF2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clickable(onClick = onOpenEditData)
                            .testTag("profile_completeness_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFD93561)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PriorityHigh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            Text(
                                text = "Your profile currently is $completeness% completed. Polishing it up will make it easier to make friends.",
                                color = Color(0xFFC92C58),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }

            // 4. Smooth Compact 4-Column Social Counters (Friends | Following | Followers | Visitors)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    listOf(
                        Triple("Friends", profile?.friendsCount ?: 0, 1),
                        Triple("Following", profile?.followingCount ?: 0, 3),
                        Triple("Followers", profile?.followersCount ?: 0, 2),
                        Triple("Visitors", profile?.visitorsCount ?: 0, -1)
                    ).forEach { (label, count, targetTab) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (targetTab >= 0) onOpenSocialTab(targetTab) else visitorsPopup = true
                                }
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                .testTag("me_stat_${label.lowercase()}")
                        ) {
                            Text(
                                text = "$count",
                                color = MeInkDark,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = label,
                                color = MeInkMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }

            // 5. Luxury Gold Coins & Ruby-Diamond Points Wallet Cards
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmoothPastelWalletCard(
                        title = "Coins",
                        amount = "$effectiveCoins",
                        gradientColors = listOf(Color(0xFFFFF8D6), Color(0xFFFFDE6B)),
                        borderColor = Color(0xFFFFC131),
                        isCoinsStar = true,
                        testTag = "profile_coins_card",
                        onClick = { onNavigate(ProfileDestination.WALLET_COINS) },
                        modifier = Modifier.weight(1f)
                    )
                    SmoothPastelWalletCard(
                        title = "Points",
                        amount = "$totalPoints",
                        gradientColors = listOf(Color(0xFFFFF2F8), Color(0xFFFFD4EA)),
                        borderColor = Color(0xFFFF9BD0),
                        isCoinsStar = false,
                        testTag = "profile_points_card",
                        onClick = { onNavigate(ProfileDestination.WALLET_POINTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 6. Luxury Royal "LaLa Live • Dream Bigger • Earn More" & Zero-Tolerance Carousel
            item {
                MeSmoothPosterCarousel(
                    activeBanners = activeBanners,
                    onOpenZeroTolerance = { showZeroToleranceReader = true },
                    onOpenBannerTarget = { target ->
                        when (target.lowercase()) {
                            "vip" -> onNavigate(ProfileDestination.VIP)
                            "store" -> onNavigate(ProfileDestination.STORE)
                            "agent" -> onNavigate(ProfileDestination.AGENT_CENTER)
                            else -> onNavigate(ProfileDestination.REWARD)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }

            // 7. Executive & Role Portals (CEO Super Admin / Coin Seller side-by-side luxury cards + Host / BD)
            val hasStaffPortal = isCeo || (myStaffRole?.active == true && myStaffRole.enabledCount() > 0)
            if (hasStaffPortal || myCoinSeller?.active == true || myHostRecord != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val showBothPrimary = hasStaffPortal && myCoinSeller?.active == true
                        if (showBothPrimary) {
                            val staffTitle = if (isCeo) "CEO Super Admin\nControl Room" else "${StaffRoleType.fromCode(myStaffRole?.role ?: "moderator").displayName}\nControl Room"
                            val staffSub = if (isCeo) "Manage • Monitor • Control" else "${myStaffRole?.enabledCount() ?: 0}/14 modules"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(1.2.dp, LalaLuxuryColors.GoldChampion),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(82.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Brush.linearGradient(listOf(Color(0xFF390B9E), Color(0xFF6B14EC), Color(0xFF280668))))
                                        .clickable { onNavigate(ProfileDestination.ENTERPRISE_DASHBOARD) }
                                        .testTag("profile_ceo_super_admin_card")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color(0xFF3E1800), modifier = Modifier.size(21.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(staffTitle, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp, lineHeight = 13.5.sp, maxLines = 2)
                                            Text(staffSub, color = LalaLuxuryColors.GoldBright, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = LalaLuxuryColors.GoldBright, modifier = Modifier.size(16.dp))
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(1.2.dp, Color(0xFFFFC131)),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(82.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Brush.linearGradient(listOf(Color(0xFFFFF5C7), Color(0xFFFFDE6B))))
                                        .clickable { onNavigate(ProfileDestination.COIN_SELLER_PORTAL) }
                                        .testTag("profile_coin_seller_portal_card")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE68A00)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.PointOfSale, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Official Coin Seller\n(${myCoinSeller?.sellerCode})", color = Color(0xFF2E1600), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, lineHeight = 13.5.sp, maxLines = 2)
                                            Text("Stock • Recharge • Users", color = Color(0xFF6B3E00), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF6B3E00), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        } else {
                            if (hasStaffPortal) {
                                val staffTitle = if (isCeo) {
                                    "CEO Super Admin Control Room"
                                } else {
                                    "${StaffRoleType.fromCode(myStaffRole?.role ?: "moderator").displayName} Control Room"
                                }
                                val staffSub = if (isCeo) {
                                    "14 Modules • Policy Manager • Users • Agencies • Economy"
                                } else {
                                    "${myStaffRole?.enabledCount() ?: 0}/14 authorized staff modules"
                                }
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(1.2.dp, LalaLuxuryColors.GoldChampion),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { onNavigate(ProfileDestination.ENTERPRISE_DASHBOARD) }
                                        .testTag("profile_ceo_super_admin_card")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF2B0770), Color(0xFF6814EC), Color(0xFF42107C))
                                                )
                                            )
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color(0xFF3E1800), modifier = Modifier.size(20.dp))
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(staffTitle, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                                            Text(staffSub, color = LalaLuxuryColors.GoldBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = LalaLuxuryColors.GoldBright, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            if (myCoinSeller?.active == true) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(1.2.dp, Color(0xFFFFC131)),
                                    shadowElevation = 3.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Brush.horizontalGradient(listOf(Color(0xFFFFF6D1), Color(0xFFFFE17D))))
                                        .clickable { onNavigate(ProfileDestination.COIN_SELLER_PORTAL) }
                                        .testTag("profile_coin_seller_portal_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.PointOfSale, contentDescription = null, tint = Color(0xFFC27200), modifier = Modifier.size(22.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Official Coin Seller Portal (${myCoinSeller.sellerCode})", color = Color(0xFF2E1600), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                            Text("Stock: ${myCoinSeller.coinBalance} Coins • Recharge Users", color = Color(0xFF6B3E00), fontSize = 11.sp)
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFC27200), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        if (myHostRecord != null || myStaffRole?.role == StaffRoleType.BD_MANAGER.code) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (myHostRecord != null) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = LalaLuxuryColors.PearlSurface,
                                        border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onNavigate(ProfileDestination.HOST_PORTAL) }
                                            .testTag("profile_host_portal_card")
                                    ) {
                                        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = Color(0xFFFF2E93), modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Host Portal", color = MeInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        }
                                    }
                                }
                                if (myStaffRole?.role == StaffRoleType.BD_MANAGER.code) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = LalaLuxuryColors.PearlSurface,
                                        border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onNavigate(ProfileDestination.BD_PORTAL) }
                                            .testTag("profile_bd_portal_card")
                                    ) {
                                        Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Handshake, contentDescription = null, tint = Color(0xFF1EC8B5), modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("BD Portal", color = MeInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8. Luxury Gold VIP Strip + Pearl-White Floating 2x4 Quick Action Tile Grid
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, Color(0xFFFFD15C)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFFFF4D1), Color(0xFFFFDF8E))))
                            .clickable { onNavigate(ProfileDestination.VIP) }
                            .testTag("profile_vip_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(21.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3E2200)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WorkspacePremium,
                                        contentDescription = null,
                                        tint = LalaLuxuryColors.GoldBright,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = "VIP",
                                    color = Color(0xFF3E2200),
                                    fontWeight = FontWeight.Black,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if ((profile?.vipTier ?: 0) > 0) {
                                        "Tier ${profile?.vipTier} Privileges"
                                    } else {
                                        "Get VIP & Enjoy Privileges"
                                    },
                                    color = Color(0xFF5A370A),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "View",
                                    color = Color(0xFF5A370A),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color(0xFF5A370A),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // 2x3 Pearl-Lavender Tactile Tile Grid
                    val row1 = listOf(
                        MeQuickIcon("Reward", Icons.Default.CardGiftcard, Color(0xFFFF2E7A), null, ProfileDestination.REWARD),
                        MeQuickIcon("Rank", Icons.Default.EmojiEvents, Color(0xFFFFA524), null, ProfileDestination.RANK),
                        MeQuickIcon("Store", Icons.Default.ShoppingBag, Color(0xFF2B7BFF), null, ProfileDestination.STORE)
                    )
                    val row2 = listOf(
                        MeQuickIcon("Invite", Icons.Default.MarkEmailUnread, Color(0xFF7B19F0), "Reward: $2", ProfileDestination.INVITE),
                        MeQuickIcon("Guardian", Icons.Default.VerifiedUser, Color(0xFF14C2B2), null, ProfileDestination.GUARDIAN),
                        MeQuickIcon("Medal Wall", Icons.Default.Stars, Color(0xFFFF961A), null, ProfileDestination.MEDAL_WALL)
                    )

                    listOf(row1, row2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                SmoothQuickActionTile(
                                    item = item,
                                    onClick = { onNavigate(item.destination) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 9. Pearl-Lavender Card 1: Top Agent Option + Streamer Center
            item {
                val agentTrailing = when {
                    agentProfile?.agentPrivilegeActive == true && agentProfile.agentPrivilegeStatus == "active" ->
                        "${agentProfile.commissionRate}% • Active"
                    agentProfile?.agentPrivilegeStatus == "suspended" -> "Suspended"
                    agentProfile != null -> agentProfile.status.replaceFirstChar { it.uppercase() }
                    isCeo -> "CEO Control"
                    else -> "Apply"
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LalaLuxuryColors.PearlSurface,
                    border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MeCompactMenuRow(
                            label = "Agent",
                            icon = Icons.Default.AccountTree,
                            iconTint = LalaLuxuryColors.RoyalPurple,
                            iconFilled = true,
                            trailingText = agentTrailing,
                            testTag = "profile_menu_agent_top",
                            onClick = { onNavigate(ProfileDestination.AGENT_CENTER) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Streamer Center",
                            icon = Icons.Default.Videocam,
                            iconTint = LalaLuxuryColors.NeonMagenta,
                            iconFilled = true,
                            testTag = "profile_menu_streamer_center",
                            onClick = { onNavigate(ProfileDestination.STREAMER_CENTER) }
                        )
                    }
                }
            }

            // 10. Pearl-Lavender Card 2: Services Menu (Help Center, Watch History, Level, Bag, My Agency, Authentication, Follow Us)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LalaLuxuryColors.PearlSurface,
                    border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MeCompactMenuRow(
                            label = "Help Center",
                            icon = Icons.Default.SupportAgent,
                            iconTint = LalaLuxuryColors.RoyalPurple,
                            iconFilled = true,
                            trailingText = "24h",
                            testTag = "profile_menu_help_center",
                            onClick = { onNavigate(ProfileDestination.HELP_CENTER) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Watch History",
                            icon = Icons.Outlined.Schedule,
                            iconTint = Color(0xFF4F66F5),
                            iconFilled = true,
                            testTag = "profile_menu_watch_history",
                            onClick = { onNavigate(ProfileDestination.WATCH_HISTORY) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Level",
                            icon = Icons.Outlined.WorkspacePremium,
                            iconTint = LalaLuxuryColors.ElectricViolet,
                            iconFilled = true,
                            testTag = "profile_menu_level",
                            onClick = { onNavigate(ProfileDestination.LEVEL) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Bag",
                            icon = Icons.Outlined.Backpack,
                            iconTint = Color(0xFF7B19F0),
                            iconFilled = true,
                            testTag = "profile_menu_bag",
                            onClick = { onNavigate(ProfileDestination.BAG) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "My Agency",
                            icon = Icons.Outlined.PersonPin,
                            iconTint = Color(0xFF6B18F0),
                            iconFilled = true,
                            trailingText = agentProfile?.agencyName ?: profile?.agencyName,
                            testTag = "profile_my_agency_btn",
                            onClick = { onNavigate(ProfileDestination.MY_AGENCY) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Authentication",
                            icon = Icons.Outlined.Verified,
                            iconTint = Color(0xFF3E7BFF),
                            iconFilled = true,
                            testTag = "profile_menu_authentication",
                            onClick = { onNavigate(ProfileDestination.AUTHENTICATION) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Follow Us",
                            icon = Icons.Default.Favorite,
                            iconTint = LalaLuxuryColors.RoyalPurple,
                            iconFilled = true,
                            showSocialBadges = true,
                            testTag = "profile_menu_follow_us",
                            onClick = { onNavigate(ProfileDestination.FOLLOW_US) }
                        )
                    }
                }
            }

            // 11. Pearl-Lavender Card 3: Social, Gifts, Calls, Coin Sellers & AI Studio
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LalaLuxuryColors.PearlSurface,
                    border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MeCompactMenuRow(
                            label = "Official Coin Sellers",
                            icon = Icons.Outlined.PointOfSale,
                            iconTint = Color(0xFFD68A1E),
                            iconFilled = true,
                            testTag = "profile_menu_official_coin_sellers",
                            onClick = { onNavigate(ProfileDestination.COIN_SELLER_PORTAL) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Friends Hub & Requests",
                            icon = Icons.Outlined.People,
                            iconTint = Color(0xFF28B5D2),
                            iconFilled = true,
                            testTag = "profile_social_hub_btn",
                            onClick = { onNavigate(ProfileDestination.SOCIAL_HUB) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Gift Center",
                            icon = Icons.Outlined.CardGiftcard,
                            iconTint = Color(0xFFFF2E93),
                            iconFilled = true,
                            testTag = "profile_gift_center_btn",
                            onClick = { onNavigate(ProfileDestination.GIFT_CENTER) }
                        )
                        HorizontalDivider(color = MeDivider, modifier = Modifier.padding(horizontal = 14.dp))
                        MeCompactMenuRow(
                            label = "Call Logs",
                            icon = Icons.Outlined.Call,
                            iconTint = Color(0xFF28A96B),
                            iconFilled = true,
                            testTag = "profile_call_history_btn",
                            onClick = { onNavigate(ProfileDestination.CALL_HISTORY) }
                        )
                    }
                }
            }
        }
    }

    // QR Code Modal (pure numeric ID)
    if (showQrModal) {
        AlertDialog(
            onDismissRequest = { showQrModal = false },
            title = { Text("My Lala Live QR Card") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(160.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = "Profile QR Code",
                                modifier = Modifier.size(120.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(displayName, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    LalaIdPill(lalaId = numericId, onCopied = onCopyMessage)
                }
            },
            confirmButton = { Button(onClick = { showQrModal = false }) { Text("Done") } }
        )
    }

    if (visitorsPopup) {
        AlertDialog(
            onDismissRequest = { visitorsPopup = false },
            title = { Text("Profile Visitors") },
            text = {
                Text(
                    text = "You have ${profile?.visitorsCount ?: 0} recent profile visitors. Upgrade to VIP to unlock full visitor insights and live presence alerts.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            dismissButton = { TextButton(onClick = { visitorsPopup = false }) { Text("Close") } },
            confirmButton = {
                Button(onClick = {
                    visitorsPopup = false
                    onNavigate(ProfileDestination.VIP)
                }) { Text("View VIP") }
            }
        )
    }
}

@Composable
private fun CompactVipBadge(vipTier: Int) {
    val active = vipTier > 0
    Box(modifier = Modifier.padding(end = 2.dp)) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Transparent,
            modifier = Modifier
                .height(17.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.horizontalGradient(
                        if (active) listOf(Color(0xFFF2C66D), Color(0xFFD99A32))
                        else listOf(Color(0xFFD5D9E3), Color(0xFFB9BFCD))
                    )
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Diamond,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = if (active) "VIP$vipTier" else "VIP",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 2.dp, y = 3.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(Color(0xFFFF3B5C))
        )
    }
}

/**
 * Luxury 70.dp Coins (stacked 3D gold coins) & Points (faceted ruby-pink diamond) wallet card
 * matching the royal reference design.
 */
@Composable
private fun SmoothPastelWalletCard(
    title: String,
    amount: String,
    gradientColors: List<Color>,
    borderColor: Color = Color(0xFFFFD15C),
    isCoinsStar: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, borderColor),
        shadowElevation = 3.dp,
        modifier = modifier
            .height(70.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(gradientColors))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left 3D Gold Coin Stack or Faceted Ruby-Pink Diamond
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (isCoinsStar) {
                        // 3D Gold Coin Stack
                        val coinBrush = Brush.horizontalGradient(listOf(Color(0xFFD97706), Color(0xFFFFE57F), Color(0xFFF59E0B)))
                        listOf(0.76f, 0.58f, 0.40f).forEachIndexed { i, ry ->
                            drawOval(
                                brush = coinBrush,
                                topLeft = Offset(w * 0.14f, h * ry),
                                size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.24f)
                            )
                            drawOval(
                                color = Color(0xFFFFF7CC),
                                topLeft = Offset(w * 0.14f, h * ry),
                                size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.24f),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        // Top glossy coin face
                        drawOval(
                            brush = Brush.radialGradient(listOf(Color(0xFFFFF5B8), Color(0xFFFFC131), Color(0xFFD97706))),
                            topLeft = Offset(w * 0.14f, h * 0.22f),
                            size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.24f)
                        )
                    } else {
                        // Faceted Ruby-Pink 3D Diamond
                        val topPath = Path().apply {
                            moveTo(w * 0.24f, h * 0.18f)
                            lineTo(w * 0.76f, h * 0.18f)
                            lineTo(w * 0.94f, h * 0.42f)
                            lineTo(w * 0.06f, h * 0.42f)
                            close()
                        }
                        drawPath(
                            topPath,
                            brush = Brush.verticalGradient(listOf(Color(0xFFFFA8DC), Color(0xFFFF2E93)))
                        )
                        val bottomPath = Path().apply {
                            moveTo(w * 0.06f, h * 0.42f)
                            lineTo(w * 0.94f, h * 0.42f)
                            lineTo(w * 0.50f, h * 0.88f)
                            close()
                        }
                        drawPath(
                            bottomPath,
                            brush = Brush.verticalGradient(listOf(Color(0xFFFF1E86), Color(0xFFBA0B66)))
                        )
                        // Center specular facet
                        val centerFacet = Path().apply {
                            moveTo(w * 0.34f, h * 0.42f)
                            lineTo(w * 0.66f, h * 0.42f)
                            lineTo(w * 0.50f, h * 0.86f)
                            close()
                        }
                        drawPath(centerFacet, color = Color.White.copy(alpha = 0.24f))
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    color = MeInkDark,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = amount,
                    color = MeInkDark,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MeInkDark.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private data class MeQuickIcon(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val badgeText: String?,
    val destination: ProfileDestination
)

/**
 * Elevated pearl-white lavender-bordered quick-action tile matching the Me reference grid.
 */
@Composable
private fun SmoothQuickActionTile(
    item: MeQuickIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = LalaLuxuryColors.PearlSurface,
            border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .testTag("shortcut_${item.label.lowercase().replace(" ", "_")}")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(item.color.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = item.color,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Text(
                    text = item.label,
                    color = MeInkDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        if (item.badgeText != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFFF2B56),
                border = BorderStroke(1.dp, Color.White),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-4).dp)
            ) {
                Text(
                    text = item.badgeText,
                    color = Color.White,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun MeSmoothPosterCarousel(
    activeBanners: List<PromoBanner>,
    onOpenZeroTolerance: () -> Unit,
    onOpenBannerTarget: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalPages = 2 + activeBanners.size.coerceAtMost(4)
    val pagerState = rememberPagerState(pageCount = { totalPages })

    LaunchedEffect(totalPages) {
        if (totalPages > 1) {
            while (true) {
                delay(4500L)
                val next = (pagerState.currentPage + 1) % totalPages
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, Color(0x99FFE6A3)),
        shadowElevation = 5.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .testTag("profile_poster_carousel")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> {
                        // Signature Royal "LaLa Live • Dream Bigger • Earn More" Banner
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF420DC2), Color(0xFF8C1CF7), Color(0xFFE01FFF))
                                    )
                                )
                                .clickable { onOpenBannerTarget("reward") }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(LalaLuxuryColors.GoldGradient)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Campaign, contentDescription = null, tint = Color(0xFF4A2000), modifier = Modifier.size(24.dp))
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "LaLa Live",
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Dream Bigger • Earn More",
                                        color = LalaLuxuryColors.GoldBright,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = LalaLuxuryColors.RoyalPurple,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                    1 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF1D1E8C), Color(0xFF2E1065), Color(0xFF5D13E8))
                                    )
                                )
                                .clickable(onClick = onOpenZeroTolerance)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "STOP",
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.8.sp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFE63946)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PanTool,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "AND LEARN ABOUT OFFICIAL ZERO TOLERANCE POLICY",
                                        color = Color(0xFFE6EAFF),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x2EFFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Zero Tolerance Safety Policy",
                                        tint = LalaLuxuryColors.GoldBright,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        val banner = activeBanners[page - 2]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF5D13E8), Color(0xFFD91BFF))
                                    )
                                )
                                .clickable { onOpenBannerTarget(banner.actionTarget) }
                        ) {
                            if (!banner.mediaUrl.isNullOrBlank()) {
                                LalaAsyncImage(
                                    model = banner.mediaUrl,
                                    contentDescription = banner.title.ifBlank { "Promotional banner" },
                                    contentScale = ContentScale.Crop,
                                    allowRetryOnError = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = banner.title,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (banner.subtitle.isNotBlank()) {
                                        Text(
                                            text = banner.subtitle,
                                            color = Color(0xFFF3EBFF),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (totalPages > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(totalPages) { idx ->
                        Box(
                            modifier = Modifier
                                .size(width = if (pagerState.currentPage == idx) 12.dp else 4.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pagerState.currentPage == idx) LalaLuxuryColors.GoldBright else Color.White.copy(alpha = 0.45f)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MeCompactMenuRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    iconFilled: Boolean = false,
    trailingText: String? = null,
    showSocialBadges: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (iconFilled) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                color = MeInkDark,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    color = MeInkMuted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showSocialBadges) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF0000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF111111)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1877F2)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("f", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = LalaLuxuryColors.RoyalPurple.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

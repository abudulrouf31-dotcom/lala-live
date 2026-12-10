package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Male
import androidx.compose.material.icons.filled.Female
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.AppPreferences
import com.example.data.AgentProfile
import com.example.data.CoinSeller
import com.example.data.DefaultLegalPolicies
import com.example.data.HostRecord
import com.example.data.LegalPolicyConfig
import com.example.data.PromoBanner
import com.example.data.StaffRole
import com.example.data.UserProfile
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.FramedUserAvatar
import com.example.ui.components.countryFlag
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.text.NumberFormat
import java.util.Locale

enum class ProfileDestination {
    SETTINGS, REWARD, RANK, STORE, INVITE, MEDAL_WALL,
    WALLET_COINS, WALLET_POINTS, VIP,
    AGENT_CENTER, AGENT_ADD_HOST, AGENT_INVITE, COINS_TRADING, AGENT_RANKING,
    STREAMER_CENTER, HELP_CENTER, WATCH_HISTORY, GUARDIAN, LEVEL,
    BAG, AUTHENTICATION, FOLLOW_US,
    COIN_SELLER_PORTAL, BD_PORTAL, HOST_PORTAL,
    SOCIAL_HUB, MY_AGENCY, GIFT_CENTER, CALL_HISTORY, COSMETICS_CENTER,
    DEVICE_MANAGEMENT, CUSTOMER_SERVICE, FANS_CLUB, GAMES, EVENT_CENTER, SELLING_COINS,
    ADMIN_PANEL, OWNER_UNLIMITED_COINS, OWNER_CHANGE_ID, PAYROLL
}

private enum class ComingSoonFeature(
    val title: String,
    val subtitle: String,
    val detail: String
) {
    VIP(
        title = "VIP Privileges",
        subtitle = "King of Kings & Royal Tiers",
        detail = "Official VIP tiers, exclusive entry effects, and royal room privileges are being prepared and will launch soon."
    ),
    GUARDIAN(
        title = "Guardian System",
        subtitle = "Official Purchasable Room Guardians",
        detail = "Purchasable Silver, Gold, and Royal Guardian badges with room protection and entry spotlights are coming soon."
    ),
    SUPPORT_FUND(
        title = "Support Fund",
        subtitle = "Agency & Creator Growth Fund",
        detail = "The official LALA LIVE Support Fund program for agencies and top hosts is coming soon."
    )
}

private val MePrimaryInk: Color
    @Composable get() = LocalLalaBrand.current.inkPrimary
private val MeMutedInk: Color
    @Composable get() = LocalLalaBrand.current.inkMuted

/**
 * Clean, silky-smooth reference-matched "Me" tab for LALA LIVE:
 * - Soft pastel-mist profile header (Avatar + Display Name + Flag/Gender/Wealth/Charm pills + Copyable Numeric ID)
 * - 4-column social counters (Friends | Follow | Followers | Visitors)
 * - Gold "King of Kings" VIP banner (Coming Soon)
 * - Crystal-clear dual Coins (Recharge) & Gems/Points (Withdraw) cards
 * - Dynamic smooth Promo Banner slot (supports uploaded remote banners + default $27 Invite banner)
 * - Card 1: 2x4 glossy colorful services (Task, Level, Fans Club, Game, Backpack, Dress Store, Host Center, Event Center)
 * - Card 2: Business & Agency tools (Agent, Add hosts, Invite agents, Selling coins, Device, Support fund [Coming Soon])
 * - Card 3: Utility & Support (VIP [Coming Soon], Guardian [Coming Soon], Real person detection -> Face Verification,
 *           Help & Feedback -> CEO/Admin Panel, Customer Service [24 hours] -> Hired CS Team, Setting)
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
    myPayrollAgent: com.example.data.payroll.PayrollAgentRecord? = null,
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
    // Keep signature backwards-compatible with MainActivity.
    @Suppress("UNUSED_EXPRESSION")
    legalPolicy; myStaffRole; myHostRecord
    @Suppress("UNUSED_EXPRESSION")
    onUpdateProfile; onUploadAvatar; onUploadCover; onUpdatePrivacyAndOnline; onOpenEditData

    val isApprovedAgent = isCeo ||
        agentProfile?.status.equals("approved", ignoreCase = true) ||
        profile?.agentActive == true ||
        profile?.role.equals("agency_owner", ignoreCase = true) ||
        profile?.role.equals("agent", ignoreCase = true)
    val isActiveCoinSeller = isCeo ||
        myCoinSeller?.active == true ||
        profile?.coinSellerActive == true
    val isAuthorizedPayroll = isCeo || myPayrollAgent?.active == true
    val hasJoinedAgency = !profile?.hostAgencyUid.isNullOrBlank()

    val clipboard = LocalClipboardManager.current
    val levelSnapshot = remember(profile?.totalGiftedCoins, levelConfig.thresholds) {
        LevelProgressionEngine.calculateProgress(
            totalGiftedCoins = profile?.totalGiftedCoins ?: 0L,
            thresholds = levelConfig.thresholds
        )
    }
    val displayUserLevel = maxOf(profile?.userLevel ?: 1, levelSnapshot.level).coerceIn(1, 100)
    val streamingLevel = (profile?.streamingLevel ?: 1).coerceIn(1, 25)
    val displayAge = remember(prefs.profileDob) {
        val yearMatch = Regex("(19\\d{2}|20\\d{2})").find(prefs.profileDob)?.value?.toIntOrNull()
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        if (yearMatch != null && yearMatch in 1940..(currentYear - 18)) {
            (currentYear - yearMatch).coerceIn(18, 99)
        } else {
            24
        }
    }
    val displayName = profile?.displayName?.ifBlank { "Lala Creator" } ?: "Lala Creator"
    val numericId = formatPureNumericId(profile?.lalaId)
    val formattedCoins = remember(effectiveCoins) {
        NumberFormat.getIntegerInstance(Locale.US).format(effectiveCoins)
    }
    val formattedPoints = remember(effectivePoints) {
        NumberFormat.getIntegerInstance(Locale.US).format(effectivePoints)
    }

    var comingSoonFeature by remember { mutableStateOf<ComingSoonFeature?>(null) }
    var visitorsPopup by remember { mutableStateOf(false) }
    var levelProgressDialogIsWealth by remember { mutableStateOf<Boolean?>(null) }
    val brand = LocalLalaBrand.current
    val canvasBrush = lalaScreenCanvasBrush()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        // Ambient LALA Pro header halo (Obsidian Indigo & Champagne Gold / Alabaster Pearl)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to brand.accentPrimary.copy(alpha = if (brand.isDark) 0.24f else 0.14f),
                        0.50f to brand.gold.copy(alpha = if (brand.isDark) 0.08f else 0.06f),
                        1.0f to Color.Transparent
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("profile_me_screen"),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            // 1. Clean Top Profile Header (Avatar + Bold Name + Flag/Level Pills + Numeric ID + Chevron)
            item(key = "me_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .clickable(onClick = onOpenProfileDetail)
                        .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 8.dp)
                        .testTag("profile_me_identity_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FramedUserAvatar(
                        avatarUri = profile?.avatarUri,
                        displayName = displayName,
                        frameId = profile?.equippedFrameId,
                        frameAssetUrl = profile?.equippedFrameUrl,
                        frameScale = profile?.equippedFrameScale,
                        size = 66.dp,
                        userLevel = displayUserLevel,
                        vipTier = 0
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = displayName,
                                color = brand.inkPrimary,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (profile?.hasActiveBlueTick() == true) {
                                BlueTickBadge(
                                    blueTickVerified = true,
                                    faceVerificationStatus = profile.faceVerificationStatus,
                                    size = 18.dp
                                )
                            }
                        }

                        // User's Selected Country Flag + Tiny Compact Gender/Age Pill + Sleek Wealth & Charm Badges
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val resolvedCountry = profile?.countryCode?.takeIf { it.isNotBlank() }
                                ?: profile?.countryName?.takeIf { it.isNotBlank() }
                                ?: "PK"
                            Text(
                                text = com.example.data.CountryCatalog.flagFor(resolvedCountry),
                                fontSize = 15.sp
                            )

                            val isFemale = profile?.gender?.equals("female", ignoreCase = true) == true
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isFemale) Color(0xFFFF74AE) else Color(0xFF66B2FF),
                                modifier = Modifier.height(17.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFemale) Icons.Default.Female else Icons.Default.Male,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(9.5.dp)
                                    )
                                    Text(
                                        text = "$displayAge",
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            com.example.ui.components.CompactLevelBadge(
                                level = displayUserLevel,
                                onClick = { levelProgressDialogIsWealth = true }
                            )

                            com.example.ui.components.CompactCharmLevelBadge(
                                level = (profile?.charmLevel ?: 0).coerceAtLeast(1),
                                onClick = { levelProgressDialogIsWealth = false }
                            )
                        }

                        // Copyable Numeric ID
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(numericId))
                                    onCopyMessage("Copied ID: $numericId")
                                }
                                .padding(vertical = 1.dp)
                                .testTag("profile_numeric_id_copy")
                        ) {
                            Text(
                                text = "ID: $numericId",
                                color = brand.inkMuted,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy ID",
                                tint = brand.inkMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open Profile",
                        tint = brand.inkMuted,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // 2. Clean 4-Column Social Counters (Friends | Follow | Followers | Visitors)
            item(key = "me_social_counters") {
                val visitorsCount = profile?.visitorsCount ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MeSocialStatColumn(
                        count = profile?.friendsCount ?: 0,
                        label = "Friends",
                        testTag = "me_stat_friends",
                        onClick = { onOpenSocialTab(0) },
                        modifier = Modifier.weight(1f)
                    )
                    MeSocialStatColumn(
                        count = profile?.followingCount ?: 0,
                        label = "Follow",
                        testTag = "me_stat_following",
                        onClick = { onOpenSocialTab(1) },
                        modifier = Modifier.weight(1f)
                    )
                    MeSocialStatColumn(
                        count = profile?.followersCount ?: 0,
                        label = "Followers",
                        testTag = "me_stat_followers",
                        onClick = { onOpenSocialTab(2) },
                        modifier = Modifier.weight(1f)
                    )
                    MeSocialStatColumn(
                        count = visitorsCount,
                        label = "Visitors",
                        badgeText = if (visitorsCount > 0) "+${minOf(visitorsCount, 99)}" else null,
                        testTag = "me_stat_visitors",
                        onClick = { onOpenSocialTab(4) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Compact Luxury Gold "King of Kings" VIP Strip (Coming Soon)
            item(key = "me_vip_bar") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF1A130C), Color(0xFF4A351C), Color(0xFF8C6630))
                            )
                        )
                        .clickable { onNavigate(ProfileDestination.VIP) }
                        .testTag("profile_vip_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MeDiamondVipEmblem(modifier = Modifier.size(32.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "King of Kings",
                                color = Color(0xFFFFF2D1),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Become and enjoy exclusive privileges",
                                color = Color(0xFFE6D0A1),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFF6D57E), Color(0xFFDDA137))
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Activate",
                                color = Color(0xFF3A2305),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            // 4. LALA Pro Coins (Recharge) & Diamonds (Withdraw) Dual Cards
            item(key = "me_wallet_cards") {
                val coinCardGrad = if (brand.isDark) {
                    listOf(Color(0xFF282012), Color(0xFF1A150D))
                } else {
                    listOf(Color(0xFFFFFAEB), Color(0xFFFFF2CF))
                }
                val coinBalanceColor = if (brand.isDark) Color(0xFFF7D47A) else Color(0xFF9C5905)
                val coinBorderColor = if (brand.isDark) Color(0xFFE8BE63).copy(alpha = 0.28f) else Color(0xFFE8BE63).copy(alpha = 0.45f)

                val gemCardGrad = if (brand.isDark) {
                    listOf(Color(0xFF1D1836), Color(0xFF141126))
                } else {
                    listOf(Color(0xFFF4F1FF), Color(0xFFECE5FF))
                }
                val gemBalanceColor = if (brand.isDark) Color(0xFFD8CCFF) else Color(0xFF4F34C6)
                val gemBorderColor = if (brand.isDark) brand.accentPrimary.copy(alpha = 0.34f) else brand.accentPrimary.copy(alpha = 0.24f)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MeWalletActionCard(
                        balanceText = formattedCoins,
                        balanceColor = coinBalanceColor,
                        actionLabel = "Recharge",
                        cardGradient = coinCardGrad,
                        borderColor = coinBorderColor,
                        buttonGradient = listOf(Color(0xFFF3C669), Color(0xFFD99526)),
                        watermarkTint = Color(0x1EE8BE63),
                        isGemStyle = false,
                        leadingIcon = { MeGoldCoinIcon(size = 34.dp) },
                        testTag = "profile_coins_card",
                        onClick = { onNavigate(ProfileDestination.WALLET_COINS) },
                        modifier = Modifier.weight(1f)
                    )

                    MeWalletActionCard(
                        balanceText = formattedPoints,
                        balanceColor = gemBalanceColor,
                        actionLabel = "Withdraw",
                        cardGradient = gemCardGrad,
                        borderColor = gemBorderColor,
                        buttonGradient = listOf(brand.accentPrimary, brand.accentSecondary),
                        watermarkTint = brand.accentPrimary.copy(alpha = 0.14f),
                        isGemStyle = true,
                        leadingIcon = { MeFacetedGemIcon(size = 34.dp) },
                        testTag = "profile_points_card",
                        onClick = { onNavigate(ProfileDestination.WALLET_POINTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 5. Smooth Dynamic Promo Banner Slot
            item(key = "me_promo_banner") {
                MeSmoothDynamicPromoBanner(
                    activeBanners = activeBanners,
                    onOpenInvite = { onNavigate(ProfileDestination.INVITE) },
                    onOpenBannerTarget = { target ->
                        when (target.lowercase()) {
                            "vip" -> onNavigate(ProfileDestination.VIP)
                            "store" -> onNavigate(ProfileDestination.STORE)
                            "agent" -> onNavigate(ProfileDestination.AGENT_CENTER)
                            "invite" -> onNavigate(ProfileDestination.INVITE)
                            "ranking" -> onNavigate(ProfileDestination.RANK)
                            else -> onNavigate(ProfileDestination.REWARD)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // 6. Pro Services Card #1: 2x4 Glossy Services Grid
            item(key = "me_card_services") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = brand.cardSurface,
                    border = BorderStroke(0.9.dp, brand.cardBorder),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.TASK,
                                label = "Task",
                                testTagName = "me_tile_task",
                                onClick = { onNavigate(ProfileDestination.REWARD) },
                                modifier = Modifier.weight(1f)
                            )
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.LEVEL,
                                label = "Level",
                                testTagName = "me_tile_level",
                                onClick = { onNavigate(ProfileDestination.LEVEL) },
                                modifier = Modifier.weight(1f)
                            )
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.FANS_CLUB,
                                label = "Fans Club",
                                testTagName = "me_tile_fans_club",
                                onClick = { onNavigate(ProfileDestination.FANS_CLUB) },
                                modifier = Modifier.weight(1f)
                            )
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.GAME,
                                label = "Game",
                                testTagName = "me_tile_game",
                                onClick = { onNavigate(ProfileDestination.GAMES) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.BACKPACK,
                                label = "Backpack",
                                testTagName = "me_tile_backpack",
                                onClick = { onNavigate(ProfileDestination.BAG) },
                                modifier = Modifier.weight(1f)
                            )
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.DRESS_STORE,
                                label = "Dress Store",
                                testTagName = "me_tile_dress_store",
                                onClick = { onNavigate(ProfileDestination.STORE) },
                                modifier = Modifier.weight(1f)
                            )
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.HOST_CENTER,
                                label = "Host Center",
                                testTagName = "me_tile_host_center",
                                onClick = { onNavigate(ProfileDestination.STREAMER_CENTER) },
                                modifier = Modifier.weight(1f)
                            )
                            MeColorfulServiceTile(
                                kind = MeColorfulIconKind.EVENT_CENTER,
                                label = "Event Center",
                                showBadgeDot = true,
                                testTagName = "me_tile_event_center",
                                onClick = { onNavigate(ProfileDestination.EVENT_CENTER) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 7. Pro Business & Agency Card #2
            if (isApprovedAgent) {
                item(key = "me_card_business") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = brand.cardSurface,
                        border = BorderStroke(0.9.dp, brand.cardBorder),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.AGENT,
                                    label = "Agent",
                                    testTagName = "me_tile_agent",
                                    onClick = { onNavigate(ProfileDestination.AGENT_CENTER) },
                                    modifier = Modifier.weight(1f)
                                )
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.ADD_HOSTS,
                                    label = "Add hosts",
                                    testTagName = "me_tile_add_hosts",
                                    onClick = { onNavigate(ProfileDestination.AGENT_ADD_HOST) },
                                    modifier = Modifier.weight(1f)
                                )
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.INVITE_AGENTS,
                                    label = "Invite agents",
                                    testTagName = "me_tile_invite_agents",
                                    onClick = { onNavigate(ProfileDestination.AGENT_INVITE) },
                                    modifier = Modifier.weight(1f)
                                )
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.SELLING_COINS,
                                    label = "Selling coins",
                                    testTagName = "me_tile_selling_coins",
                                    onClick = { onNavigate(ProfileDestination.SELLING_COINS) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth()) {
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.DEVICE,
                                    label = "Device",
                                    testTagName = "me_tile_device",
                                    onClick = { onNavigate(ProfileDestination.DEVICE_MANAGEMENT) },
                                    modifier = Modifier.weight(1f)
                                )
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.SUPPORT_FUND,
                                    label = "Support fund",
                                    testTagName = "me_tile_support_fund",
                                    onClick = { comingSoonFeature = ComingSoonFeature.SUPPORT_FUND },
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCeo) {
                                    MeOutlineServiceTile(
                                        kind = MeLineIconKind.OWNER_COINS,
                                        label = "Owner Coins",
                                        pillTag = "Unlimited",
                                        testTagName = "me_tile_owner_coins",
                                        onClick = { onNavigate(ProfileDestination.OWNER_UNLIMITED_COINS) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    MeOutlineServiceTile(
                                        kind = MeLineIconKind.OWNER_CHANGE_ID,
                                        label = "Change ID",
                                        pillTag = "Owner",
                                        testTagName = "me_tile_change_id",
                                        onClick = { onNavigate(ProfileDestination.OWNER_CHANGE_ID) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else if (isActiveCoinSeller) {
                item(key = "me_card_coin_seller") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = brand.cardSurface,
                        border = BorderStroke(0.9.dp, brand.cardBorder),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 9.dp)
                        ) {
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.SELLING_COINS,
                                label = "Selling coins",
                                testTagName = "me_tile_selling_coins",
                                onClick = { onNavigate(ProfileDestination.SELLING_COINS) },
                                modifier = Modifier.weight(1f)
                            )
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.DEVICE,
                                label = "Device",
                                testTagName = "me_tile_device",
                                onClick = { onNavigate(ProfileDestination.DEVICE_MANAGEMENT) },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 8. Pro Utility & Support Card #3
            item(key = "me_card_utilities") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = brand.cardSurface,
                    border = BorderStroke(0.9.dp, brand.cardBorder),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.VIP,
                                label = "VIP",
                                testTagName = "me_tile_vip",
                                onClick = { onNavigate(ProfileDestination.VIP) },
                                modifier = Modifier.weight(1f)
                            )
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.GUARDIAN,
                                label = "Guardian",
                                testTagName = "me_tile_guardian",
                                onClick = { comingSoonFeature = ComingSoonFeature.GUARDIAN },
                                modifier = Modifier.weight(1f)
                            )
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.JOIN_AGENCY,
                                label = if (hasJoinedAgency || isApprovedAgent) "My Agency" else "Join agency",
                                testTagName = "me_tile_my_agency",
                                onClick = { onNavigate(ProfileDestination.MY_AGENCY) },
                                modifier = Modifier.weight(1f)
                            )
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.REAL_PERSON,
                                label = "Real person\ndetection",
                                testTagName = "me_tile_real_person_detection",
                                onClick = { onNavigate(ProfileDestination.AUTHENTICATION) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.HELP_FEEDBACK,
                                label = "Help &\nFeedback",
                                testTagName = "me_tile_help_feedback",
                                onClick = { onNavigate(ProfileDestination.HELP_CENTER) },
                                modifier = Modifier.weight(1f)
                            )
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.CUSTOMER_SERVICE,
                                label = "Customer\nService",
                                pillTag = "24 hours",
                                testTagName = "me_tile_customer_service",
                                onClick = { onNavigate(ProfileDestination.CUSTOMER_SERVICE) },
                                modifier = Modifier.weight(1f)
                            )
                            MeOutlineServiceTile(
                                kind = MeLineIconKind.SETTING,
                                label = "Setting",
                                testTagName = "me_tile_setting",
                                onClick = { onNavigate(ProfileDestination.SETTINGS) },
                                modifier = Modifier.weight(1f)
                            )
                            if (isCeo || myStaffRole?.active == true) {
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.ADMIN_PANEL,
                                    label = "Admin\nPanel",
                                    pillTag = if (isCeo) "CEO" else "Control",
                                    testTagName = "profile_open_admin_panel_card",
                                    onClick = { onNavigate(ProfileDestination.ADMIN_PANEL) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else if (!isApprovedAgent && !isActiveCoinSeller) {
                                MeOutlineServiceTile(
                                    kind = MeLineIconKind.DEVICE,
                                    label = "Device",
                                    testTagName = "me_tile_device",
                                    onClick = { onNavigate(ProfileDestination.DEVICE_MANAGEMENT) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                        if (isAuthorizedPayroll || ((isCeo || myStaffRole?.active == true) && !isApprovedAgent && !isActiveCoinSeller)) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                if (isAuthorizedPayroll) {
                                    MeOutlineServiceTile(
                                        kind = MeLineIconKind.PAYROLL,
                                        label = "Payroll",
                                        pillTag = if (myPayrollAgent?.onlineGrabbing == true) "Online" else "Orders",
                                        testTagName = "me_tile_payroll",
                                        onClick = { onNavigate(ProfileDestination.PAYROLL) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if ((isCeo || myStaffRole?.active == true) && !isApprovedAgent && !isActiveCoinSeller) {
                                    MeOutlineServiceTile(
                                        kind = MeLineIconKind.DEVICE,
                                        label = "Device",
                                        testTagName = "me_tile_device",
                                        onClick = { onNavigate(ProfileDestination.DEVICE_MANAGEMENT) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val usedSlots = (if (isAuthorizedPayroll) 1 else 0) +
                                    (if ((isCeo || myStaffRole?.active == true) && !isApprovedAgent && !isActiveCoinSeller) 1 else 0)
                                repeat((4 - usedSlots).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Coming Soon Modal for VIP, Guardian, and Support Fund
    comingSoonFeature?.let { feature ->
        MeComingSoonDialog(
            feature = feature,
            onDismiss = { comingSoonFeature = null }
        )
    }

    // Visitors Summary Dialog
    if (visitorsPopup) {
        AlertDialog(
            onDismissRequest = { visitorsPopup = false },
            title = { Text("Profile Visitors", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your profile has ${profile?.visitorsCount ?: 0} recorded visitors. Keep streaming and sharing moments to attract more fans!"
                )
            },
            confirmButton = {
                TextButton(onClick = { visitorsPopup = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Exact 0%–100% Wealth / Charm Level Progress Popup
    levelProgressDialogIsWealth?.let { isWealth ->
        val charmExp = maxOf(
            profile?.totalEarnedDiamonds ?: 0L,
            profile?.rewardPointsBalance ?: 0L
        ).coerceAtLeast(0L)
        LevelProgressQuickDialog(
            isWealth = isWealth,
            currentLevel = if (isWealth) displayUserLevel else (profile?.charmLevel ?: 1).coerceAtLeast(1),
            currentExp = if (isWealth) (profile?.totalGiftedCoins ?: 0L).coerceAtLeast(0L) else charmExp,
            thresholds = if (isWealth) levelConfig.effectiveWealthThresholds() else levelConfig.effectiveCharmThresholds(),
            onOpenFullDetails = { onNavigate(ProfileDestination.LEVEL) },
            onDismiss = { levelProgressDialogIsWealth = null }
        )
    }
}

@Composable
private fun MeSocialStatColumn(
    count: Int,
    label: String,
    badgeText: String? = null,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "$count",
                color = MePrimaryInk,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFFFF4D7D),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 22.dp, y = (-8).dp)
                ) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = LocalLalaBrand.current.inkSecondary,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1
        )
    }
}

@Composable
private fun MeWalletActionCard(
    balanceText: String,
    balanceColor: Color,
    actionLabel: String,
    cardGradient: List<Color>,
    borderColor: Color,
    buttonGradient: List<Color>,
    watermarkTint: Color,
    isGemStyle: Boolean,
    leadingIcon: @Composable () -> Unit,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(86.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(cardGradient))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        // Subtle embossed coin or faceted gem corner watermark matching close-up screenshot
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.84f
            val cy = size.height * 0.92f
            val r = size.height * 0.52f
            if (isGemStyle) {
                val poly = androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r * 0.88f, cy - r * 0.35f)
                    lineTo(cx + r * 0.72f, cy + r * 0.65f)
                    lineTo(cx - r * 0.72f, cy + r * 0.65f)
                    lineTo(cx - r * 0.88f, cy - r * 0.35f)
                    close()
                }
                drawPath(path = poly, color = watermarkTint)
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(cx, cy - r),
                    end = Offset(cx, cy + r * 0.65f),
                    strokeWidth = 2f
                )
            } else {
                drawCircle(
                    color = watermarkTint,
                    radius = r,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.32f),
                    radius = r * 0.74f,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                leadingIcon()

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(buttonGradient))
                        .padding(horizontal = 14.dp, vertical = 5.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = balanceText,
                color = balanceColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        }
    }
}

@Composable
private fun MeComingSoonDialog(
    feature: ComingSoonFeature,
    onDismiss: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val icon = when (feature) {
        ComingSoonFeature.VIP -> Icons.Rounded.WorkspacePremium
        ComingSoonFeature.GUARDIAN -> Icons.Rounded.Shield
        ComingSoonFeature.SUPPORT_FUND -> Icons.Rounded.VolunteerActivism
    }
    val accent = when (feature) {
        ComingSoonFeature.VIP -> brand.gold
        ComingSoonFeature.GUARDIAN -> brand.accentPrimary
        ComingSoonFeature.SUPPORT_FUND -> Color(0xFF0EA5E9)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = brand.cardSurface,
            border = BorderStroke(1.dp, brand.cardBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("coming_soon_dialog_${feature.name.lowercase()}")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = feature.title,
                        tint = accent,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = brand.gold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = brand.gold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "COMING SOON",
                            color = brand.gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp
                        )
                    }
                }

                Text(
                    text = feature.title,
                    color = brand.inkPrimary,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = feature.subtitle,
                    color = accent,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = feature.detail,
                    color = brand.inkMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = brand.accentPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("coming_soon_dismiss_btn")
                ) {
                    Text(
                        text = "Got It",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

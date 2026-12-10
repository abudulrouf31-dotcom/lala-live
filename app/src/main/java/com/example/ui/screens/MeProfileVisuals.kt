package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.MonetizationOn
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PromoBanner
import com.example.ui.components.LalaAsyncImage
import com.example.ui.theme.LocalLalaBrand
import kotlinx.coroutines.delay

internal enum class MeColorfulIconKind {
    TASK, LEVEL, FANS_CLUB, GAME, BACKPACK, DRESS_STORE, HOST_CENTER, EVENT_CENTER
}

internal enum class MeLineIconKind {
    AGENT, ADD_HOSTS, INVITE_AGENTS, SELLING_COINS, DEVICE, SUPPORT_FUND,
    OWNER_COINS, OWNER_CHANGE_ID,
    VIP, GUARDIAN, JOIN_AGENCY, REAL_PERSON, HELP_FEEDBACK, CUSTOMER_SERVICE, SETTING, ADMIN_PANEL, PAYROLL
}

/**
 * Glossy 3D-styled faceted golden diamond emblem for the "King of Kings" VIP strip.
 */
@Composable
internal fun MeDiamondVipEmblem(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * 0.22f, h * 0.14f)
            lineTo(w * 0.78f, h * 0.14f)
            lineTo(w * 0.96f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.90f)
            lineTo(w * 0.04f, h * 0.40f)
            close()
        }
        drawPath(
            path = outer,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFF1C7), Color(0xFFE3A857), Color(0xFF8B561B)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        val topCrown = Path().apply {
            moveTo(w * 0.22f, h * 0.14f)
            lineTo(w * 0.78f, h * 0.14f)
            lineTo(w * 0.66f, h * 0.40f)
            lineTo(w * 0.34f, h * 0.40f)
            close()
        }
        drawPath(
            path = topCrown,
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFBF0), Color(0xFFF3C67C)))
        )
        val centerFacet = Path().apply {
            moveTo(w * 0.34f, h * 0.40f)
            lineTo(w * 0.66f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.90f)
            close()
        }
        drawPath(
            path = centerFacet,
            brush = Brush.verticalGradient(listOf(Color(0xFFF7CE88), Color(0xFFB5762C)))
        )
        drawPath(
            path = outer,
            color = Color(0xFFFFE7AE).copy(alpha = 0.7f),
            style = Stroke(width = w * 0.03f)
        )
    }
}

/**
 * Glossy 3D Gold Coin with embossed 'C' matching the Coins / Recharge wallet card.
 */
@Composable
internal fun MeGoldCoinIcon(size: Dp = 36.dp) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.linearGradient(
                    listOf(Color(0xFFFFF08A), Color(0xFFFFC125), Color(0xFFE08800)),
                    start = Offset(0f, 0f),
                    end = Offset(this.size.width, this.size.height)
                ),
                radius = r
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFEC75), Color(0xFFF8B319)),
                    center = Offset(r * 0.85f, r * 0.8f),
                    radius = r * 0.9f
                ),
                radius = r * 0.78f
            )
            drawCircle(
                color = Color(0xFFFFF8C4).copy(alpha = 0.75f),
                radius = r * 0.78f,
                style = Stroke(width = r * 0.09f)
            )
        }
        Text(
            text = "C",
            color = Color(0xFFB46300),
            fontSize = (size.value * 0.52f).sp,
            fontWeight = FontWeight.Black
        )
    }
}

/**
 * Glossy 3D Faceted Pink-Magenta Crystal Gem matching the Withdraw wallet card close-up.
 */
@Composable
internal fun MeFacetedGemIcon(size: Dp = 36.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.50f
        val cy = h * 0.50f
        val outer = Path().apply {
            moveTo(w * 0.50f, h * 0.04f)
            lineTo(w * 0.88f, h * 0.25f)
            lineTo(w * 0.94f, h * 0.54f)
            lineTo(w * 0.78f, h * 0.84f)
            lineTo(w * 0.50f, h * 0.96f)
            lineTo(w * 0.22f, h * 0.84f)
            lineTo(w * 0.06f, h * 0.54f)
            lineTo(w * 0.12f, h * 0.25f)
            close()
        }
        drawPath(
            path = outer,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFFB8F0), Color(0xFFE127D6), Color(0xFF9C12C8)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        // Bright upper-left diamond highlight facet
        val topLeftFacet = Path().apply {
            moveTo(w * 0.50f, h * 0.04f)
            lineTo(w * 0.12f, h * 0.25f)
            lineTo(w * 0.28f, h * 0.48f)
            lineTo(cx, cy)
            close()
        }
        drawPath(
            path = topLeftFacet,
            brush = Brush.linearGradient(listOf(Color(0xFFFFEEFB), Color(0xFFFF9CE8)))
        )
        // Bright top-right highlight facet
        val topRightFacet = Path().apply {
            moveTo(w * 0.50f, h * 0.04f)
            lineTo(w * 0.88f, h * 0.25f)
            lineTo(w * 0.72f, h * 0.48f)
            lineTo(cx, cy)
            close()
        }
        drawPath(
            path = topRightFacet,
            brush = Brush.linearGradient(listOf(Color(0xFFFFD8F7), Color(0xFFF366E8)))
        )
        // Center star table facet
        val centerFacet = Path().apply {
            moveTo(w * 0.50f, h * 0.22f)
            lineTo(w * 0.74f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.76f)
            lineTo(w * 0.26f, h * 0.48f)
            close()
        }
        drawPath(
            path = centerFacet,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFFD0F8), Color(0xFFE630DF), Color(0xFFB314C7))
            )
        )
        // Crisp internal facet specular lines
        val facetColor = Color.White.copy(alpha = 0.65f)
        val strokeW = w * 0.025f
        drawLine(facetColor, Offset(w * 0.50f, h * 0.04f), Offset(cx, cy), strokeW)
        drawLine(facetColor, Offset(w * 0.12f, h * 0.25f), Offset(cx, cy), strokeW)
        drawLine(facetColor, Offset(w * 0.88f, h * 0.25f), Offset(cx, cy), strokeW)
        drawLine(Color(0x66FFFFFF), Offset(w * 0.06f, h * 0.54f), Offset(cx, cy), strokeW)
        drawLine(Color(0x66FFFFFF), Offset(w * 0.94f, h * 0.54f), Offset(cx, cy), strokeW)
        drawLine(Color(0x55FFD1FA), Offset(w * 0.50f, h * 0.96f), Offset(cx, cy), strokeW)
        drawPath(
            path = outer,
            color = Color(0xFFFFE5FB).copy(alpha = 0.82f),
            style = Stroke(width = w * 0.03f)
        )
    }
}

/**
 * Vibrant glossy 3D-inspired icon tile for Card #1 (Task, Level, Fans Club, Game, Backpack, Dress Store, Host Center, Event Center).
 */
@Composable
internal fun MeColorfulServiceTile(
    kind: MeColorfulIconKind,
    label: String,
    showBadgeDot: Boolean = false,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (gradStart, gradEnd, icon) = when (kind) {
        MeColorfulIconKind.TASK -> Triple(Color(0xFFFFCF40), Color(0xFFFF8800), Icons.Rounded.EventNote)
        MeColorfulIconKind.LEVEL -> Triple(Color(0xFFFF72B6), Color(0xFFE11D74), Icons.Rounded.Diamond)
        MeColorfulIconKind.FANS_CLUB -> Triple(Color(0xFFFF8FA3), Color(0xFFFF386C), Icons.Rounded.Favorite)
        MeColorfulIconKind.GAME -> Triple(Color(0xFF60C8FF), Color(0xFF1D7AFC), Icons.Rounded.SportsEsports)
        MeColorfulIconKind.BACKPACK -> Triple(Color(0xFFD09CFF), Color(0xFF8B47F6), Icons.Rounded.Backpack)
        MeColorfulIconKind.DRESS_STORE -> Triple(Color(0xFF56D8FF), Color(0xFF0A95EB), Icons.Rounded.Storefront)
        MeColorfulIconKind.HOST_CENTER -> Triple(Color(0xFFD5A6FF), Color(0xFF8E3BF2), Icons.Rounded.Person)
        MeColorfulIconKind.EVENT_CENTER -> Triple(Color(0xFFFF78B4), Color(0xFFEC2A7B), Icons.Rounded.Flag)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp)
            .testTag(testTagName)
    ) {
        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(gradStart, gradEnd))),
                contentAlignment = Alignment.Center
            ) {
                // Soft top specular highlight for glossy 3D feel
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(13.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.34f), Color.Transparent)
                            )
                        )
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (kind == MeColorfulIconKind.HOST_CENTER) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFB56BFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(9.5.dp)
                    )
                }
            }

            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30))
                )
            }
        }

        Text(
            text = label,
            color = LocalLalaBrand.current.inkPrimary,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact, sleek outline icon tile for Card #2 (Agent, Add hosts, etc.) & Card #3
 * featuring a delicate soft pastel-pink aura badge for a neat, refined look.
 */
@Composable
internal fun MeOutlineServiceTile(
    kind: MeLineIconKind,
    label: String,
    pillTag: String? = null,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector = when (kind) {
        MeLineIconKind.AGENT -> Icons.Outlined.Groups
        MeLineIconKind.ADD_HOSTS -> Icons.Outlined.PersonAddAlt
        MeLineIconKind.INVITE_AGENTS -> Icons.Outlined.Send
        MeLineIconKind.SELLING_COINS -> Icons.Outlined.MonetizationOn
        MeLineIconKind.DEVICE -> Icons.Outlined.Devices
        MeLineIconKind.SUPPORT_FUND -> Icons.Outlined.VolunteerActivism
        MeLineIconKind.OWNER_COINS -> Icons.Outlined.AccountBalanceWallet
        MeLineIconKind.OWNER_CHANGE_ID -> Icons.Outlined.Badge
        MeLineIconKind.VIP -> Icons.Outlined.WorkspacePremium
        MeLineIconKind.GUARDIAN -> Icons.Outlined.Shield
        MeLineIconKind.JOIN_AGENCY -> Icons.AutoMirrored.Outlined.Login
        MeLineIconKind.REAL_PERSON -> Icons.Outlined.FaceRetouchingNatural
        MeLineIconKind.HELP_FEEDBACK -> Icons.Outlined.HelpOutline
        MeLineIconKind.CUSTOMER_SERVICE -> Icons.Outlined.HeadsetMic
        MeLineIconKind.SETTING -> Icons.Outlined.Hexagon
        MeLineIconKind.ADMIN_PANEL -> Icons.Outlined.AdminPanelSettings
        MeLineIconKind.PAYROLL -> Icons.Outlined.Payments
    }

    val brand = LocalLalaBrand.current
    val isAdminTile = kind == MeLineIconKind.ADMIN_PANEL
    val isPayrollTile = kind == MeLineIconKind.PAYROLL

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(testTagName)
    ) {
        Box(
            modifier = Modifier
                .height(38.dp)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when {
                    isAdminTile -> Color(0xFF1E1338)
                    isPayrollTile -> Color(0xFF0E2B1C)
                    else -> brand.subtleSurface
                },
                border = BorderStroke(
                    width = if (isAdminTile || isPayrollTile) 1.2.dp else 0.9.dp,
                    color = when {
                        isAdminTile -> Color(0xFFFACC15)
                        isPayrollTile -> Color(0xFF22C55E)
                        else -> brand.cardBorder
                    }
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = when {
                            isAdminTile -> Color(0xFFFACC15)
                            isPayrollTile -> Color(0xFF22C55E)
                            brand.isDark -> brand.inkPrimary
                            else -> brand.accentPrimary
                        },
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            if (!pillTag.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = brand.gold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 5.dp)
                ) {
                    Text(
                        text = pillTag,
                        color = Color(0xFF231704),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Text(
            text = label,
            color = brand.inkPrimary,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Smooth, future-ready Dynamic Promo Banner slot.
 * Automatically renders any CEO/Admin uploaded remote banner images from `activeBanners`
 * alongside the default glossy gold "Earn up to $27 by inviting new users" hero slide.
 */
@Composable
internal fun MeSmoothDynamicPromoBanner(
    activeBanners: List<PromoBanner>,
    onOpenInvite: () -> Unit,
    onOpenBannerTarget: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val profileBanners = remember(activeBanners) {
        activeBanners.filter { b ->
            b.active && b.published && (
                b.placement in setOf("all", "profile_banner", "me_banner", "explore_top") ||
                    b.placements.any { it in setOf("all", "profile_banner", "me_banner") }
                )
        }
    }
    // Always keep at least 1 slide (the signature gold Invite banner) plus any live uploaded banners
    val totalPages = 1 + profileBanners.size
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPages })

    LaunchedEffect(totalPages) {
        if (totalPages <= 1) return@LaunchedEffect
        while (true) {
            delay(5000L)
            val next = (pagerState.currentPage + 1) % totalPages
            pagerState.animateScrollToPage(next)
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF3A2206),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .testTag("profile_dynamic_promo_banner")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (page == 0) {
                    // HD Artwork Gold Coins & Gems Invite Banner matching Reference Screenshots 4-5
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClick = onOpenInvite)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_banner_invite_27),
                            contentDescription = "Earn up to $27 by inviting new users",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle center contrast scrim for ultra-crisp text legibility
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        0.0f to Color.Transparent,
                                        0.20f to Color(0x55221000),
                                        0.80f to Color(0x55221000),
                                        1.0f to Color.Transparent
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 38.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Earn up to $27",
                                style = TextStyle(
                                    color = Color(0xFFFFF099),
                                    fontSize = 18.5.sp,
                                    fontWeight = FontWeight.Black,
                                    fontStyle = FontStyle.Italic,
                                    shadow = Shadow(
                                        color = Color(0xE62E1400),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 6f
                                    )
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "by inviting new users",
                                style = TextStyle(
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontStyle = FontStyle.Italic,
                                    shadow = Shadow(
                                        color = Color(0xE62E1400),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 6f
                                    )
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    val banner = profileBanners[page - 1]
                    val imgUrl = banner.mediaUrl?.takeIf { it.isNotBlank() } ?: banner.thumbnailUrl
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(listOf(Color(0xFF5D13E8), Color(0xFFD91BFF)))
                            )
                            .clickable { onOpenBannerTarget(banner.actionTarget) }
                    ) {
                        if (!imgUrl.isNullOrBlank()) {
                            LalaAsyncImage(
                                model = imgUrl,
                                contentDescription = banner.title.ifBlank { "Promotional Banner" },
                                contentScale = ContentScale.Crop,
                                allowRetryOnError = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = banner.title.ifBlank { "LALA LIVE Event" },
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (banner.subtitle.isNotBlank()) {
                                    Text(
                                        text = banner.subtitle,
                                        color = Color(0xFFF3EBFF),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                        .padding(bottom = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(totalPages) { idx ->
                        Box(
                            modifier = Modifier
                                .size(width = if (pagerState.currentPage == idx) 14.dp else 5.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pagerState.currentPage == idx) Color(0xFFFFEB85)
                                    else Color.White.copy(alpha = 0.5f)
                                )
                        )
                    }
                }
            }
        }
    }
}

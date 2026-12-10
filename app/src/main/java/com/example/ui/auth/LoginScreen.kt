package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.CURRENT_POLICY_VERSION
import com.example.data.DefaultLegalPolicies
import com.example.data.LegalPolicyConfig
import com.example.ui.components.LegalAgreementDialog
import com.example.ui.components.LegalPolicyReaderScreen
import com.example.ui.components.LegalPolicySection

private val CollageDividerTint = Color(0xFFD8D8D8)
private val LastLoginMint = Color(0xFF19E59B)
private val LastLoginInk = Color(0xFF0A2B1D)
private val AgreementPurple = Color(0xFFBF83FF)
private val AgreementLinkBlue = Color(0xFF4CA3FF)
private val SupportDialogBg = Color(0xFF130F1D)
private val SupportCardBg = Color(0xFF1E182D)
private val SupportGold = Color(0xFFFFCA4B)

/**
 * LALA LIVE — Reference-Matched Full-Bleed Staggered Collage Login Screen (Google Only):
 * - 3-column staggered vertical scrolling portrait collage featuring 10 distinct creator portraits
 * - Top-right functional Help Center support button
 * - Official LALA LIVE rounded-square app logo + bold white wordmark
 * - Single floating white pill "Continue with Google" CTA with mint "Last login" badge
 * - Clean single-row bottom User Agreement & Privacy Policy consent bar
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onGoogleSignIn: () -> Unit,
    onFacebookSignIn: () -> Unit = {},
    onInstagramSignIn: () -> Unit = {},
    onAppleSignIn: () -> Unit = {},
    onExternalAuthSuccess: () -> Unit = {},
    onTikTokSignIn: () -> Unit = {},
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create()
) {
    // Keep signature backwards-compatible; strictly render Google Sign-In only.
    @Suppress("UNUSED_EXPRESSION")
    onFacebookSignIn; onInstagramSignIn; onAppleSignIn; onExternalAuthSuccess; onTikTokSignIn

    var ageAndPolicyAccepted by remember { mutableStateOf(true) }
    var showAgreementDialog by remember { mutableStateOf(false) }
    var showHelpCenterDialog by remember { mutableStateOf(false) }
    var agreementInitialSection by remember { mutableStateOf(LegalPolicySection.USER_AGREEMENT) }
    var activeFullPolicySection by remember { mutableStateOf<LegalPolicySection?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var contentRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { contentRevealed = true }

    fun gateWithAgreement(action: () -> Unit) {
        if (!ageAndPolicyAccepted) {
            pendingAction = action
            agreementInitialSection = LegalPolicySection.USER_AGREEMENT
            showAgreementDialog = true
        } else {
            action()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("login_screen_root")
    ) {
        // 1. 3-Column Staggered Vertical Scrolling Collage of 10 Distinct Portraits
        StaggeredThreeColumnPortraitCollage(modifier = Modifier.fillMaxSize())

        // 2. Balanced Translucent Dark Veil (keeps portraits vivid while foreground pops sharply)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color(0x5A000000),
                        0.32f to Color(0x47000000),
                        0.66f to Color(0x5C000000),
                        0.88f to Color(0x8A000000),
                        1.00f to Color(0xBF000000)
                    )
                )
        )

        // 3. Top-Right Help Center Action Button (Headset Icon)
        IconButton(
            onClick = { showHelpCenterDialog = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 12.dp)
                .size(48.dp)
                .testTag("login_help_center_btn")
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x3D000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SupportAgent,
                    contentDescription = "Help Center",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // 4. Center Foreground Hierarchy (Logo + Single Google Pill + Bottom Agreement Bar)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 440.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.95f))

            // Official LALA LIVE App Logo + Clean Bold White Wordmark
            AnimatedVisibility(
                visible = contentRevealed,
                enter = fadeIn(tween(420)) + slideInVertically(
                    initialOffsetY = { -24 },
                    animationSpec = tween(420, easing = FastOutSlowInEasing)
                )
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .shadow(
                                elevation = 18.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = Color.Black,
                                spotColor = Color.Black
                            )
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF14082C))
                            .testTag("login_brand_logo"),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_lala_logo),
                            contentDescription = "LALA LIVE Official Logo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Text(
                        text = "LALA LIVE",
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            shadow = Shadow(
                                color = Color(0xB8000000),
                                offset = Offset(0f, 3f),
                                blurRadius = 10f
                            )
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1.25f))

            // Floating White Google Pill Button ONLY (with Mint "Last login" Tag)
            AnimatedVisibility(
                visible = contentRevealed,
                enter = fadeIn(tween(480, delayMillis = 90)) + slideInVertically(
                    initialOffsetY = { 30 },
                    animationSpec = tween(480, delayMillis = 90, easing = FastOutSlowInEasing)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedVisibility(
                        visible = !errorMessage.isNullOrBlank(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xD93B0F18),
                            border = BorderStroke(1.dp, Color(0xAAFB7185)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Sign-in error",
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorMessage.orEmpty(),
                                    color = Color(0xFFFFE4E6),
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }

                    FloatingGooglePillButton(
                        isLoading = isLoading,
                        enabled = !isLoading,
                        onClick = { gateWithAgreement(onGoogleSignIn) }
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1.15f))

            // Clean Bottom Agreement Row Matching Reference Layout
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { ageAndPolicyAccepted = !ageAndPolicyAccepted }
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(start = 6.dp, end = 4.dp)
                        .testTag("legal_agreement_checkbox_row")
                ) {
                    val circleFill by animateColorAsState(
                        targetValue = if (ageAndPolicyAccepted) AgreementPurple else Color(0x33FFFFFF),
                        animationSpec = tween(180),
                        label = "agreement_circle_fill"
                    )
                    val circleBorder by animateColorAsState(
                        targetValue = if (ageAndPolicyAccepted) AgreementPurple else Color.White.copy(alpha = 0.78f),
                        animationSpec = tween(180),
                        label = "agreement_circle_border"
                    )
                    Box(
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(circleFill)
                            .border(1.4.dp, circleBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (ageAndPolicyAccepted) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Agreed to User Agreement and Privacy Policy",
                                tint = Color.White,
                                modifier = Modifier.size(12.5.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Agree to ",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { activeFullPolicySection = LegalPolicySection.USER_AGREEMENT }
                        .padding(horizontal = 2.dp)
                        .testTag("login_terms_link")
                ) {
                    Text(
                        text = "User Agreement",
                        color = AgreementLinkBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 5.dp)
                ) {
                    Text(
                        text = "and",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { activeFullPolicySection = LegalPolicySection.PRIVACY_POLICY }
                        .padding(horizontal = 2.dp)
                        .testTag("login_privacy_link")
                ) {
                    Text(
                        text = "Privacy Policy",
                        color = AgreementLinkBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }
        }

        // Full-Screen Legal Policy Reader
        activeFullPolicySection?.let { section ->
            LegalPolicyReaderScreen(
                section = section,
                policy = legalPolicy,
                onBack = { activeFullPolicySection = null }
            )
        }
    }

    if (showHelpCenterDialog) {
        LoginHelpCenterDialog(
            onDismiss = { showHelpCenterDialog = false },
            onOpenUserAgreement = {
                showHelpCenterDialog = false
                activeFullPolicySection = LegalPolicySection.USER_AGREEMENT
            },
            onOpenPrivacyPolicy = {
                showHelpCenterDialog = false
                activeFullPolicySection = LegalPolicySection.PRIVACY_POLICY
            }
        )
    }

    if (showAgreementDialog) {
        LegalAgreementDialog(
            policyVersion = legalPolicy.policyVersion.ifBlank { CURRENT_POLICY_VERSION },
            initialSection = agreementInitialSection,
            legalPolicy = legalPolicy,
            onOpenFullPolicy = { section ->
                showAgreementDialog = false
                activeFullPolicySection = section
            },
            onCancel = {
                showAgreementDialog = false
                pendingAction = null
            },
            onAccept = {
                ageAndPolicyAccepted = true
                showAgreementDialog = false
                val next = pendingAction
                pendingAction = null
                next?.invoke()
            }
        )
    }
}

/**
 * Full-bleed 3-column staggered vertical scrolling photo collage using 10 distinct creator
 * portraits (3 + 4 + 3 unique resources across columns) with crisp 3.dp tile dividers and
 * seamless infinite vertical motion.
 */
@Composable
private fun StaggeredThreeColumnPortraitCollage(modifier: Modifier = Modifier) {
    val col1Unique = remember {
        listOf(
            R.drawable.img_login_host_1_1796058415923,
            R.drawable.img_login_creator_m1_1796136904804,
            R.drawable.img_login_bg_girl_2_1795521281462
        )
    }
    val col2Unique = remember {
        listOf(
            R.drawable.img_login_bg_girl_1_1795521280458,
            R.drawable.img_login_host_2_1796058417109,
            R.drawable.img_login_creator_f5_1796136908357,
            R.drawable.img_login_bg_girl_4_1795521283645
        )
    }
    val col3Unique = remember {
        listOf(
            R.drawable.img_login_creator_m2_1796136905981,
            R.drawable.img_login_bg_girl_3_1795521280287,
            R.drawable.img_login_host_3_1796058416449
        )
    }

    val col1Tiled = remember { col1Unique + col1Unique + col1Unique + col1Unique }
    val col2Tiled = remember { col2Unique + col2Unique + col2Unique }
    val col3Tiled = remember { col3Unique + col3Unique + col3Unique + col3Unique }

    val infinite = rememberInfiniteTransition(label = "login_collage_scroll")
    val progressCol1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 27000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "col1_scroll"
    )
    val progressCol2 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "col2_scroll"
    )
    val progressCol3 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 30000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "col3_scroll"
    )

    val tileHeightDp = 196.dp
    val gapDp = 3.dp
    val density = LocalDensity.current
    val unitPx = with(density) { (tileHeightDp + gapDp).toPx() }
    val stagger1Px = with(density) { (-78.dp).toPx() }
    val stagger2Px = with(density) { (-14.dp).toPx() }
    val stagger3Px = with(density) { (-122.dp).toPx() }

    Row(
        modifier = modifier
            .background(CollageDividerTint)
            .clipToBounds(),
        horizontalArrangement = Arrangement.spacedBy(gapDp)
    ) {
        CollageScrollingColumn(
            images = col1Tiled,
            offsetY = stagger1Px - (progressCol1 * unitPx * col1Unique.size),
            tileHeightDp = tileHeightDp,
            gapDp = gapDp,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        CollageScrollingColumn(
            images = col2Tiled,
            offsetY = stagger2Px - (progressCol2 * unitPx * col2Unique.size),
            tileHeightDp = tileHeightDp,
            gapDp = gapDp,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        CollageScrollingColumn(
            images = col3Tiled,
            offsetY = stagger3Px - (progressCol3 * unitPx * col3Unique.size),
            tileHeightDp = tileHeightDp,
            gapDp = gapDp,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun CollageScrollingColumn(
    images: List<Int>,
    offsetY: Float,
    tileHeightDp: Dp,
    gapDp: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.clipToBounds()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = offsetY },
            verticalArrangement = Arrangement.spacedBy(gapDp)
        ) {
            images.forEach { resId ->
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(tileHeightDp)
                )
            }
        }
    }
}

/**
 * Pure white floating pill Google Sign-In CTA with perched mint-green "Last login" tag,
 * matching the reference visual hierarchy cleanly without any extra container card.
 */
@Composable
private fun FloatingGooglePillButton(
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "google_pill_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(999.dp),
            color = Color.White,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("google_sign_in_button")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = Color(0xFF4285F4)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Signing in...",
                            color = Color(0xFF1A1A1A),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    GoogleMultiColorMark(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(23.dp)
                    )
                    Text(
                        text = "Continue with Google",
                        color = Color(0xFF171717),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Mint-green "Last login" speech badge perched cleanly on top-right edge
        if (!isLoading) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 12.dp,
                    topEnd = 12.dp,
                    bottomEnd = 12.dp,
                    bottomStart = 3.dp
                ),
                color = LastLoginMint,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = (-13).dp)
                    .testTag("google_last_login_badge")
            ) {
                Text(
                    text = "Last login",
                    color = LastLoginInk,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun LoginHelpCenterDialog(
    onDismiss: () -> Unit,
    onOpenUserAgreement: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var emailCopied by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SupportDialogBg,
            border = BorderStroke(1.dp, SupportGold.copy(alpha = 0.45f)),
            shadowElevation = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .widthIn(max = 420.dp)
                .testTag("login_help_center_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SupportGold.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SupportAgent,
                                contentDescription = null,
                                tint = SupportGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "LALA LIVE Help Center",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Login & Account Support",
                                color = Color(0xFFB6AEC9),
                                fontSize = 12.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Help Center",
                            tint = Color(0xFFD1C9E3)
                        )
                    }
                }

                HelpTopicCard(
                    title = "Google Sign-In Troubleshooting",
                    body = "Ensure your device has an active internet connection and Google Play Services enabled. Tap 'Continue with Google' and select the Gmail account linked to your LALA LIVE profile."
                )

                HelpTopicCard(
                    title = "Switching Google Accounts",
                    body = "You can sign out anytime from Profile → Settings and sign back in with another Google account. Your Coins, Gems, VIP status, and Agency records stay safely synced."
                )

                HelpTopicCard(
                    title = "Account Recovery & 18+ Policy",
                    body = "If your account is restricted or needs verification help, contact official LALA LIVE Support with your User ID and registered Gmail address."
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SupportCardBg,
                    border = BorderStroke(0.9.dp, SupportGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Official Support Email",
                                color = Color(0xFFB6AEC9),
                                fontSize = 11.5.sp
                            )
                            Text(
                                text = "support@lalalive.app",
                                color = SupportGold,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            onClick = {
                                clipboardManager.setText(AnnotatedString("support@lalalive.app"))
                                emailCopied = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (emailCopied) LastLoginMint else SupportGold,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("help_copy_email_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (emailCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = "Copy support email",
                                    tint = Color(0xFF140D1E),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (emailCopied) "Copied" else "Copy",
                                    color = Color(0xFF140D1E),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        text = "User Agreement",
                        color = AgreementLinkBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenUserAgreement)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                    Text(
                        text = "Privacy Policy",
                        color = AgreementLinkBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenPrivacyPolicy)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HelpTopicCard(
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SupportCardBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                color = Color(0xFFC9C1DB),
                fontSize = 12.2.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Start
            )
        }
    }
}

@Composable
private fun GoogleMultiColorMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.21f
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        // Red top-left arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 210f,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 135f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 96f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue right arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -14f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue crossbar
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width - inset * 0.6f, size.height * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Butt
        )
    }
}

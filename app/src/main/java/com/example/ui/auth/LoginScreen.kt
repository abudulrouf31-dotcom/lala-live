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
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AuthManager
import com.example.data.CURRENT_POLICY_VERSION
import com.example.data.DefaultLegalPolicies
import com.example.data.LegalPolicyConfig
import com.example.ui.components.LalaLuxuryColors
import com.example.ui.components.LegalAgreementDialog
import com.example.ui.components.LegalPolicyReaderScreen
import com.example.ui.components.LegalPolicySection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Sleek dark obsidian-violet glassmorphism palette
private val ObsidianDeep = Color(0xFF06040E)
private val MidnightIndigo = Color(0xFF0D0820)
private val DeepRoyalShadow = Color(0xFF160B33)
private val GlassCardFillTop = Color(0x1EFFFFFF)
private val GlassCardFillMid = Color(0x10C4B5FD)
private val GlassCardFillBottom = Color(0x0BFFFFFF)
private val GlassInputBg = Color(0x1605030D)
private val GlassInputFocusedBg = Color(0x2A1A0D3D)
private val FrostPrimaryInk = Color(0xFFF8F6FF)
private val FrostSecondaryInk = Color(0xFFB8AED4)
private val FrostMutedInk = Color(0xFF8C82AD)
private val AccentViolet = Color(0xFF7C3AED)
private val AccentOrchid = Color(0xFFC026D3)
private val AccentGold = Color(0xFFFFCA4B)

/**
 * Premium Dark Glassmorphism Authentication Screen (`com.example.ui.auth`):
 * - Sleek animated dark obsidian-to-royal-violet gradient canvas with slow drifting ambient light orbs
 * - Frosted multi-layered glassmorphism card with specular top-edge refraction & subtle entrance reveal
 * - Focused, clutter-free experience: ONLY Email & Password fields + Sign In/Create Account + Google Sign-In
 * - Preserves mandatory 18+ Terms of Service & Privacy Policy agreement flow
 */
@Composable
fun LoginScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onGoogleSignIn: () -> Unit,
    onFacebookSignIn: () -> Unit,
    onInstagramSignIn: () -> Unit,
    onAppleSignIn: () -> Unit,
    onExternalAuthSuccess: () -> Unit,
    onTikTokSignIn: () -> Unit = onAppleSignIn,
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create()
) {
    // Unused secondary social callbacks are intentionally omitted from UI to keep the login
    // screen clean and focused strictly on Email/Password + Google Sign-In.
    @Suppress("UNUSED_EXPRESSION")
    onFacebookSignIn; onInstagramSignIn; onAppleSignIn; onTikTokSignIn

    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // Email & password form state
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isCreateAccountMode by remember { mutableStateOf(false) }
    var emailAuthLoading by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var localNotice by remember { mutableStateOf<String?>(null) }

    // Mandatory 18+ legal consent & policy reader state
    var ageAndPolicyAccepted by remember { mutableStateOf(false) }
    var showAgreementDialog by remember { mutableStateOf(false) }
    var agreementInitialSection by remember { mutableStateOf(LegalPolicySection.USER_AGREEMENT) }
    var activeFullPolicySection by remember { mutableStateOf<LegalPolicySection?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Staggered entrance visibility
    var contentRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { contentRevealed = true }

    val anyLoading = isLoading || emailAuthLoading
    val displayedError = localError ?: errorMessage

    fun gateWithAgreement(action: () -> Unit) {
        if (!ageAndPolicyAccepted) {
            pendingAction = action
            agreementInitialSection = LegalPolicySection.USER_AGREEMENT
            showAgreementDialog = true
        } else {
            action()
        }
    }

    fun submitEmailPassword() {
        focusManager.clearFocus()
        localError = null
        localNotice = null
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            localError = "Please enter a valid email address."
            return
        }
        if (password.length < 6) {
            localError = "Password must be at least 6 characters."
            return
        }
        gateWithAgreement {
            emailAuthLoading = true
            localError = null
            localNotice = null
            if (isCreateAccountMode) {
                AuthManager.createAccountWithEmailPassword(
                    email = trimmedEmail,
                    password = password,
                    scope = scope,
                    onSuccess = {
                        emailAuthLoading = false
                        onExternalAuthSuccess()
                    },
                    onError = { msg ->
                        emailAuthLoading = false
                        localError = msg
                    }
                )
            } else {
                AuthManager.signInWithEmailPassword(
                    email = trimmedEmail,
                    password = password,
                    scope = scope,
                    onSuccess = {
                        emailAuthLoading = false
                        onExternalAuthSuccess()
                    },
                    onError = { msg ->
                        emailAuthLoading = false
                        localError = msg
                    }
                )
            }
        }
    }

    fun requestPasswordReset() {
        focusManager.clearFocus()
        localError = null
        localNotice = null
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            localError = "Enter your email address first to reset your password."
            return
        }
        emailAuthLoading = true
        AuthManager.sendPasswordReset(
            email = trimmedEmail,
            scope = scope,
            onSuccess = { msg ->
                emailAuthLoading = false
                localNotice = msg
            },
            onError = { msg ->
                emailAuthLoading = false
                localError = msg
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
    ) {
        // 1. Dark, Sleek Animated Gradient & Ambient Aurora Backdrop
        SleekDarkAuroraBackdrop(modifier = Modifier.fillMaxSize())

        // 2. Foreground Edge-to-Edge Adaptive Layout
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .widthIn(max = 440.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                // HERO BRAND MARK
                AnimatedVisibility(
                    visible = contentRevealed,
                    enter = fadeIn(tween(420)) + slideInVertically(
                        initialOffsetY = { -24 },
                        animationSpec = tween(420, easing = FastOutSlowInEasing)
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 10.dp, bottom = 22.dp)
                    ) {
                        GlassBrandEmblem(
                            modifier = Modifier
                                .size(74.dp)
                                .testTag("login_brand_logo")
                        )

                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        color = FrostPrimaryInk,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic
                                    )
                                ) {
                                    append("LALA ")
                                }
                                withStyle(
                                    SpanStyle(
                                        color = AccentGold,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic
                                    )
                                ) {
                                    append("LIVE")
                                }
                            },
                            fontSize = 30.sp,
                            letterSpacing = 1.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = if (isCreateAccountMode) {
                                "Create your account to begin"
                            } else {
                                "Welcome back. Sign in to continue."
                            },
                            color = FrostSecondaryInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.2.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // MAIN FROSTED GLASSMORPHISM CARD (Email, Password, Primary CTA, Google Sign-In)
                AnimatedVisibility(
                    visible = contentRevealed,
                    enter = fadeIn(tween(520, delayMillis = 80)) + slideInVertically(
                        initialOffsetY = { 34 },
                        animationSpec = tween(520, delayMillis = 80, easing = FastOutSlowInEasing)
                    )
                ) {
                    FrostedGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_glass_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Email Field
                            GlassTextField(
                                value = email,
                                onValueChange = {
                                    email = it
                                    localError = null
                                    localNotice = null
                                },
                                placeholder = "Email address",
                                leadingIcon = Icons.Outlined.Email,
                                enabled = !anyLoading,
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                                onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                                testTagName = "login_email_input"
                            )

                            // Password Field
                            GlassTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    localError = null
                                },
                                placeholder = "Password",
                                leadingIcon = Icons.Outlined.Lock,
                                enabled = !anyLoading,
                                isPassword = true,
                                passwordVisible = passwordVisible,
                                onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                                onImeAction = ::submitEmailPassword,
                                testTagName = "login_password_input"
                            )

                            // Subtle action link row: Forgot Password + Sign In / Create Account switch
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isCreateAccountMode) "Have an account? Sign in" else "Create account",
                                    color = FrostSecondaryInk,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !anyLoading) {
                                            isCreateAccountMode = !isCreateAccountMode
                                            localError = null
                                            localNotice = null
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                        .testTag("login_toggle_mode_button")
                                )

                                if (!isCreateAccountMode) {
                                    Text(
                                        text = "Forgot password?",
                                        color = AccentGold.copy(alpha = 0.92f),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = !anyLoading) { requestPasswordReset() }
                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                            .testTag("login_forgot_password_button")
                                    )
                                }
                            }

                            // Inline feedback messages (Error or Reset Notice)
                            AnimatedVisibility(
                                visible = displayedError != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                GlassFeedbackBanner(
                                    message = displayedError.orEmpty(),
                                    isError = true
                                )
                            }

                            AnimatedVisibility(
                                visible = localNotice != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                GlassFeedbackBanner(
                                    message = localNotice.orEmpty(),
                                    isError = false
                                )
                            }

                            // Primary Email/Password CTA Button
                            SleekPrimaryGlassButton(
                                label = when {
                                    emailAuthLoading -> if (isCreateAccountMode) "Creating account..." else "Signing in..."
                                    isCreateAccountMode -> "Create Account"
                                    else -> "Sign In"
                                },
                                isLoading = emailAuthLoading,
                                enabled = !anyLoading,
                                testTagName = "email_sign_in_button",
                                onClick = ::submitEmailPassword
                            )

                            // Hairline Glass Divider
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(0.8.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color.Transparent, Color.White.copy(alpha = 0.22f))
                                            )
                                        )
                                )
                                Text(
                                    text = "or",
                                    color = FrostMutedInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.8.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(0.8.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)
                                            )
                                        )
                                )
                            }

                            // Google Sign-In Button
                            GlassGoogleSignInButton(
                                label = if (isLoading) "Signing in..." else "Continue with Google",
                                isLoading = isLoading,
                                enabled = !anyLoading,
                                testTagName = "google_sign_in_button",
                                onClick = {
                                    localError = null
                                    localNotice = null
                                    gateWithAgreement(onGoogleSignIn)
                                }
                            )
                        }
                    }
                }

                // MINIMAL LEGAL CONSENT FOOTER
                AnimatedVisibility(
                    visible = contentRevealed,
                    enter = fadeIn(tween(560, delayMillis = 160))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp, bottom = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { ageAndPolicyAccepted = !ageAndPolicyAccepted }
                                .defaultMinSize(minHeight = 48.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("legal_agreement_checkbox_row")
                        ) {
                            val checkBg by animateColorAsState(
                                targetValue = if (ageAndPolicyAccepted) AccentViolet else Color.White.copy(alpha = 0.08f),
                                animationSpec = tween(200),
                                label = "consent_check_bg"
                            )
                            val checkBorder by animateColorAsState(
                                targetValue = if (ageAndPolicyAccepted) AccentGold else Color.White.copy(alpha = 0.34f),
                                animationSpec = tween(200),
                                label = "consent_check_border"
                            )
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(checkBg)
                                    .border(1.1.dp, checkBorder, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (ageAndPolicyAccepted) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "18+ terms accepted",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(9.dp))
                            Text(
                                text = "I am 18+ and agree to the legal terms",
                                color = FrostSecondaryInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Terms of Service",
                                color = AccentGold.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        activeFullPolicySection = LegalPolicySection.TERMS_OF_SERVICE
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("login_terms_link")
                            )
                            Text(
                                text = "•",
                                color = FrostMutedInk,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            Text(
                                text = "Privacy Policy",
                                color = AccentGold.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        activeFullPolicySection = LegalPolicySection.PRIVACY_POLICY
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                                    .testTag("login_privacy_link")
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Legal Policy Reader (synced live from CEO Panel)
        activeFullPolicySection?.let { section ->
            LegalPolicyReaderScreen(
                section = section,
                policy = legalPolicy,
                onBack = { activeFullPolicySection = null }
            )
        }
    }

    // Mandatory 18+ User Agreement Dialog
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
 * Sleek dark obsidian-to-indigo gradient backdrop with slow, subtle drifting aurora orbs
 * and micro-starlight accents for an atmospheric glassmorphism surface.
 */
@Composable
private fun SleekDarkAuroraBackdrop(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "sleek_login_aurora")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_orbit"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_pulse"
    )

    Canvas(
        modifier = modifier.background(
            Brush.verticalGradient(
                0.0f to ObsidianDeep,
                0.38f to MidnightIndigo,
                0.72f to DeepRoyalShadow,
                1.0f to ObsidianDeep
            )
        )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Top-left royal violet aurora orb
        val orb1Center = Offset(
            x = w * 0.18f + cos(orbitAngle) * w * 0.08f,
            y = h * 0.16f + sin(orbitAngle) * h * 0.04f
        )
        val orb1Radius = (w * 0.68f * pulse).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x4A7C3AED),
                    Color(0x1E5B21B6),
                    Color.Transparent
                ),
                center = orb1Center,
                radius = orb1Radius
            ),
            radius = orb1Radius,
            center = orb1Center
        )

        // Mid-right orchid/magenta soft glow behind the glass card edge
        val orb2Center = Offset(
            x = w * 0.86f + sin(orbitAngle) * w * 0.07f,
            y = h * 0.48f + cos(orbitAngle) * h * 0.05f
        )
        val orb2Radius = (w * 0.62f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x3DC026D3),
                    Color(0x1686198F),
                    Color.Transparent
                ),
                center = orb2Center,
                radius = orb2Radius
            ),
            radius = orb2Radius,
            center = orb2Center
        )

        // Subtle warm champagne-gold accent glow at bottom-left
        val orb3Center = Offset(
            x = w * 0.22f - sin(orbitAngle * 0.7f) * w * 0.06f,
            y = h * 0.84f + cos(orbitAngle * 0.7f) * h * 0.03f
        )
        val orb3Radius = (w * 0.56f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x28F59E0B),
                    Color(0x129333EA),
                    Color.Transparent
                ),
                center = orb3Center,
                radius = orb3Radius
            ),
            radius = orb3Radius,
            center = orb3Center
        )

        // Subtle dark diagonal vignette for crisp depth
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0x3304020A),
                    Color.Transparent,
                    Color(0x5504020A)
                )
            )
        )
    }
}

/**
 * Layered frosted glassmorphism card with diagonal specular rim and delicate upper glass sheen.
 */
@Composable
private fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .shadow(
                elevation = 24.dp,
                shape = shape,
                ambientColor = Color(0x88000000),
                spotColor = Color(0x664C1D95)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        GlassCardFillTop,
                        GlassCardFillMid,
                        GlassCardFillBottom
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 1200f)
                )
            )
            .drawBehind {
                // Subtle optical inner frost specular highlight along the top edge
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.14f),
                        0.18f to Color.White.copy(alpha = 0.03f),
                        1.0f to Color.Transparent
                    ),
                    cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())
                )
            }
            .border(
                width = 1.15.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color(0x55C4B5FD),
                        Color.White.copy(alpha = 0.08f),
                        Color(0x40FDE68A)
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

/**
 * Refined glass-rimmed LALA LIVE emblem with soft ambient halo.
 */
@Composable
private fun GlassBrandEmblem(modifier: Modifier = Modifier) {
    val glowAnim = rememberInfiniteTransition(label = "brand_halo")
    val haloAlpha by glowAnim.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand_halo_alpha"
    )

    Box(
        modifier = modifier
            .drawBehind {
                val haloRadius = size.maxDimension * 0.92f
                if (haloRadius <= 1f) return@drawBehind
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AccentViolet.copy(alpha = 0.45f * haloAlpha),
                            AccentOrchid.copy(alpha = 0.22f * haloAlpha),
                            Color.Transparent
                        ),
                        radius = haloRadius
                    ),
                    radius = haloRadius
                )
            }
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = AccentViolet,
                spotColor = AccentGold
            )
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF14082C))
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.55f),
                        AccentGold.copy(alpha = 0.85f),
                        AccentOrchid.copy(alpha = 0.65f)
                    )
                ),
                shape = RoundedCornerShape(22.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_lala_logo),
            contentDescription = "LALA LIVE Official Logo",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

/**
 * Recessed dark frosted glass input field with animated focus glow and optional password toggle.
 */
@Composable
private fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    enabled: Boolean,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    testTagName: String,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val borderColor by animateColorAsState(
        targetValue = if (isFocused) Color(0xCCA78BFA) else Color.White.copy(alpha = 0.16f),
        animationSpec = tween(220),
        label = "glass_input_border"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isFocused) GlassInputFocusedBg else GlassInputBg,
        animationSpec = tween(220),
        label = "glass_input_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isFocused) AccentGold else FrostMutedInk,
        animationSpec = tween(220),
        label = "glass_input_icon"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .border(
                width = if (isFocused) 1.3.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(start = 16.dp, end = if (isPassword) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = FrostMutedInk,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                enabled = enabled,
                interactionSource = interactionSource,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                textStyle = TextStyle(
                    color = FrostPrimaryInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(AccentGold),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction
                ),
                keyboardActions = KeyboardActions(
                    onNext = { onImeAction() },
                    onDone = { onImeAction() }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTagName)
            )
        }
        if (isPassword && onTogglePasswordVisibility != null) {
            IconButton(
                onClick = onTogglePasswordVisibility,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_password_visibility")
            ) {
                Icon(
                    imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                    tint = FrostSecondaryInk,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Translucent inline feedback banner for sign-in errors or password reset confirmation.
 */
@Composable
private fun GlassFeedbackBanner(
    message: String,
    isError: Boolean
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) Color(0x45EF4444) else Color(0x3810B981),
        border = BorderStroke(
            0.9.dp,
            if (isError) Color(0x88FB7185) else Color(0x8834D399)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = if (isError) "Error" else "Notice",
                tint = if (isError) Color(0xFFFCA5A5) else Color(0xFF6EE7B7),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                color = if (isError) Color(0xFFFFE4E6) else Color(0xFFD1FAE5),
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            )
        }
    }
}

/**
 * Primary luminous violet-to-magenta glass CTA button with subtle animated shimmer & spring feedback.
 */
@Composable
private fun SleekPrimaryGlassButton(
    label: String,
    isLoading: Boolean,
    enabled: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "primary_cta_scale"
    )
    val shimmer = rememberInfiniteTransition(label = "cta_shimmer")
    val shimmerShift by shimmer.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cta_shimmer_shift"
    )

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isPressed) 4.dp else 14.dp,
                shape = shape,
                ambientColor = AccentViolet,
                spotColor = AccentOrchid
            )
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        LalaLuxuryColors.RoyalPurple,
                        AccentViolet,
                        AccentOrchid
                    )
                )
            )
            .drawBehind {
                if (size.width <= 1f || size.height <= 1f) return@drawBehind
                val bandWidth = (size.width * 0.36f).coerceAtLeast(1f)
                val startX = shimmerShift * size.width
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        startX = startX - bandWidth,
                        endX = startX + bandWidth
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.32f),
                        AccentGold.copy(alpha = 0.65f),
                        Color.White.copy(alpha = 0.24f)
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                onClick = onClick
            )
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.2.dp,
                color = Color.White
            )
        } else {
            Text(
                text = label,
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Sleek frosted glass Google Sign-In button with crisp 4-color Google emblem & spring feedback.
 */
@Composable
private fun GlassGoogleSignInButton(
    label: String,
    isLoading: Boolean,
    enabled: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "google_cta_scale"
    )

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.09f)
                    )
                )
            )
            .border(
                width = 1.1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.32f),
                        Color.White.copy(alpha = 0.12f)
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 18.dp)
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = FrostPrimaryInk
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    GoogleMultiColorBadge(Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                color = FrostPrimaryInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Crisp 4-color Google G badge rendered via Canvas. */
@Composable
private fun GoogleMultiColorBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -8f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width * 0.96f, size.height * 0.50f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}

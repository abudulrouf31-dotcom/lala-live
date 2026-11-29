package com.example.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AuthManager
import com.example.ui.components.LegalPolicySection
import kotlinx.coroutines.delay

internal data class AuthDialCountry(
    val flag: String,
    val name: String,
    val dialCode: String
)

private val authDialCountries = listOf(
    AuthDialCountry("🇵🇰", "Pakistan", "+92"),
    AuthDialCountry("🇮🇳", "India", "+91"),
    AuthDialCountry("🇦🇪", "United Arab Emirates", "+971"),
    AuthDialCountry("🇸🇦", "Saudi Arabia", "+966"),
    AuthDialCountry("🇺🇸", "United States", "+1"),
    AuthDialCountry("🇬🇧", "United Kingdom", "+44"),
    AuthDialCountry("🇵🇭", "Philippines", "+63"),
    AuthDialCountry("🇳🇵", "Nepal", "+977"),
    AuthDialCountry("🇧🇩", "Bangladesh", "+880"),
    AuthDialCountry("🇮🇩", "Indonesia", "+62"),
    AuthDialCountry("🇲🇾", "Malaysia", "+60"),
    AuthDialCountry("🇹🇷", "Turkey", "+90"),
    AuthDialCountry("🇧🇷", "Brazil", "+55"),
    AuthDialCountry("🇳🇬", "Nigeria", "+234"),
    AuthDialCountry("🇩🇪", "Germany", "+49"),
    AuthDialCountry("🇯🇵", "Japan", "+81")
)

private val PoppoInputBorder = Color(0xFF7B85EC)
private val PoppoIndigoActive = Color(0xFF5A68F6)
private val PoppoLavenderDisabled = Color(0xFFC5CAF7)
private val PoppoPlaceholderInk = Color(0xFFC8CAD6)
private val PoppoPrimaryInk = Color(0xFF171820)
private val PoppoMutedInk = Color(0xFF5D6170)

/**
 * Shared curved 3D LALA LIVE stage banner header matching the Poppo Live Phone / Account / Email screens.
 */
@Composable
private fun LalaPoppoWaveHeader(
    onBack: () -> Unit,
    backTestTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF392DD6), Color(0xFF282099))
                )
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_lala_auth_header_banner_1795523210815),
            contentDescription = "LALA LIVE hosts banner",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle royal-indigo top scrim so status bar & back arrow stay razor-sharp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x661C157A), Color.Transparent)
                    )
                )
        )

        // Angled LALA LIVE watermark nestled just above the sweeping right white curve
        Text(
            text = "LALA LIVE",
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic,
            letterSpacing = 1.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 52.dp)
                .graphicsLayer { rotationZ = -24f }
        )

        // Sweeping white concave curve along the bottom edge
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(0f, h * 0.72f)
                quadraticTo(w * 0.56f, h * 0.92f, w, h * 0.08f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(path = path, color = Color.White)
        }

        // Top-left crisp white back chevron safely respecting status bar insets
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 6.dp, top = 6.dp)
                .size(48.dp)
                .testTag(backTestTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

/** Shared centered 18+ Lala Live Terms Of Service & Privacy Policy footer for white auth screens. */
@Composable
private fun PoppoAuthLegalFooter(
    onOpenPolicy: (LegalPolicySection) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = "Logging in confirms you're 18+ and have read and agreed",
            color = PoppoMutedInk,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Lala Live Terms Of Service",
                color = PoppoIndigoActive,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onOpenPolicy(LegalPolicySection.TERMS_OF_SERVICE) }
                    .padding(horizontal = 3.dp, vertical = 2.dp)
            )
            Text(
                text = " and ",
                color = PoppoMutedInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Privacy Policy",
                color = PoppoIndigoActive,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onOpenPolicy(LegalPolicySection.PRIVACY_POLICY) }
                    .padding(horizontal = 3.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun PoppoNextPillButton(
    text: String,
    active: Boolean,
    busy: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = active && !busy,
        shape = RoundedCornerShape(999.dp),
        color = if (active) PoppoIndigoActive else PoppoLavenderDisabled,
        modifier = Modifier
            .fillMaxWidth(0.84f)
            .height(50.dp)
            .testTag(testTagName)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = Color.White
                )
            } else {
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun AuthInlineFeedback(
    noticeMsg: String?,
    errorMsg: String?,
    onFallbackGoogle: (() -> Unit)? = null
) {
    if (noticeMsg != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFEDF9F2))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF159A5B),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = noticeMsg,
                color = Color(0xFF136841),
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            )
        }
    }

    if (errorMsg != null) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFEFF2))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFD62849),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = errorMsg,
                    color = Color(0xFF9E1832),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }

            if (onFallbackGoogle != null) {
                OutlinedButton(
                    onClick = onFallbackGoogle,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, PoppoIndigoActive.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .height(48.dp)
                ) {
                    Text(
                        text = "Continue Instantly with Google",
                        color = PoppoIndigoActive,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/**
 * 1. Full-screen white Poppo-style Phone Login screen (+92 country selector, phone pill input,
 * SMS OTP verification flow, Next button, and 18+ legal links).
 */
@Composable
fun PhoneLoginFullScreen(
    onBack: () -> Unit,
    onAuthSuccess: () -> Unit,
    onFallbackGoogle: () -> Unit,
    onOpenPolicy: (LegalPolicySection) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCountry by remember { mutableStateOf(authDialCountries.first()) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var phoneDigits by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }
    var resendSeconds by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var noticeMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1000L)
            resendSeconds--
        }
    }

    fun sendOtp() {
        val cleaned = phoneDigits.filter(Char::isDigit)
        if (cleaned.length < 7) {
            errorMsg = "Please enter a valid phone number (at least 7 digits)."
            return
        }
        busy = true
        errorMsg = null
        noticeMsg = null
        val fullPhone = "${selectedCountry.dialCode}$cleaned"
        AuthManager.startPhoneVerification(
            context = context,
            e164PhoneNumber = fullPhone,
            onCodeSent = { vId ->
                busy = false
                verificationId = vId
                otpSent = true
                resendSeconds = 60
                noticeMsg = "Verification code sent to $fullPhone. Enter the 6-digit SMS code below."
            },
            onAutoVerified = {
                busy = false
                onAuthSuccess()
            },
            onError = { msg ->
                busy = false
                errorMsg = msg
            }
        )
    }

    val cleanedDigits = phoneDigits.filter(Char::isDigit)
    val canProceed = if (!otpSent) cleanedDigits.length >= 7 else otpCode.length == 6

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phone_login_full_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LalaPoppoWaveHeader(onBack = onBack, backTestTag = "phone_login_back")

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Single unified Poppo pill input: Flag + Dial Code | Phone number
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .border(1.4.dp, PoppoInputBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !busy) { showCountryPicker = true }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("login_country_code_picker"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = selectedCountry.flag, fontSize = 18.sp)
                        Text(
                            text = selectedCountry.dialCode,
                            color = PoppoPrimaryInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select country code",
                            tint = Color(0xFF7B808E),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .width(1.dp)
                            .height(22.dp)
                            .background(Color(0xFFE1E3EE))
                    )

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (phoneDigits.isEmpty()) {
                            Text(
                                text = "Please enter your phone",
                                color = PoppoPlaceholderInk,
                                fontSize = 16.sp,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = phoneDigits,
                            onValueChange = {
                                phoneDigits = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(14)
                                errorMsg = null
                            },
                            singleLine = true,
                            enabled = !busy,
                            textStyle = TextStyle(
                                color = PoppoPrimaryInk,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(Color(0xFF45A884)),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_phone_input")
                        )
                    }
                }

                // Step 2: 6-digit SMS Verification Code pill input with inline Resend / Get Code
                AnimatedVisibility(visible = otpSent) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .border(1.4.dp, PoppoInputBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (otpCode.isEmpty()) {
                                Text(
                                    text = "Enter 6-digit code",
                                    color = PoppoPlaceholderInk,
                                    fontSize = 15.5.sp
                                )
                            }
                            BasicTextField(
                                value = otpCode,
                                onValueChange = {
                                    otpCode = it.filter(Char::isDigit).take(6)
                                    errorMsg = null
                                },
                                singleLine = true,
                                enabled = !busy,
                                textStyle = TextStyle(
                                    color = PoppoPrimaryInk,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp
                                ),
                                cursorBrush = SolidColor(PoppoIndigoActive),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_otp_input")
                            )
                        }

                        TextButton(
                            onClick = ::sendOtp,
                            enabled = resendSeconds == 0 && !busy,
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(
                                text = if (resendSeconds > 0) "${resendSeconds}s" else "Get Code",
                                color = if (resendSeconds == 0) PoppoIndigoActive else Color(0xFF9EA2B3),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }

                AuthInlineFeedback(
                    noticeMsg = noticeMsg,
                    errorMsg = errorMsg,
                    onFallbackGoogle = onFallbackGoogle
                )

                Spacer(Modifier.height(2.dp))

                PoppoNextPillButton(
                    text = if (!otpSent) "Next" else "Verify & Sign In",
                    active = canProceed,
                    busy = busy,
                    testTagName = if (!otpSent) "login_send_otp_button" else "login_verify_otp_button",
                    onClick = {
                        if (!otpSent) {
                            sendOtp()
                        } else {
                            val vId = verificationId
                            if (vId.isNullOrBlank() || otpCode.length < 6) {
                                errorMsg = "Enter the 6-digit SMS code sent to your phone."
                            } else {
                                busy = true
                                errorMsg = null
                                AuthManager.verifyPhoneOtp(
                                    verificationId = vId,
                                    otpCode = otpCode,
                                    scope = scope,
                                    onSuccess = {
                                        busy = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        busy = false
                                        errorMsg = msg
                                    }
                                )
                            }
                        }
                    }
                )

                PoppoAuthLegalFooter(onOpenPolicy = onOpenPolicy)
            }
        }
    }

    if (showCountryPicker) {
        AlertDialog(
            onDismissRequest = { showCountryPicker = false },
            containerColor = Color.White,
            titleContentColor = PoppoPrimaryInk,
            title = { Text("Select Country Code", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(authDialCountries, key = { it.dialCode + it.name }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCountry = item
                                    showCountryPicker = false
                                }
                                .padding(vertical = 12.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${item.flag}  ${item.name}",
                                color = PoppoPrimaryInk,
                                fontSize = 15.sp
                            )
                            Text(
                                text = item.dialCode,
                                color = PoppoIndigoActive,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCountryPicker = false }) {
                    Text("Close", color = PoppoIndigoActive)
                }
            }
        )
    }
}

/**
 * 2. Full-screen white Poppo-style Account Login (User ID) screen.
 */
@Composable
fun AccountIdLoginFullScreen(
    onBack: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    onSwitchToEmail: () -> Unit,
    onSwitchToPhone: () -> Unit,
    onOpenPolicy: (LegalPolicySection) -> Unit
) {
    BackHandler(onBack = onBack)
    var userIdInput by remember { mutableStateOf("") }
    var lookupCompleted by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cleanedId = userIdInput.trim()

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("account_login_full_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LalaPoppoWaveHeader(onBack = onBack, backTestTag = "account_login_back")

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = "Account login",
                    color = PoppoPrimaryInk,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )

                // Rounded indigo-bordered pill input: "Please enter the user ID"
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .border(1.4.dp, PoppoInputBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (userIdInput.isEmpty()) {
                        Text(
                            text = "Please enter the user ID",
                            color = PoppoPlaceholderInk,
                            fontSize = 16.sp
                        )
                    }
                    BasicTextField(
                        value = userIdInput,
                        onValueChange = {
                            userIdInput = it.filter { ch -> ch.isLetterOrDigit() }.take(20)
                            lookupCompleted = false
                            errorMsg = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = PoppoPrimaryInk,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(PoppoIndigoActive),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_user_id_input")
                    )
                }

                AnimatedVisibility(visible = lookupCompleted) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF5F6FD),
                        border = BorderStroke(1.dp, PoppoInputBorder.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Verify ownership of Lala ID $cleanedId",
                                color = PoppoPrimaryInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "For account security, sign in using the Google account, Phone OTP, or Email linked to ID $cleanedId.",
                                color = PoppoMutedInk,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onSwitchToPhone,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Text("Phone Code", color = PoppoIndigoActive, fontSize = 13.sp)
                                }
                                OutlinedButton(
                                    onClick = onSwitchToEmail,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Text("Email Code", color = PoppoIndigoActive, fontSize = 13.sp)
                                }
                            }
                            Button(
                                onClick = onContinueWithGoogle,
                                colors = ButtonDefaults.buttonColors(containerColor = PoppoIndigoActive),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.fillMaxWidth().height(46.dp)
                            ) {
                                Text("Verify with Google Account", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                AuthInlineFeedback(noticeMsg = null, errorMsg = errorMsg)

                PoppoNextPillButton(
                    text = "Next",
                    active = cleanedId.length >= 4,
                    busy = false,
                    testTagName = "account_login_next_button",
                    onClick = {
                        if (cleanedId.length < 4) {
                            errorMsg = "Please enter a valid Lala Live User ID (at least 4 digits)."
                        } else {
                            errorMsg = null
                            lookupCompleted = true
                        }
                    }
                )

                PoppoAuthLegalFooter(onOpenPolicy = onOpenPolicy)
            }
        }
    }
}

/**
 * 3. Full-screen white Poppo-style Log in with Email screen with Get Code / Verification Link
 * passwordless sign-in flow and instant ID creation.
 */
@Composable
fun EmailLoginFullScreen(
    onBack: () -> Unit,
    onAuthSuccess: () -> Unit,
    onFallbackGoogle: () -> Unit,
    onOpenPolicy: (LegalPolicySection) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var codeStepActive by remember { mutableStateOf(false) }
    var verificationLinkOrCode by remember { mutableStateOf("") }
    var resendSeconds by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var noticeMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1000L)
            resendSeconds--
        }
    }

    val trimmedEmail = email.trim()
    val emailValid = trimmedEmail.contains("@") && trimmedEmail.contains(".") && trimmedEmail.length >= 5

    fun requestEmailCode() {
        if (!emailValid) {
            errorMsg = "Please enter a valid email address."
            return
        }
        busy = true
        errorMsg = null
        noticeMsg = null
        AuthManager.sendEmailVerificationLink(
            context = context,
            email = trimmedEmail,
            scope = scope,
            onLinkSent = { msg ->
                busy = false
                codeStepActive = true
                resendSeconds = 60
                noticeMsg = msg
            },
            onError = { msg ->
                busy = false
                errorMsg = msg
            }
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("email_login_full_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LalaPoppoWaveHeader(onBack = onBack, backTestTag = "email_login_back")

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = "Log in with email",
                    color = PoppoPrimaryInk,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )

                // Rounded indigo-bordered pill input: "Please enter your email."
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .border(1.4.dp, PoppoInputBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (email.isEmpty()) {
                            Text(
                                text = "Please enter your email.",
                                color = PoppoPlaceholderInk,
                                fontSize = 16.sp
                            )
                        }
                        BasicTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                errorMsg = null
                            },
                            singleLine = true,
                            enabled = !busy,
                            textStyle = TextStyle(
                                color = PoppoPrimaryInk,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(PoppoIndigoActive),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_email_input")
                        )
                    }

                    if (codeStepActive) {
                        TextButton(
                            onClick = ::requestEmailCode,
                            enabled = resendSeconds == 0 && !busy,
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text(
                                text = if (resendSeconds > 0) "${resendSeconds}s" else "Get Code",
                                color = if (resendSeconds == 0) PoppoIndigoActive else Color(0xFF9EA2B3),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Step 2: Paste email verification link / code sent to inbox
                AnimatedVisibility(visible = codeStepActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .border(1.4.dp, PoppoInputBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (verificationLinkOrCode.isEmpty()) {
                            Text(
                                text = "Paste verification link from email",
                                color = PoppoPlaceholderInk,
                                fontSize = 15.sp
                            )
                        }
                        BasicTextField(
                            value = verificationLinkOrCode,
                            onValueChange = {
                                verificationLinkOrCode = it
                                errorMsg = null
                            },
                            singleLine = true,
                            enabled = !busy,
                            textStyle = TextStyle(
                                color = PoppoPrimaryInk,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(PoppoIndigoActive),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("login_email_code_input")
                        )
                    }
                }

                AuthInlineFeedback(
                    noticeMsg = noticeMsg,
                    errorMsg = errorMsg,
                    onFallbackGoogle = onFallbackGoogle
                )

                PoppoNextPillButton(
                    text = if (!codeStepActive) "Next" else "Verify & Create ID",
                    active = if (!codeStepActive) emailValid else verificationLinkOrCode.trim().isNotEmpty(),
                    busy = busy,
                    testTagName = "login_email_submit_button",
                    onClick = {
                        if (!codeStepActive) {
                            requestEmailCode()
                        } else {
                            busy = true
                            errorMsg = null
                            AuthManager.completeEmailVerificationLink(
                                email = trimmedEmail,
                                emailLinkOrCode = verificationLinkOrCode,
                                scope = scope,
                                onSuccess = {
                                    busy = false
                                    onAuthSuccess()
                                },
                                onError = { msg ->
                                    busy = false
                                    errorMsg = msg
                                }
                            )
                        }
                    }
                )

                PoppoAuthLegalFooter(onOpenPolicy = onOpenPolicy)
            }
        }
    }
}

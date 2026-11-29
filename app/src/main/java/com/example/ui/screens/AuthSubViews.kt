package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.AuthManager
import com.example.ui.components.LalaGradientButton
import com.example.ui.theme.LocalLalaBrand
import kotlinx.coroutines.delay

data class DialCountry(
    val flag: String,
    val name: String,
    val dialCode: String
)

private val supportedDialCountries = listOf(
    DialCountry("🇺🇸", "United States", "+1"),
    DialCountry("🇵🇭", "Philippines", "+63"),
    DialCountry("🇳🇵", "Nepal", "+977"),
    DialCountry("🇵🇰", "Pakistan", "+92"),
    DialCountry("🇮🇳", "India", "+91"),
    DialCountry("🇮🇩", "Indonesia", "+62"),
    DialCountry("🇲🇾", "Malaysia", "+60"),
    DialCountry("🇬🇧", "United Kingdom", "+44"),
    DialCountry("🇦🇪", "United Arab Emirates", "+971"),
    DialCountry("🇧🇷", "Brazil", "+55"),
    DialCountry("🇧🇩", "Bangladesh", "+880"),
    DialCountry("🇳🇬", "Nigeria", "+234"),
    DialCountry("🇩🇪", "Germany", "+49"),
    DialCountry("🇯🇵", "Japan", "+81")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneAuthContainerCard(
    onRequireAgreement: (onAccepted: () -> Unit) -> Unit,
    onAuthSuccess: () -> Unit,
    onFallbackGoogle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brand = LocalLalaBrand.current

    var selectedCountry by remember { mutableStateOf(supportedDialCountries.first()) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var phoneDigits by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }
    var resendSeconds by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1000L)
            resendSeconds--
        }
    }

    fun executeSendOtp() {
        val cleaned = phoneDigits.filter(Char::isDigit)
        if (cleaned.length < 7) {
            statusError = "Enter a valid phone number (at least 7 digits)."
            return
        }
        busy = true
        statusError = null
        statusNotice = null
        val fullNumber = "${selectedCountry.dialCode}$cleaned"
        AuthManager.startPhoneVerification(
            context = context,
            e164PhoneNumber = fullNumber,
            onCodeSent = { vId ->
                busy = false
                verificationId = vId
                otpSent = true
                resendSeconds = 60
                statusNotice = "Verification code sent to $fullNumber"
            },
            onAutoVerified = {
                busy = false
                onAuthSuccess()
            },
            onError = { msg ->
                busy = false
                statusError = msg
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xCC160D2B),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("auth_phone_container")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PhoneIphone,
                    contentDescription = null,
                    tint = brand.gold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Phone Number & OTP",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showCountryPicker = true }
                        .testTag("phone_country_code_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedCountry.flag} ${selectedCountry.dialCode}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select country code",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = phoneDigits,
                    onValueChange = { if (it.length <= 15) phoneDigits = it.filter(Char::isDigit) },
                    placeholder = { Text("Enter phone number", color = Color(0xFFA89BC8)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = authDarkFieldColors(brand.gold),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phone_number_input")
                )
            }

            AnimatedVisibility(visible = otpSent) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { if (it.length <= 6) otpCode = it.filter(Char::isDigit) },
                        label = { Text("6-Digit OTP Code", color = Color(0xFFC5B9E5)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = authDarkFieldColors(brand.gold),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_otp_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (resendSeconds > 0) "Resend in ${resendSeconds}s" else "No code received?",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD6CBEF)
                        )
                        TextButton(
                            enabled = resendSeconds == 0 && !busy,
                            onClick = { onRequireAgreement { executeSendOtp() } },
                            modifier = Modifier.testTag("phone_resend_otp_button")
                        ) {
                            Text("Resend OTP", color = if (resendSeconds == 0) brand.gold else Color.Gray)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !statusNotice.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = brand.emerald.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, brand.emerald.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = statusNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD4FFEC),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            AnimatedVisibility(visible = !statusError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = statusError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFD6DC)
                        )
                        TextButton(
                            onClick = onFallbackGoogle,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Continue with Google instead →", color = brand.gold, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (!otpSent) {
                OutlinedButton(
                    onClick = { onRequireAgreement { executeSendOtp() } },
                    enabled = !busy,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = brand.gold.copy(alpha = 0.12f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("phone_send_otp_button")
                ) {
                    Icon(Icons.Default.Sms, contentDescription = null, tint = brand.gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (busy) "Sending OTP..." else "Send Verification Code")
                }
            } else {
                LalaGradientButton(
                    text = if (busy) "Verifying..." else "Verify OTP & Continue",
                    icon = Icons.Default.Verified,
                    enabled = !busy && otpCode.length == 6,
                    testTagName = "phone_verify_otp_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val vId = verificationId
                        if (vId.isNullOrBlank() || otpCode.length != 6) {
                            statusError = "Please enter the valid 6-digit OTP code."
                        } else {
                            busy = true
                            statusError = null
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
                                    statusError = msg
                                }
                            )
                        }
                    }
                )
            }
        }
    }

    if (showCountryPicker) {
        var filter by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showCountryPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Text("Select Country / Dial Code", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Search country or code...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                val matches = supportedDialCountries.filter {
                    filter.isBlank() || it.name.contains(filter, ignoreCase = true) || it.dialCode.contains(filter)
                }
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(matches) { item ->
                        ListItem(
                            headlineContent = { Text("${item.flag}  ${item.name}") },
                            trailingContent = { Text(item.dialCode, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.clickable {
                                selectedCountry = item
                                showCountryPicker = false
                            }
                        )
                    }
                }
            }
        }
    }
}

enum class EmailAuthTab(val label: String) {
    SIGN_IN("Sign In"),
    REGISTER("Register"),
    RESET("Reset")
}

@Composable
fun EmailAuthContainerCard(
    isRegisterSelectedGlobally: Boolean,
    onRequireAgreement: (onAccepted: () -> Unit) -> Unit,
    onFallbackGoogle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val brand = LocalLalaBrand.current

    var mode by remember(isRegisterSelectedGlobally) {
        mutableStateOf(if (isRegisterSelectedGlobally) EmailAuthTab.REGISTER else EmailAuthTab.SIGN_IN)
    }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isSuccessMessage by remember { mutableStateOf(false) }

    val passwordStrength = remember(password) {
        var score = 0
        if (password.length >= 8) score++
        if (password.any(Char::isUpperCase) && password.any(Char::isLowerCase)) score++
        if (password.any(Char::isDigit)) score++
        score
    }

    fun handleEmailSubmit() {
        val trimmedEmail = email.trim()
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            isSuccessMessage = false
            feedbackMessage = "Please enter a valid email address."
            return
        }
        when (mode) {
            EmailAuthTab.RESET -> {
                busy = true
                AuthManager.sendPasswordReset(
                    email = trimmedEmail,
                    scope = scope,
                    onSuccess = { msg ->
                        busy = false
                        isSuccessMessage = true
                        feedbackMessage = msg
                    },
                    onError = { msg ->
                        busy = false
                        isSuccessMessage = false
                        feedbackMessage = msg
                    }
                )
            }
            EmailAuthTab.REGISTER -> {
                if (displayName.trim().length < 2) {
                    isSuccessMessage = false
                    feedbackMessage = "Please enter a creator name (2+ characters)."
                    return
                }
                if (password.length < 8) {
                    isSuccessMessage = false
                    feedbackMessage = "Password must be at least 8 characters."
                    return
                }
                if (password != confirmPassword) {
                    isSuccessMessage = false
                    feedbackMessage = "Passwords do not match."
                    return
                }
                isSuccessMessage = false
                feedbackMessage = "Email/Password registration requires enabling the Email/Password provider in Firebase Console Authentication. Use Continue with Google above for instant verified access."
            }
            EmailAuthTab.SIGN_IN -> {
                if (password.length < 6) {
                    isSuccessMessage = false
                    feedbackMessage = "Enter your account password (6+ characters)."
                    return
                }
                isSuccessMessage = false
                feedbackMessage = "Email/Password sign-in requires enabling the Email/Password provider in Firebase Console Authentication. Use Continue with Google above for instant verified access."
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xCC160D2B),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("auth_email_container")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = null,
                        tint = brand.gold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Email & Password",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }

                // Compact inline mode pills
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    EmailAuthTab.entries.forEach { tab ->
                        val selected = mode == tab
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    mode = tab
                                    feedbackMessage = null
                                }
                                .testTag("email_mode_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (mode == EmailAuthTab.REGISTER) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { if (it.length <= 50) displayName = it },
                    label = { Text("Creator Name", color = Color(0xFFC5B9E5)) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = brand.gold) },
                    singleLine = true,
                    colors = authDarkFieldColors(brand.gold),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("email_register_name_input")
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email Address", color = Color(0xFFC5B9E5)) },
                leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null, tint = brand.gold) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = authDarkFieldColors(brand.gold),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("email_address_input")
            )

            if (mode != EmailAuthTab.RESET) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password", color = Color(0xFFC5B9E5)) },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = brand.gold) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility",
                                tint = Color(0xFFC5B9E5)
                            )
                        }
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = authDarkFieldColors(brand.gold),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("email_password_input")
                )
            }

            if (mode == EmailAuthTab.REGISTER) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val barColor = when (passwordStrength) {
                        3 -> brand.emerald
                        2 -> brand.gold
                        else -> brand.rose
                    }
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(if (idx < passwordStrength) barColor else Color.White.copy(alpha = 0.18f))
                        )
                    }
                    Text(
                        text = when (passwordStrength) {
                            3 -> "Strong"
                            2 -> "Good"
                            else -> "Weak"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = barColor
                    )
                }

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Password", color = Color(0xFFC5B9E5)) },
                    leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = brand.gold) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = authDarkFieldColors(brand.gold),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("email_confirm_password_input")
                )
            }

            if (mode == EmailAuthTab.SIGN_IN) {
                Text(
                    text = "Forgot password?",
                    style = MaterialTheme.typography.labelMedium,
                    color = brand.gold,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clickable {
                            mode = EmailAuthTab.RESET
                            feedbackMessage = null
                        }
                        .testTag("email_forgot_password_link")
                )
            }

            AnimatedVisibility(visible = !feedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSuccessMessage) brand.emerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, if (isSuccessMessage) brand.emerald else MaterialTheme.colorScheme.error)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        if (!isSuccessMessage) {
                            TextButton(
                                onClick = onFallbackGoogle,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Continue with Google instead →", color = brand.gold, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { onRequireAgreement { handleEmailSubmit() } },
                enabled = !busy,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("email_primary_submit_button")
            ) {
                Text(
                    text = when (mode) {
                        EmailAuthTab.SIGN_IN -> "Sign In with Email"
                        EmailAuthTab.REGISTER -> "Create LALA LIVE Account"
                        EmailAuthTab.RESET -> if (busy) "Sending Reset Link..." else "Send Password Reset Email"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun authDarkFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = accent,
    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
    cursorColor = accent
)

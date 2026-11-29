package com.example.ui.screens

import androidx.compose.runtime.Composable
import com.example.data.DefaultLegalPolicies
import com.example.data.LegalPolicyConfig
import com.example.ui.auth.LoginScreen

/**
 * Modern Lala Live Authentication Screen entry point.
 * Delegates directly to [LoginScreen] so all auth entry points share the
 * rotating model photo slideshow, prominent LALA LIVE brand logo, and
 * compact Google, Facebook, Instagram, and TikTok social login buttons.
 */
@Composable
fun AuthScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onGoogleSignIn: () -> Unit,
    onAppleSignIn: () -> Unit,
    onFacebookSignIn: () -> Unit,
    onExternalAuthSuccess: () -> Unit,
    onInstagramSignIn: () -> Unit = onFacebookSignIn,
    onTikTokSignIn: () -> Unit = onAppleSignIn,
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create()
) {
    LoginScreen(
        isLoading = isLoading,
        errorMessage = errorMessage,
        onGoogleSignIn = onGoogleSignIn,
        onFacebookSignIn = onFacebookSignIn,
        onInstagramSignIn = onInstagramSignIn,
        onAppleSignIn = onAppleSignIn,
        onExternalAuthSuccess = onExternalAuthSuccess,
        onTikTokSignIn = onTikTokSignIn,
        legalPolicy = legalPolicy
    )
}

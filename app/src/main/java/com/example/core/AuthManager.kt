package com.example.core

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object AuthManager {
    private const val TAG = "Auth"
    private val autoSignInRunning = java.util.concurrent.atomic.AtomicBoolean(false)
    private val manualSignInRunning = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun mapFriendlyAuthError(e: Throwable, fallback: String): String {
        val msg = e.message.orEmpty()
        return when {
            e is com.google.firebase.FirebaseTooManyRequestsException ||
                msg.contains("TOO_MANY_ATTEMPTS", ignoreCase = true) ||
                msg.contains("quota", ignoreCase = true) ->
                "Too many sign-in attempts right now. Please wait a few seconds and try again."
            e is com.google.firebase.FirebaseNetworkException ||
                msg.contains("network", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ->
                "Network connection is unstable. Please check your internet and try again."
            msg.contains("16:") || msg.contains("reauth", ignoreCase = true) ->
                "Google Sign-In session needs refresh. Please tap Login with Gmail again."
            else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
        }
    }

    private suspend fun signInWithGoogleTokenResilient(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                Firebase.auth.signInWithCredential(credential).await()
                return
            } catch (e: com.google.firebase.FirebaseNetworkException) {
                lastError = e
                kotlinx.coroutines.delay(500L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Google Sign-In failed due to network error.")
    }

    private const val PREFS_AUTH = "lala_auth_prefs"
    private const val KEY_EXPLICIT_SIGNED_OUT = "user_signed_out_explicitly"

    fun markExplicitSignOut(context: Context, signedOut: Boolean) {
        runCatching {
            context.getSharedPreferences(PREFS_AUTH, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_EXPLICIT_SIGNED_OUT, signedOut)
                .apply()
        }
    }

    fun isExplicitlySignedOut(context: Context): Boolean {
        return runCatching {
            context.getSharedPreferences(PREFS_AUTH, Context.MODE_PRIVATE)
                .getBoolean(KEY_EXPLICIT_SIGNED_OUT, false)
        }.getOrDefault(false)
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager?,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        if (isExplicitlySignedOut(context)) {
            onUnauthenticated()
            return
        }
        if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
            onAuthSuccess()
            return
        }
        if (credentialManager == null) {
            onUnauthenticated()
            return
        }
        if (!autoSignInRunning.compareAndSet(false, true)) return
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Throwable) {
            autoSignInRunning.set(false)
            onUnauthenticated()
            return
        }
        if (clientId.isBlank()) {
            autoSignInRunning.set(false)
            onUnauthenticated()
            return
        }
        val request = try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
        } catch (_: Throwable) {
            autoSignInRunning.set(false)
            onUnauthenticated()
            return
        }

        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    signInWithGoogleTokenResilient(token)
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: NoCredentialException) {
                onUnauthenticated()
            } catch (_: Throwable) {
                onUnauthenticated()
            } finally {
                autoSignInRunning.set(false)
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager?,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        if (credentialManager == null) {
            onAuthError("Google Sign-In is unavailable on this device. Please use Email & Password.")
            return
        }
        if (!manualSignInRunning.compareAndSet(false, true)) return
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Throwable) {
            manualSignInRunning.set(false)
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val activity = context as? Activity
        if (activity == null) {
            manualSignInRunning.set(false)
            onAuthError("Activity context unavailable for Google Sign-In")
            return
        }
        val request = try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
        } catch (t: Throwable) {
            manualSignInRunning.set(false)
            onAuthError(mapFriendlyAuthError(t, "Google Sign-In is unavailable right now."))
            return
        }

        scope.launch {
            try {
                // Ensure any cached credential selection is flushed so the user can choose any Gmail account
                if (isExplicitlySignedOut(context)) {
                    kotlinx.coroutines.withTimeoutOrNull(900L) {
                        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                    }
                }
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    signInWithGoogleTokenResilient(token)
                    markExplicitSignOut(context, false)
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type received.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google account available on device: ${e.message}", e)
                onAuthError("No Google account found on this device. Add a Google account or sign in with Email & Password.")
            } catch (t: Throwable) {
                Log.e(TAG, "Google Sign-In failed", t)
                onAuthError(mapFriendlyAuthError(t, "Google Sign-In failed. Please try again."))
            } finally {
                manualSignInRunning.set(false)
            }
        }
    }

    fun signInWithOAuthProvider(
        context: Context,
        providerId: String, // e.g. "facebook.com", "oidc.instagram", "oidc.tiktok", "apple.com"
        providerDisplayName: String,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit
    ) {
        val activity = context as? Activity
        if (activity == null) {
            onAuthError("Activity context unavailable for $providerDisplayName sign-in.")
            return
        }
        val provider = OAuthProvider.newBuilder(providerId)
            .apply {
                when (providerId) {
                    "apple.com" -> setScopes(listOf("email", "name"))
                    "facebook.com" -> setScopes(listOf("public_profile", "email"))
                    "oidc.instagram" -> setScopes(listOf("user_profile", "email"))
                    "oidc.tiktok" -> setScopes(listOf("user.info.basic"))
                }
            }
            .build()

        val auth = Firebase.auth
        val pending = auth.pendingAuthResult
        val task = pending ?: auth.startActivityForSignInWithProvider(activity, provider)
        task.addOnSuccessListener {
            onAuthSuccess()
        }.addOnFailureListener { e ->
            Log.w(TAG, "$providerDisplayName OAuth sign-in failed: ${e.message}", e)
            onAuthError(
                "$providerDisplayName Sign-In could not complete. Ensure the $providerDisplayName provider is enabled in Firebase Authentication (${e.localizedMessage ?: "Provider not configured"})."
            )
        }
    }

    /**
     * Passwordless Email Verification via Firebase Email Link (sends verification code/link to email
     * using Firebase passwordless authentication).
     */
    fun sendEmailVerificationLink(
        context: Context,
        email: String,
        scope: CoroutineScope,
        onLinkSent: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim()
        val encodedEmail = android.net.Uri.encode(cleanEmail)
        val actionCodeSettings = com.google.firebase.auth.ActionCodeSettings.newBuilder()
            .setUrl("https://lalalive.app/verify?email=$encodedEmail")
            .setHandleCodeInApp(true)
            .setAndroidPackageName(context.packageName, true, "1")
            .build()

        scope.launch {
            try {
                Firebase.auth.sendSignInLinkToEmail(cleanEmail, actionCodeSettings).await()
                context.getSharedPreferences("lala_auth_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("pending_email_link_address", cleanEmail)
                    .apply()
                onLinkSent("Verification link sent to $cleanEmail. Open the email or paste the verification link below to create your Lala ID.")
            } catch (e: Exception) {
                Log.w(TAG, "Email verification link failed: ${e.message}", e)
                onError(
                    "Email link verification requires enabling Email Link (passwordless sign-in) in Firebase Console Authentication. (${e.localizedMessage ?: "Provider not enabled"})"
                )
            }
        }
    }

    fun completeEmailVerificationLink(
        email: String,
        emailLinkOrCode: String,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim()
        val link = emailLinkOrCode.trim()
        if (!Firebase.auth.isSignInWithEmailLink(link)) {
            onError("Paste the full verification link received in your email inbox to complete sign-in.")
            return
        }
        scope.launch {
            try {
                Firebase.auth.signInWithEmailLink(cleanEmail, link).await()
                onSuccess()
            } catch (e: Exception) {
                Log.w(TAG, "Email link completion failed: ${e.message}", e)
                onError(e.localizedMessage ?: "Verification failed. Please request a fresh verification email.")
            }
        }
    }

    fun startPhoneVerification(
        context: Context,
        e164PhoneNumber: String,
        onCodeSent: (verificationId: String) -> Unit,
        onAutoVerified: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context as? Activity
        if (activity == null) {
            onError("Activity context unavailable for Phone verification.")
            return
        }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Firebase.auth.signInWithCredential(credential)
                    .addOnSuccessListener { onAutoVerified() }
                    .addOnFailureListener { e ->
                        onError(e.localizedMessage ?: "Phone sign-in failed.")
                    }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w(TAG, "Phone OTP verification failed: ${e.message}", e)
                onError(
                    "Phone OTP requires enabling the Phone provider in Firebase Console Authentication. (${e.localizedMessage ?: "Verification unavailable"})"
                )
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId)
            }
        }

        val options = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(e164PhoneNumber)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    fun verifyPhoneOtp(
        verificationId: String,
        otpCode: String,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            try {
                val credential = PhoneAuthProvider.getCredential(verificationId, otpCode)
                Firebase.auth.signInWithCredential(credential).await()
                onSuccess()
            } catch (e: Exception) {
                Log.w(TAG, "OTP sign-in failed", e)
                onError(e.localizedMessage ?: "Invalid OTP code. Please check and try again.")
            }
        }
    }

    fun signInWithEmailPassword(
        email: String,
        password: String,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            onError("Please enter a valid email address.")
            return
        }
        if (password.length < 6) {
            onError("Password must be at least 6 characters.")
            return
        }
        scope.launch {
            try {
                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
                onSuccess()
            } catch (e: Exception) {
                Log.w(TAG, "Email/password sign-in failed", e)
                onError(e.localizedMessage ?: "Sign-in failed. Please check your email and password.")
            }
        }
    }

    fun createAccountWithEmailPassword(
        email: String,
        password: String,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            onError("Please enter a valid email address.")
            return
        }
        if (password.length < 6) {
            onError("Password must be at least 6 characters.")
            return
        }
        scope.launch {
            try {
                Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                onSuccess()
            } catch (e: Exception) {
                Log.w(TAG, "Email/password registration failed", e)
                onError(e.localizedMessage ?: "Account creation failed. Please try again.")
            }
        }
    }

    fun sendPasswordReset(
        email: String,
        scope: CoroutineScope,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            try {
                Firebase.auth.sendPasswordResetEmail(email.trim()).await()
                onSuccess("Password reset link sent to ${email.trim()}. Check your inbox.")
            } catch (e: Exception) {
                Log.w(TAG, "Password reset failed", e)
                onError(
                    "Email password reset requires enabling Email/Password in Firebase Console Authentication. (${e.localizedMessage ?: "Request failed"})"
                )
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager?,
        scope: CoroutineScope,
        context: Context? = null,
        onSignOutComplete: () -> Unit = {}
    ) {
        if (context != null) {
            markExplicitSignOut(context, true)
        }
        // Immediately sign out Firebase Auth synchronously so UI never stays stuck logged in
        runCatching { Firebase.auth.signOut() }
        onSignOutComplete()
        // Clear CredentialManager state with a bounded timeout in the background so next sign-in opens Gmail chooser
        scope.launch {
            withContext(NonCancellable) {
                kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                    try {
                        credentialManager?.clearCredentialState(ClearCredentialStateRequest())
                    } catch (e: Throwable) {
                        Log.w(TAG, "Failed to clear credential state: ${e.message}")
                    }
                }
            }
        }
    }
}

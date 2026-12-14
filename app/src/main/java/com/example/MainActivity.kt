package com.example

import android.Manifest
import android.app.Application
import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.AuthManager
import com.example.core.configureAppCheck
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LalaLocalization
import com.example.core.i18n.LalaLocalizedApp
import com.example.core.i18n.LocalLalaStrings
import com.example.data.DefaultLegalPolicies
import com.example.data.LegalPolicyConfig
import com.example.data.LegalPolicyRepository
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.data.level.LevelConfig
import com.example.data.media.MediaUploadState
import com.example.live.LiveSessionForegroundService
import com.example.ui.auth.LoginScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.example.notifications.AppForegroundTracker
import com.example.notifications.FcmTokenRepository
import com.example.notifications.LalaNotificationChannels
import com.example.notifications.LalaNotificationDispatcher
import com.example.notifications.LalaNotificationPayload
import com.example.notifications.LalaNotificationType
import com.example.notifications.NotificationPermissionHelper
import com.example.ui.components.CosmeticsInventoryScreen
import com.example.ui.components.ForegroundPushBanner
import com.example.ui.components.SmartConnectivityBanner
import com.example.ui.components.LalaLuxuryColors
import com.example.ui.components.LalaNavTabSpec
import com.example.ui.components.LalaRoyalBottomNavBar
import com.example.ui.components.LevelUpCelebrationOverlay
import com.example.ui.components.MediaUploadStatusBanner
import com.example.ui.components.MiniLivePlayerOverlay
import com.example.ui.screens.*
import com.example.ui.social.*
import com.example.ui.theme.LalaLiveTheme
import com.example.viewmodel.AgentManagementViewModel
import com.example.viewmodel.EnterpriseViewModel
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.SocialEconomyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val activeIcon: ImageVector
) {
    EXPLORE("Live", Icons.Outlined.LiveTv, Icons.Rounded.LiveTv),
    PARTY("Party", Icons.Outlined.Campaign, Icons.Rounded.Campaign),
    SQUARE("Moments", Icons.Outlined.Explore, Icons.Rounded.Explore),
    MESSAGE("Message", Icons.Outlined.ChatBubbleOutline, Icons.Rounded.ChatBubble),
    ME("Me", Icons.Outlined.PersonOutline, Icons.Rounded.Person)
}

private sealed interface OverlayRoute {
    data class GoLive(val startParty: Boolean) : OverlayRoute
    data class LiveRoomView(val room: LiveRoom) : OverlayRoute
    data object LiveSummary : OverlayRoute
    data object StreamerCenter : OverlayRoute
    data object Ranking : OverlayRoute
    data object Reward : OverlayRoute
    data object Store : OverlayRoute
    data object Invite : OverlayRoute
    data object MedalWall : OverlayRoute
    data class Wallet(val initialTab: String) : OverlayRoute
    data object Vip : OverlayRoute
    data object Bag : OverlayRoute
    data object WatchHistory : OverlayRoute
    data object Settings : OverlayRoute
    data class AgentCenter(val section: String) : OverlayRoute
    data object AgentRanking : OverlayRoute
    data object CoinsTrading : OverlayRoute
    data object HelpCenter : OverlayRoute
    data object HelpAndSupport : OverlayRoute
    data object CoinSellerPortal : OverlayRoute
    data object HostPortal : OverlayRoute
    data object BdPortal : OverlayRoute
    data class InfoPage(val dest: ProfileDestination) : OverlayRoute
    data class SocialHub(val initialTab: Int = 0) : OverlayRoute
    data class MyAgency(val initialSponsorLinkOrCode: String? = null) : OverlayRoute
    data class GiftCenter(val initialRecipient: PublicProfile? = null) : OverlayRoute
    data object CallHistory : OverlayRoute
    data object ProfileDetail : OverlayRoute
    data object EditProfileData : OverlayRoute
    data object LevelGallery : OverlayRoute
    data object CosmeticsCenter : OverlayRoute
    data object HostDiamondWallet : OverlayRoute
    data object FaceVerification : OverlayRoute
    data object DeviceManagement : OverlayRoute
    data object CustomerService : OverlayRoute
    data object FansClub : OverlayRoute
    data object GameCenter : OverlayRoute
    data object FruitRoller : OverlayRoute
    data object EventCenter : OverlayRoute
    data object Visitors : OverlayRoute
    data object AdminPanel : OverlayRoute
    data object PayrollOrders : OverlayRoute
    data class OwnerCoinsAndId(val initialTab: Int = 0) : OverlayRoute
    data object VideoMatchHub : OverlayRoute
    data object GuardianCenter : OverlayRoute
    data object SupportFund : OverlayRoute
}

class MainActivity : ComponentActivity() {
    private var isLiveRoomOpenForPip: Boolean = false
    private val _restoreLiveRoomNonce = MutableStateFlow(0L)
    private val restoreLiveRoomNonce: StateFlow<Long> = _restoreLiveRoomNonce.asStateFlow()
    private val _appResumedNonce = MutableStateFlow(0L)
    private val appResumedNonce: StateFlow<Long> = _appResumedNonce.asStateFlow()
    private val _pendingNotificationTap = MutableStateFlow<LalaNotificationPayload?>(null)
    private val pendingNotificationTap: StateFlow<LalaNotificationPayload?> = _pendingNotificationTap.asStateFlow()
    private val _pendingCallIntentAction = MutableStateFlow<Pair<String, String>?>(null)
    private val pendingCallIntentAction: StateFlow<Pair<String, String>?> = _pendingCallIntentAction.asStateFlow()
    private val _pendingAgencySponsorDeepLink = MutableStateFlow<String?>(null)
    private val pendingAgencySponsorDeepLink: StateFlow<String?> = _pendingAgencySponsorDeepLink.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mandatory: Configure Firebase App Check BEFORE Firestore / ViewModels / Firebase calls
        configureAppCheck(this, intent)
        LalaApplication.ensureFirestorePersistenceConfigured(this)
        LalaNotificationChannels.ensureCreated(this)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            LalaLiveAppRoot(
                restoreLiveRoomNonce = restoreLiveRoomNonce,
                appResumedNonce = appResumedNonce,
                pendingNotificationTap = pendingNotificationTap,
                pendingCallIntentAction = pendingCallIntentAction,
                pendingAgencySponsorDeepLink = pendingAgencySponsorDeepLink,
                onConsumeNotificationTap = { _pendingNotificationTap.value = null },
                onConsumeCallIntentAction = { _pendingCallIntentAction.value = null },
                onConsumeAgencySponsorDeepLink = { _pendingAgencySponsorDeepLink.value = null },
                onLiveRoomOpenChanged = { open ->
                    isLiveRoomOpenForPip = open
                    updateAutoPipParams(open)
                }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        AppForegroundTracker.setForeground(true)
        _appResumedNonce.value = System.currentTimeMillis()
    }

    override fun onStop() {
        AppForegroundTracker.setForeground(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(LiveSessionForegroundService.EXTRA_RESTORE_LIVE_ROOM, false) == true) {
            _restoreLiveRoomNonce.value = System.currentTimeMillis()
        }
        val callAction = intent?.getStringExtra("lala_call_action").orEmpty()
        val actionCallId = intent?.getStringExtra("lala_call_id").orEmpty()
        if (callAction.isNotBlank() && actionCallId.isNotBlank()) {
            _pendingCallIntentAction.value = actionCallId to callAction
            intent?.removeExtra("lala_call_action")
        }
        val tappedPayload = LalaNotificationPayload.fromLaunchIntent(intent)
        if (tappedPayload != null) {
            _pendingNotificationTap.value = tappedPayload
            // Clear extras so configuration changes / resume never re-trigger the same notification tap
            intent?.removeExtra(LalaNotificationPayload.EXTRA_FROM_FCM_NOTIFICATION)
            intent?.removeExtra(LalaNotificationPayload.EXTRA_TYPE)
            intent?.removeExtra(LalaNotificationPayload.EXTRA_CONV_ID)
            intent?.removeExtra(LalaNotificationPayload.EXTRA_ROOM_ID)
            intent?.removeExtra(LalaNotificationPayload.EXTRA_CALL_ID)
        }
        val deepUri = intent?.data
        if (deepUri != null) {
            val isAgencyOpenLink = (deepUri.scheme == "lalalive" && deepUri.host == "agency") ||
                (deepUri.host == "lalalive.app" && deepUri.path?.startsWith("/agency/open") == true)
            if (isAgencyOpenLink) {
                val sponsorParam = deepUri.getQueryParameter("sponsorId")
                    ?: deepUri.getQueryParameter("code")
                    ?: deepUri.getQueryParameter("ref")
                    ?: deepUri.toString()
                if (sponsorParam.isNotBlank()) {
                    _pendingAgencySponsorDeepLink.value = sponsorParam
                    intent.data = null
                }
            }
        }
    }

    private fun updateAutoPipParams(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(9, 16))
                    .setAutoEnterEnabled(enabled)
                    .setSeamlessResizeEnabled(true)
                    .build()
                setPictureInPictureParams(params)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isLiveRoomOpenForPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(9, 16))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }
}

@Composable
private fun LalaLiveAppRoot(
    restoreLiveRoomNonce: StateFlow<Long>,
    appResumedNonce: StateFlow<Long>,
    pendingNotificationTap: StateFlow<LalaNotificationPayload?>,
    pendingCallIntentAction: StateFlow<Pair<String, String>?>,
    pendingAgencySponsorDeepLink: StateFlow<String?>,
    onConsumeNotificationTap: () -> Unit,
    onConsumeCallIntentAction: () -> Unit,
    onConsumeAgencySponsorDeepLink: () -> Unit,
    onLiveRoomOpenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectedAppLanguage by remember(context) {
        LalaLocalization.observeLanguage(context)
    }.collectAsStateWithLifecycle(initialValue = AppLanguage.ENGLISH)
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val firebaseAuth = remember {
        runCatching { Firebase.auth }.getOrNull()
    }

    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(runCatching { firebaseAuth?.currentUser }.getOrNull())
    }
    var explicitSignOut by remember { mutableStateOf(false) }
    var authBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Live CEO-published Legal Policies (Terms of Service & Privacy Policy) observed pre-login safely
    val publicLegalPolicyRepo = remember(context) {
        runCatching {
            LegalPolicyRepository(
                FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            )
        }.getOrNull()
    }
    val liveLegalPolicy by remember(publicLegalPolicyRepo) {
        if (publicLegalPolicyRepo != null) {
            com.example.core.ResilientFlow.run {
                publicLegalPolicyRepo.observeLegalPolicies()
                    .resilient("prelogin_legal", DefaultLegalPolicies.create())
            }
        } else {
            kotlinx.coroutines.flow.flowOf(DefaultLegalPolicies.create())
        }
    }.collectAsStateWithLifecycle(initialValue = DefaultLegalPolicies.create())

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose {}
        } else {
            val listener = FirebaseAuth.AuthStateListener { authInstance ->
                val next = runCatching { authInstance.currentUser }.getOrNull()
                if (next != null) {
                    explicitSignOut = false
                    // Preserve existing instance if same UID to prevent unnecessary recomposition churn
                    if (currentUser?.uid != next.uid) {
                        currentUser = next
                    }
                } else if (explicitSignOut) {
                    currentUser = null
                } else if (currentUser != null) {
                    // Guard against transient token refresh / Photo Picker background resume flickers
                    scope.launch {
                        kotlinx.coroutines.delay(2500L)
                        if (!explicitSignOut && runCatching { authInstance.currentUser }.getOrNull() == null) {
                            currentUser = null
                        }
                    }
                }
            }
            runCatching { firebaseAuth.addAuthStateListener(listener) }
            onDispose { runCatching { firebaseAuth.removeAuthStateListener(listener) } }
        }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null && credentialManager != null) {
            AuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val signedInUser = currentUser
    LalaLocalizedApp(language = selectedAppLanguage) {
    if (signedInUser == null) {
        LalaLiveTheme(darkTheme = true) {
            LoginScreen(
                isLoading = authBusy,
                errorMessage = authError,
                onGoogleSignIn = {
                    authBusy = true
                    authError = null
                    AuthManager.onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            authBusy = false
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = { msg ->
                            authBusy = false
                            authError = msg
                        },
                        onAuthCancelled = {
                            authBusy = false
                        },
                        scope = scope
                    )
                },
                onFacebookSignIn = {
                    authBusy = true
                    authError = null
                    AuthManager.signInWithOAuthProvider(
                        context = context,
                        providerId = "facebook.com",
                        providerDisplayName = "Facebook",
                        onAuthSuccess = {
                            authBusy = false
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = { msg ->
                            authBusy = false
                            authError = msg
                        }
                    )
                },
                onInstagramSignIn = {
                    authBusy = true
                    authError = null
                    AuthManager.signInWithOAuthProvider(
                        context = context,
                        providerId = "oidc.instagram",
                        providerDisplayName = "Instagram",
                        onAuthSuccess = {
                            authBusy = false
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = { msg ->
                            authBusy = false
                            authError = msg
                        }
                    )
                },
                onAppleSignIn = {
                    authBusy = true
                    authError = null
                    AuthManager.signInWithOAuthProvider(
                        context = context,
                        providerId = "apple.com",
                        providerDisplayName = "Apple",
                        onAuthSuccess = {
                            authBusy = false
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = { msg ->
                            authBusy = false
                            authError = msg
                        }
                    )
                },
                onTikTokSignIn = {
                    authBusy = true
                    authError = null
                    AuthManager.signInWithOAuthProvider(
                        context = context,
                        providerId = "oidc.tiktok",
                        providerDisplayName = "TikTok",
                        onAuthSuccess = {
                            authBusy = false
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = { msg ->
                            authBusy = false
                            authError = msg
                        }
                    )
                },
                onExternalAuthSuccess = {
                    authBusy = false
                    authError = null
                    AuthManager.markExplicitSignOut(context, false)
                    currentUser = Firebase.auth.currentUser
                },
                legalPolicy = liveLegalPolicy
            )
        }
    } else {
        key(signedInUser.uid) {
            val app = context.applicationContext as Application
            val mainVm: MainViewModel = viewModel(
                key = signedInUser.uid,
                factory = MainViewModel.factory(app, signedInUser.uid)
            )
            val enterpriseVm: EnterpriseViewModel = viewModel(
                key = "ent_${signedInUser.uid}",
                factory = EnterpriseViewModel.factory(app, signedInUser.uid)
            )
            val socialVm: SocialEconomyViewModel = viewModel(
                key = "soc_${signedInUser.uid}",
                factory = SocialEconomyViewModel.factory(app, signedInUser.uid)
            )
            val agentVm: AgentManagementViewModel = viewModel(
                key = "agt_${signedInUser.uid}",
                factory = AgentManagementViewModel.factory(app, signedInUser.uid)
            )
            val commissionVm: com.example.viewmodel.CommissionViewModel = viewModel(
                key = "comm_${signedInUser.uid}",
                factory = com.example.viewmodel.CommissionViewModelFactory(
                    com.example.data.commission.CommissionRepository(
                        FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id)),
                        Firebase.auth
                    )
                )
            )
            val virtualStoreVm: com.example.viewmodel.VirtualStoreViewModel = viewModel(
                key = "vstore_${signedInUser.uid}",
                factory = com.example.viewmodel.VirtualStoreViewModel.factory(app)
            )
            val faceVerifyVm: com.example.viewmodel.FaceVerificationViewModel = viewModel(
                key = "face_${signedInUser.uid}"
            )
            val policyVm: com.example.viewmodel.PlatformPolicyViewModel = viewModel(
                key = "pol_${signedInUser.uid}",
                factory = com.example.viewmodel.PlatformPolicyViewModel.Factory(app, signedInUser.uid)
            )
            val centralConfigVm: com.example.viewmodel.CentralConfigViewModel = viewModel(
                key = "cfg_${signedInUser.uid}"
            )
            val agencyCenterVm: com.example.viewmodel.AgencyCenterViewModel = viewModel(
                key = "agc_${signedInUser.uid}",
                factory = com.example.viewmodel.AgencyCenterViewModel.Factory(app, signedInUser.uid, false)
            )
            val payrollVm: com.example.viewmodel.PayrollViewModel = viewModel(
                key = "payroll_${signedInUser.uid}"
            )
            val prefs by mainVm.preferences.collectAsStateWithLifecycle()
            val needsProfileOnboarding by mainVm.needsProfileOnboarding.collectAsStateWithLifecycle()
            val onboardingSaving by mainVm.onboardingSaving.collectAsStateWithLifecycle()
            val onboardingProfile by mainVm.userProfile.collectAsStateWithLifecycle()
            val publishedVirtualItems by virtualStoreVm.storeItems.collectAsStateWithLifecycle()
            val virtualItemsMap = remember(publishedVirtualItems) {
                publishedVirtualItems.associateBy { it.itemId }
            }

            LalaLiveTheme(darkTheme = prefs.darkMode, themePreset = prefs.themePreset) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalVirtualItemsCatalog provides virtualItemsMap
                ) {
                    if (needsProfileOnboarding) {
                        com.example.ui.auth.ProfileOnboardingScreen(
                            initialDisplayName = onboardingProfile?.displayName
                                ?: signedInUser.displayName.orEmpty(),
                            initialCountryCode = onboardingProfile?.countryCode ?: "PK",
                            initialAvatarUri = onboardingProfile?.avatarUri
                                ?: signedInUser.photoUrl?.toString(),
                            isSaving = onboardingSaving,
                            onCompleteSetup = { name, countryCode, countryName, avatarUri ->
                                mainVm.completeProfileOnboarding(
                                    displayName = name,
                                    countryCode = countryCode,
                                    countryName = countryName,
                                    pickedAvatarUri = avatarUri
                                )
                            }
                        )
                    } else {
                        AuthenticatedLalaApp(
                            mainVm = mainVm,
                            enterpriseVm = enterpriseVm,
                            socialVm = socialVm,
                            agentVm = agentVm,
                            commissionVm = commissionVm,
                            virtualStoreVm = virtualStoreVm,
                            faceVerifyVm = faceVerifyVm,
                            policyVm = policyVm,
                            centralConfigVm = centralConfigVm,
                            agencyCenterVm = agencyCenterVm,
                            payrollVm = payrollVm,
                            restoreLiveRoomNonce = restoreLiveRoomNonce,
                            pendingNotificationTap = pendingNotificationTap,
                            pendingCallIntentAction = pendingCallIntentAction,
                            pendingAgencySponsorDeepLink = pendingAgencySponsorDeepLink,
                            appResumedNonce = appResumedNonce,
                            onConsumeNotificationTap = onConsumeNotificationTap,
                            onConsumeCallIntentAction = onConsumeCallIntentAction,
                            onConsumeAgencySponsorDeepLink = onConsumeAgencySponsorDeepLink,
                            onLiveRoomOpenChanged = onLiveRoomOpenChanged,
                            onSignOut = {
                                explicitSignOut = true
                                AuthManager.markExplicitSignOut(context, true)
                                val signingOutUid = signedInUser.uid
                                AppForegroundTracker.setActiveUserUid(null)
                                runCatching { LiveSessionForegroundService.stop(context) }
                                mainVm.suspendSessionForBanOrSignOut(stopProfileListener = true)
                                enterpriseVm.stopAllListeners()
                                socialVm.stopAllListeners()
                                virtualStoreVm.bindSession(null, false)
                                centralConfigVm.stopAll()
                                scope.launch {
                                    try {
                                        kotlinx.coroutines.withTimeoutOrNull(700L) {
                                            runCatching { socialVm.setOnlinePresence(false) }
                                            runCatching { FcmTokenRepository.unregisterCurrentDeviceToken(context, signingOutUid) }
                                        }
                                    } finally {
                                        AuthManager.signOut(credentialManager, scope, context) {
                                            currentUser = null
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun AuthenticatedLalaApp(
    mainVm: MainViewModel,
    enterpriseVm: EnterpriseViewModel,
    socialVm: SocialEconomyViewModel,
    agentVm: AgentManagementViewModel,
    commissionVm: com.example.viewmodel.CommissionViewModel,
    virtualStoreVm: com.example.viewmodel.VirtualStoreViewModel,
    faceVerifyVm: com.example.viewmodel.FaceVerificationViewModel,
    policyVm: com.example.viewmodel.PlatformPolicyViewModel,
    centralConfigVm: com.example.viewmodel.CentralConfigViewModel,
    agencyCenterVm: com.example.viewmodel.AgencyCenterViewModel,
    payrollVm: com.example.viewmodel.PayrollViewModel,
    restoreLiveRoomNonce: StateFlow<Long>,
    appResumedNonce: StateFlow<Long>,
    pendingNotificationTap: StateFlow<LalaNotificationPayload?>,
    pendingCallIntentAction: StateFlow<Pair<String, String>?>,
    pendingAgencySponsorDeepLink: StateFlow<String?>,
    onConsumeNotificationTap: () -> Unit,
    onConsumeCallIntentAction: () -> Unit,
    onConsumeAgencySponsorDeepLink: () -> Unit,
    onLiveRoomOpenChanged: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(MainTab.EXPLORE) }
    var overlayStack by remember { mutableStateOf<List<OverlayRoute>>(emptyList()) }

    LaunchedEffect(mainVm.uid) {
        payrollVm.startUserSession(mainVm.uid)
    }
    val myPayrollAgent by payrollVm.myPayrollAgent.collectAsStateWithLifecycle()
    val payrollStatusMessage by payrollVm.statusMessage.collectAsStateWithLifecycle()
    LaunchedEffect(payrollStatusMessage) {
        val (_, msg) = payrollStatusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        payrollVm.clearStatusMessage()
    }

    fun pushOverlay(route: OverlayRoute) {
        overlayStack = overlayStack + route
    }

    fun popOverlay() {
        if (overlayStack.isNotEmpty()) {
            overlayStack = overlayStack.dropLast(1)
        }
    }

    fun replaceTopOverlay(route: OverlayRoute) {
        overlayStack = overlayStack.dropLast(1) + route
    }

    // Root fallback BackHandler guarantees Android Back pops the current overlay cleanly instead of closing the app
    androidx.activity.compose.BackHandler(enabled = overlayStack.isNotEmpty()) {
        popOverlay()
    }

    LaunchedEffect(mainVm) {
        mainVm.snackbar.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(enterpriseVm) {
        enterpriseVm.snackbar.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(agentVm) {
        agentVm.snackbar.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(policyVm) {
        policyVm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(agencyCenterVm) {
        agencyCenterVm.events.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }
    val socialSnackbar by socialVm.snackbar.collectAsStateWithLifecycle()
    var lastLiveGiftFeedback by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(socialSnackbar) {
        val msg = socialSnackbar ?: return@LaunchedEffect
        lastLiveGiftFeedback = msg
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        socialVm.clearSnackbar()
    }
    LaunchedEffect(lastLiveGiftFeedback) {
        if (lastLiveGiftFeedback != null) {
            kotlinx.coroutines.delay(4_500L)
            lastLiveGiftFeedback = null
        }
    }

    val profile by mainVm.userProfile.collectAsStateWithLifecycle()
    val vToast by virtualStoreVm.toast.collectAsStateWithLifecycle()

    val isAccountRestricted = remember(profile?.accountStatus, enterpriseVm.isCeo) {
        !enterpriseVm.isCeo && (
            profile?.accountStatus.equals("banned", ignoreCase = true) ||
                profile?.accountStatus.equals("suspended", ignoreCase = true)
            )
    }

    LaunchedEffect(isAccountRestricted) {
        if (isAccountRestricted) {
            overlayStack = emptyList()
            onLiveRoomOpenChanged(false)
            mainVm.suspendSessionForBanOrSignOut(stopProfileListener = false)
            enterpriseVm.stopAllListeners()
            socialVm.stopAllListeners()
            virtualStoreVm.bindSession(null, false)
            centralConfigVm.stopAll()
        }
    }

    LaunchedEffect(mainVm.uid, isAccountRestricted) {
        if (!isAccountRestricted) {
            centralConfigVm.bindSession(mainVm.uid)
        }
    }
    val liveCoinPackages by centralConfigVm.coinPackages.collectAsStateWithLifecycle()
    val centralAppSettings by centralConfigVm.appSettings.collectAsStateWithLifecycle()
    val facePolicy = remember(centralAppSettings) { centralAppSettings.toFaceVerificationPolicy() }
    val faceBannerMsg by faceVerifyVm.bannerMessage.collectAsStateWithLifecycle()
    LaunchedEffect(faceBannerMsg) {
        val msg = faceBannerMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        faceVerifyVm.clearBannerMessage()
    }
    var faceVerifyRoleContext by remember { mutableStateOf("account") }
    var faceVerifyNotice by remember { mutableStateOf<String?>(null) }
    fun openFaceVerificationWithContext(roleContext: String = "account", notice: String? = null) {
        faceVerifyRoleContext = roleContext
        faceVerifyNotice = notice
        pushOverlay(OverlayRoute.FaceVerification)
    }

    // Defer virtual store catalog binding slightly so initial Live/Party discovery & Go Live get full priority
    LaunchedEffect(mainVm.uid, isAccountRestricted) {
        if (!isAccountRestricted) {
            kotlinx.coroutines.delay(2_500L)
            virtualStoreVm.bindSession(mainVm.uid, false)
        }
    }
    LaunchedEffect(vToast) {
        val msg = vToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        virtualStoreVm.clearToast()
    }
    val publicProfileFingerprint = remember(profile) {
        profile?.let { p ->
            listOf(
                p.userId, p.lalaId, p.displayName, p.avatarUri.orEmpty(), p.coverUri.orEmpty(),
                p.countryCode, p.bio, p.userLevel.toString(), p.streamingLevel.toString(),
                p.vipTier.toString(), p.equippedFrameId.orEmpty(), p.equippedIdFrameId.orEmpty(),
                p.assignedBadges.joinToString(","), p.role, p.agentActive.toString()
            ).joinToString("|")
        }
    }
    LaunchedEffect(publicProfileFingerprint, isAccountRestricted) {
        if (!isAccountRestricted) {
            profile?.let { socialVm.syncMyPublicProfile(it) }
        }
    }

    if (isAccountRestricted) {
        AccountRestrictedScreen(
            accountStatus = profile?.accountStatus.orEmpty(),
            lalaId = profile?.lalaId?.ifBlank { mainVm.uid.take(8) } ?: mainVm.uid.take(8),
            onSignOut = onSignOut
        )
        return
    }
    val legalConsentSaving by mainVm.legalConsentSaving.collectAsStateWithLifecycle()
    val musicState by mainVm.musicState.collectAsStateWithLifecycle()
    val connectivityState by mainVm.connectivityState.collectAsStateWithLifecycle()
    LaunchedEffect(connectivityState.lastReconnectedAtMillis) {
        if (connectivityState.lastReconnectedAtMillis != null && connectivityState.isConnected) {
            socialVm.setOnlinePresence(true)
        }
    }
    val resumeNonce by appResumedNonce.collectAsStateWithLifecycle()
    LaunchedEffect(resumeNonce) {
        if (resumeNonce > 0L) {
            mainVm.onAppResumedToForeground()
        }
    }
    val coverUploadState by mainVm.coverUploadState.collectAsStateWithLifecycle()
    val socialMediaUploadState by socialVm.mediaUploadState.collectAsStateWithLifecycle()
    val prefs by mainVm.preferences.collectAsStateWithLifecycle()
    val publicRooms by mainVm.publicRooms.collectAsStateWithLifecycle()
    val myHostRooms by mainVm.myHostRooms.collectAsStateWithLifecycle()
    val squarePosts by mainVm.squarePosts.collectAsStateWithLifecycle()
    val activePostComments by mainVm.activePostComments.collectAsStateWithLifecycle()
    val conversations by mainVm.conversations.collectAsStateWithLifecycle()
    val activeDirectMessages by mainVm.activeDirectMessages.collectAsStateWithLifecycle()
    val notifications by mainVm.notifications.collectAsStateWithLifecycle()
    val officialAnnouncements by mainVm.officialAnnouncements.collectAsStateWithLifecycle()
    val myAgent by mainVm.myAgentProfile.collectAsStateWithLifecycle()
    val effectiveCoins by mainVm.effectiveCoins.collectAsStateWithLifecycle()
    val effectivePoints by mainVm.effectivePoints.collectAsStateWithLifecycle()
    val activeRoomMsgs by mainVm.activeRoomMessages.collectAsStateWithLifecycle()
    val activeRoomSeats by mainVm.activeRoomSeats.collectAsStateWithLifecycle()
    val lastEndedRoom by mainVm.lastEndedRoom.collectAsStateWithLifecycle()

    // Minimal core Enterprise States (all heavy Policy, Wallet, Support, Agency & Portal streams are collected strictly inside their screens!)
    val myStaffRole by enterpriseVm.myStaffRole.collectAsStateWithLifecycle()
    val myCoinSeller by enterpriseVm.myCoinSeller.collectAsStateWithLifecycle()
    val myHostRecord by enterpriseVm.myHostRecord.collectAsStateWithLifecycle()
    val appSettings by enterpriseVm.appSettings.collectAsStateWithLifecycle()
    val activeBanners by enterpriseVm.activeBanners.collectAsStateWithLifecycle()

    // Essential Social Network & Gift Catalog States
    val incomingRingingCall by socialVm.incomingRingingCall.collectAsStateWithLifecycle()
    val activeCall by socialVm.activeCall.collectAsStateWithLifecycle()
    val giftCatalog by socialVm.giftCatalog.collectAsStateWithLifecycle()
    val latestGiftEffect by socialVm.latestGiftEffect.collectAsStateWithLifecycle()
    val publicProfiles by socialVm.publicProfiles.collectAsStateWithLifecycle()
    val allFollows by socialVm.follows.collectAsStateWithLifecycle()

    // Live Session, Seat Invitations & Level Config States
    val minimizedLiveSession by mainVm.minimizedLiveSession.collectAsStateWithLifecycle()
    val roomSeatInvitations by mainVm.roomSeatInvitations.collectAsStateWithLifecycle()
    val levelConfig by mainVm.levelConfig.collectAsStateWithLifecycle()
    val levelUpEvent by mainVm.levelUpEvent.collectAsStateWithLifecycle()
    val networkQuality by mainVm.networkQuality.collectAsStateWithLifecycle()
    val zegoState by mainVm.zegoState.collectAsStateWithLifecycle()
    val restoreNonce by restoreLiveRoomNonce.collectAsStateWithLifecycle()

    val followingUidSet = remember(allFollows, mainVm.uid) {
        allFollows.filter { it.followerUid == mainVm.uid }.map { it.targetUid }.toSet()
    }

    val topOverlay = overlayStack.lastOrNull()
    val appContext = LocalContext.current
    val fcmScope = rememberCoroutineScope()
    var activeForegroundPush by remember { mutableStateOf<LalaNotificationPayload?>(null) }
    var pendingOpenConvId by remember { mutableStateOf<String?>(null) }
    var pendingOpenConversation by remember { mutableStateOf<com.example.data.Conversation?>(null) }
    var notifPermissionRequested by remember(mainVm.uid) { mutableStateOf(false) }
    val pendingTap by pendingNotificationTap.collectAsStateWithLifecycle()

    // Phase 9 Presence: Sync live Online/Offline status on foreground/background + periodic 45s heartbeat
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mainVm.uid) {
        socialVm.setOnlinePresence(true)
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START,
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> socialVm.setOnlinePresence(true)
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> socialVm.setOnlinePresence(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(mainVm.uid, profile?.userId) {
        if (profile != null) {
            socialVm.setOnlinePresence(true)
        }
    }
    LaunchedEffect(mainVm.uid) {
        while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) {
            kotlinx.coroutines.delay(45_000L)
            if (AppForegroundTracker.isAppInForeground) {
                socialVm.setOnlinePresence(true)
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        fcmScope.launch {
            FcmTokenRepository.syncCurrentDeviceToken(appContext, mainVm.uid)
        }
    }

    // Phase 1 FCM: Register user UID, request Android 13+ POST_NOTIFICATIONS once per session, and sync device token
    LaunchedEffect(mainVm.uid) {
        AppForegroundTracker.setActiveUserUid(mainVm.uid)
        if (NotificationPermissionHelper.requiresRuntimePermission() &&
            !NotificationPermissionHelper.hasNotificationPermission(appContext) &&
            !notifPermissionRequested
        ) {
            notifPermissionRequested = true
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        FcmTokenRepository.syncCurrentDeviceToken(appContext, mainVm.uid)
    }

    // Collect foreground FCM pushes to display non-intrusive luxury top banner
    LaunchedEffect(mainVm.uid) {
        AppForegroundTracker.foregroundEvents.collect { payload ->
            activeForegroundPush = payload
        }
    }

    // Keep Live & Party discovery tabs fresh in real time whenever user switches tabs or returns to feed
    LaunchedEffect(currentTab, topOverlay == null) {
        if (topOverlay == null && (currentTab == MainTab.EXPLORE || currentTab == MainTab.PARTY)) {
            mainVm.refreshPublicLiveRooms()
        }
    }

    fun navigateFromNotification(payload: LalaNotificationPayload) {
        activeForegroundPush = null
        when (payload.type) {
            LalaNotificationType.MESSAGE -> {
                overlayStack = emptyList()
                currentTab = MainTab.MESSAGE
                payload.convId?.let { cid ->
                    LalaNotificationDispatcher.cancelForConversation(appContext, cid)
                    pendingOpenConvId = cid
                    mainVm.openConversation(cid)
                }
            }
            LalaNotificationType.CALL -> {
                overlayStack = emptyList()
                currentTab = MainTab.MESSAGE
                payload.callId?.let { LalaNotificationDispatcher.cancelForCall(appContext, it) }
            }
            LalaNotificationType.GIFT -> {
                overlayStack = listOf(OverlayRoute.HostDiamondWallet)
            }
            LalaNotificationType.HOST_LIVE -> {
                val targetRoom = payload.roomId?.let { rid ->
                    publicRooms.firstOrNull { it.id == rid }
                }
                if (targetRoom != null) {
                    overlayStack = listOf(OverlayRoute.LiveRoomView(targetRoom))
                } else {
                    overlayStack = emptyList()
                    currentTab = MainTab.EXPLORE
                }
            }
            LalaNotificationType.FOLLOWER -> {
                overlayStack = listOf(OverlayRoute.SocialHub(initialTab = 1))
            }
            LalaNotificationType.ROOM_INVITE -> {
                val targetRoom = payload.roomId?.let { rid ->
                    publicRooms.firstOrNull { it.id == rid }
                }
                if (targetRoom != null) {
                    overlayStack = listOf(OverlayRoute.LiveRoomView(targetRoom))
                } else {
                    overlayStack = emptyList()
                    currentTab = MainTab.PARTY
                }
            }
            LalaNotificationType.VIP -> {
                overlayStack = listOf(OverlayRoute.Vip)
            }
            LalaNotificationType.SYSTEM -> {
                overlayStack = emptyList()
                currentTab = MainTab.MESSAGE
            }
        }
    }

    val pendingCallAction by pendingCallIntentAction.collectAsStateWithLifecycle()
    LaunchedEffect(pendingCallAction, incomingRingingCall) {
        val (targetCallId, action) = pendingCallAction ?: return@LaunchedEffect
        val matchedCall = incomingRingingCall?.takeIf { it.id == targetCallId || targetCallId.isBlank() }
            ?: socialVm.callSessions.value.firstOrNull { it.id == targetCallId }
        if (matchedCall != null) {
            when (action.lowercase()) {
                "accept" -> socialVm.acceptIncomingCall(matchedCall)
                "reject" -> socialVm.rejectIncomingCall(matchedCall)
            }
            LalaNotificationDispatcher.cancelForCall(appContext, matchedCall.id)
            onConsumeCallIntentAction()
        }
    }

    LaunchedEffect(pendingTap, publicRooms.size) {
        val tapped = pendingTap ?: return@LaunchedEffect
        navigateFromNotification(tapped)
        onConsumeNotificationTap()
    }

    val pendingAgencyLink by pendingAgencySponsorDeepLink.collectAsStateWithLifecycle()
    LaunchedEffect(pendingAgencyLink) {
        val linkOrCode = pendingAgencyLink ?: return@LaunchedEffect
        pushOverlay(OverlayRoute.MyAgency(initialSponsorLinkOrCode = linkOrCode))
        onConsumeAgencySponsorDeepLink()
    }

    // Lightweight lifecycle orchestration: only attach role-portal or face-verification streams while open
    LaunchedEffect(topOverlay) {
        onLiveRoomOpenChanged(topOverlay is OverlayRoute.LiveRoomView)
        AppForegroundTracker.setActiveLiveRoom((topOverlay as? OverlayRoute.LiveRoomView)?.room?.id)

        val needsRolePortal = topOverlay is OverlayRoute.CoinSellerPortal || topOverlay is OverlayRoute.BdPortal
        if (needsRolePortal) {
            enterpriseVm.ensurePortalStreamsStarted()
        } else {
            enterpriseVm.pausePortalStreams()
        }

        if (topOverlay is OverlayRoute.FaceVerification) {
            faceVerifyVm.ensureUserObserverStarted()
        }
    }

    LaunchedEffect(restoreNonce) {
        if (restoreNonce > 0L) {
            val restored = mainVm.restoreMinimizedLiveRoom()
            if (restored != null) {
                pushOverlay(OverlayRoute.LiveRoomView(restored))
            }
        }
    }

    val isCeoAccount = remember(profile) {
        profile?.role.equals("ceo", ignoreCase = true) ||
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
                .equals("abudulrouf31@gmail.com", ignoreCase = true)
    }
    var dismissedAnnouncement by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (appSettings.maintenanceMode && !isCeoAccount) {
            Surface(
                modifier = Modifier.fillMaxSize().testTag("maintenance_mode_screen"),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = "Maintenance Mode",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = "${appSettings.appName} Maintenance",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = appSettings.announcementText.ifBlank {
                            "We are currently performing scheduled upgrades to keep LALA LIVE fast and reliable. Please check back shortly."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    if (appSettings.supportHours.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Support Hours: ${appSettings.supportHours}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("maintenance_sign_out_button")
                    ) {
                        Text("Switch Account")
                    }
                }
            }
            return@Box
        }

        AnimatedContent(
            targetState = topOverlay,
            contentKey = { route -> route?.let { it::class.simpleName } ?: "main_shell" },
            transitionSpec = {
                val openingOverlay = targetState != null && initialState == null
                val closingOverlay = targetState == null && initialState != null
                when {
                    openingOverlay -> (fadeIn(tween(210)) + slideInHorizontally(tween(230)) { it / 7 }) togetherWith
                        (fadeOut(tween(160)))
                    closingOverlay -> (fadeIn(tween(180))) togetherWith
                        (fadeOut(tween(170)) + slideOutHorizontally(tween(190)) { it / 7 })
                    else -> (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 10 }) togetherWith
                        (fadeOut(tween(160)))
                }
            },
            label = "lala_overlay_transition"
        ) { currentOverlay ->
        val topOverlay = currentOverlay
        if (topOverlay != null) {
            when (topOverlay) {
                is OverlayRoute.GoLive -> {
                    val isStartingLive by mainVm.isStartingLive.collectAsStateWithLifecycle()
                    val liveStartError by mainVm.liveStartError.collectAsStateWithLifecycle()
                    GoLiveSetupScreen(
                        initialPartyMode = topOverlay.startParty,
                        profile = profile,
                        dailyCoverUploadsUsed = mainVm.getDailyCoverUploadsUsed(),
                        zegoState = zegoState,
                        beautySettings = zegoState.beautySettings,
                        onUpdateBeautySettings = mainVm::updateBeautySettings,
                        onBindZegoPreLivePreview = mainVm::bindZegoPreLivePreview,
                        onStopZegoPreLivePreview = mainVm::stopZegoPreLivePreview,
                        onSwitchZegoCamera = mainVm::switchZegoCamera,
                        onUploadCoverPhoto = { uri, onUploaded -> mainVm.uploadLiveCoverPhoto(uri, onUploaded) },
                        onUploadPartyBackground = { uri, onUploaded -> mainVm.uploadPartyBackgroundPhoto(uri, onUploaded) },
                        friendsList = publicProfiles.filter { it.userId != mainVm.uid },
                        onInviteFriend = { friend ->
                            mainVm.startConversation(
                                friend.displayName,
                                friend.lalaId,
                                "🎉 Join my Party Room on LALA LIVE!"
                            ) {}
                            mainVm.notify("Invitation sent to ${friend.displayName}")
                        },
                        onScheduleEvent = mainVm::scheduleLiveEvent,
                        onBack = {
                            mainVm.clearLiveStartError(resetPendingLaunch = true)
                            popOverlay()
                        },
                        onOpenRanking = { pushOverlay(OverlayRoute.Ranking) },
                        onOpenFaceVerification = {
                            openFaceVerificationWithContext(
                                roleContext = "live",
                                notice = "Complete live camera face verification to unlock Go Live."
                            )
                        },
                        onOpenEditProfile = { pushOverlay(OverlayRoute.EditProfileData) },
                        requireFaceVerification = facePolicy.faceEnabled && facePolicy.requireForLive && !isCeoAccount,
                        requireProfileAndCover = appSettings.requireProfileAndCoverForLive,
                        isStartingLive = isStartingLive,
                        liveStartError = liveStartError,
                        onDismissLiveStartError = { mainVm.clearLiveStartError() },
                        onLaunchConfigured = { cfg ->
                            val isPartyRoom = cfg.roomType == "audio_party" || cfg.videoParty
                            if (isPartyRoom && !appSettings.partyRoomsEnabled && !isCeoAccount) {
                                mainVm.notify("Party rooms are currently paused by LALA LIVE administration.")
                                return@GoLiveSetupScreen
                            }
                            mainVm.startLiveRoom(
                                title = cfg.title,
                                description = null,
                                category = cfg.category,
                                language = cfg.language,
                                roomType = cfg.roomType,
                                seatCount = cfg.seatCount,
                                privateRoom = cfg.privateRoom,
                                coverUri = cfg.coverUri,
                                coverMode = cfg.coverMode,
                                allowAudienceGifts = cfg.allowAudienceGifts,
                                invisibleSpectators = cfg.invisibleSpectators,
                                micApprovalRequired = cfg.micApprovalRequired,
                                micRequestScope = cfg.micRequestScope,
                                roomIntro = cfg.roomIntro,
                                roomPassword = cfg.roomPassword,
                                videoParty = cfg.videoParty,
                                roomTheme = cfg.roomTheme,
                                requireFaceVerification = facePolicy.faceEnabled && facePolicy.requireForLive && !isCeoAccount,
                                requireProfileAndCover = appSettings.requireProfileAndCoverForLive
                            ) { created ->
                                replaceTopOverlay(OverlayRoute.LiveRoomView(created))
                                runCatching { mainVm.setZegoVideoQualityPreset(created, cfg.streamQuality) }
                            }
                        }
                    )
                }
                is OverlayRoute.LiveRoomView -> {
                    LiveRoomOverlayHost(
                        initialRoom = topOverlay.room,
                        mainVm = mainVm,
                        socialVm = socialVm,
                        profile = profile,
                        appSettings = appSettings,
                        levelConfig = levelConfig,
                        publicRooms = publicRooms,
                        myHostRooms = myHostRooms,
                        conversations = conversations,
                        activeRoomMsgs = activeRoomMsgs,
                        activeRoomSeats = activeRoomSeats,
                        effectiveCoins = effectiveCoins,
                        giftCatalog = giftCatalog,
                        latestGiftEffect = latestGiftEffect,
                        giftStatusBanner = lastLiveGiftFeedback,
                        publicProfiles = publicProfiles,
                        followingUidSet = followingUidSet,
                        networkQuality = networkQuality,
                        roomSeatInvitations = roomSeatInvitations,
                        zegoState = zegoState,
                        musicState = musicState,
                        connectivityState = connectivityState,
                        onPushOverlay = ::pushOverlay,
                        onReplaceTopOverlay = ::replaceTopOverlay,
                        onPopOverlay = ::popOverlay,
                        onOpenMessagesTab = { conv ->
                            if (conv != null) {
                                pendingOpenConvId = conv.id
                                pendingOpenConversation = conv
                            }
                            overlayStack = emptyList()
                            currentTab = MainTab.MESSAGE
                        }
                    )
                }
                OverlayRoute.LiveSummary -> {
                    LaunchedEffect(Unit) { socialVm.ensureEconomyHistoryStarted() }
                    val giftTransactions by socialVm.giftTransactions.collectAsStateWithLifecycle()
                    val endedRoom = lastEndedRoom
                    if (endedRoom?.roomType == "voice_party") {
                        val roomGifts = remember(giftTransactions, endedRoom.id) {
                            giftTransactions.filter { it.roomId == endedRoom.id }
                        }
                        val topContributors = remember(roomGifts, publicProfiles) {
                            roomGifts.groupBy { it.senderUid }
                                .map { (uid, list) ->
                                    val matchedProfile = publicProfiles.firstOrNull { it.userId == uid }
                                    PartyContributionEntry(
                                        uid = uid,
                                        name = matchedProfile?.displayName ?: list.firstOrNull()?.senderName ?: "User",
                                        avatarUri = matchedProfile?.avatarUri,
                                        totalCoins = list.sumOf { it.coinsSpent.toLong() }
                                    )
                                }
                                .sortedByDescending { it.totalCoins }
                                .take(3)
                        }
                        val giftSendersCount = remember(roomGifts) {
                            roomGifts.map { it.senderUid }.distinct().size
                        }
                        val spokenViewersCount = remember(activeRoomMsgs) {
                            activeRoomMsgs.filter { it.type == "chat" && it.senderUid.isNotBlank() }
                                .map { it.senderUid }.distinct().size
                        }
                        val onMicPeopleCount = remember(activeRoomSeats) {
                            activeRoomSeats.count { !it.occupantUid.isNullOrBlank() }.coerceAtLeast(1)
                        }
                        PartyEndedSummaryScreen(
                            room = endedRoom,
                            topContributors = topContributors,
                            giftSendersCount = giftSendersCount,
                            spokenViewersCount = spokenViewersCount,
                            onMicPeopleCount = onMicPeopleCount,
                            onOpenStreamerCenter = { replaceTopOverlay(OverlayRoute.StreamerCenter) },
                            onDone = { overlayStack = emptyList() }
                        )
                    } else {
                        LiveSummaryScreen(
                            room = endedRoom,
                            onOpenStreamerCenter = { replaceTopOverlay(OverlayRoute.StreamerCenter) },
                            onScheduleEvent = mainVm::scheduleLiveEvent,
                            onDone = { overlayStack = emptyList() }
                        )
                    }
                }
                OverlayRoute.StreamerCenter -> {
                    LaunchedEffect(Unit) { mainVm.ensureEventsAndAnnouncementsStarted() }
                    val liveEvents by mainVm.liveEvents.collectAsStateWithLifecycle()
                    StreamerCenterScreen(
                        myHostRooms = myHostRooms,
                        liveEvents = liveEvents,
                        onBack = ::popOverlay,
                        onGoLive = { pushOverlay(OverlayRoute.GoLive(startParty = false)) },
                        onScheduleEvent = mainVm::scheduleLiveEvent
                    )
                }
                OverlayRoute.Ranking -> {
                    LaunchedEffect(Unit) { socialVm.ensureEconomyHistoryStarted() }
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val giftTransactions by socialVm.giftTransactions.collectAsStateWithLifecycle()
                    RankingScreen(
                        rooms = publicRooms,
                        onBack = ::popOverlay,
                        policy = activePlatformPolicy,
                        giftTransactions = giftTransactions,
                        publicProfiles = publicProfiles,
                        onClaimYesterdayReward = { boardType, rankPos, rewardGems ->
                            policyVm.claimYesterdayLeaderboard(boardType, rankPos, rewardGems)
                        }
                    )
                }
                OverlayRoute.Reward -> {
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val myTaskClaims by policyVm.myTaskClaims.collectAsStateWithLifecycle()
                    val myGoldenApps by policyVm.myGoldenHostApplications.collectAsStateWithLifecycle()
                    val dailyAudioMins by mainVm.dailyAudioLiveMinutes.collectAsStateWithLifecycle()
                    val dailyVideoMins by mainVm.dailyVideoLiveMinutes.collectAsStateWithLifecycle()
                    PolicyTaskCenterScreen(
                        profile = profile,
                        hostRecord = myHostRecord,
                        policy = activePlatformPolicy,
                        taskClaims = myTaskClaims,
                        goldenApplications = myGoldenApps,
                        dailyAudioMinutes = dailyAudioMins,
                        dailyVideoMinutes = dailyVideoMins,
                        onClaimTask = policyVm::claimTaskReward,
                        onApplyGoldenHost = { _, _, _ -> },
                        onOpenReferralHub = { pushOverlay(OverlayRoute.Invite) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.Store -> {
                    LaunchedEffect(Unit) { virtualStoreVm.bindSession(mainVm.uid, false) }
                    val vStoreItems by virtualStoreVm.storeItems.collectAsStateWithLifecycle()
                    val vMyCollection by virtualStoreVm.myCollection.collectAsStateWithLifecycle()
                    val vBusy by virtualStoreVm.busy.collectAsStateWithLifecycle()
                    DynamicVirtualStoreScreen(
                        profile = profile,
                        storeItems = vStoreItems,
                        myCollection = vMyCollection,
                        busy = vBusy,
                        onPurchaseItem = { itemId, optionId ->
                            profile?.let { buyer -> virtualStoreVm.purchaseItem(buyer, itemId, optionId) }
                        },
                        onEquipOwnedItem = { owned ->
                            virtualStoreVm.toggleEquipItem(owned, true)
                        },
                        onOpenMyCollection = { pushOverlay(OverlayRoute.Bag) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.Invite -> {
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val myReferrals by policyVm.myReferrals.collectAsStateWithLifecycle()
                    PolicyReferralHubScreen(
                        profile = profile,
                        policy = activePlatformPolicy,
                        referrals = myReferrals,
                        onBindReferralCode = { code ->
                            policyVm.bindReferralCode(
                                inviterCode = code,
                                inviteeName = profile?.displayName ?: "Creator",
                                inviteeVerified = profile?.blueTickVerified == true || profile?.faceVerificationStatus == "verified"
                            )
                        },
                        onCopiedMessage = mainVm::notify,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.MedalWall -> MedalWallScreen(
                    myHostRoomsCount = myHostRooms.size,
                    myPostsCount = squarePosts.count { it.authorUid == mainVm.uid },
                    hasAgent = myAgent != null,
                    wealthLevel = maxOf(profile?.userLevel ?: 1, profile?.wealthLevel ?: 1).coerceAtLeast(1),
                    charmLevel = (profile?.charmLevel ?: 1).coerceAtLeast(1),
                    onBack = ::popOverlay
                )
                is OverlayRoute.Wallet -> {
                    LaunchedEffect(Unit) { mainVm.ensureWalletStreamsStarted() }
                    val officialCoinSellers by enterpriseVm.officialCoinSellers.collectAsStateWithLifecycle()
                    val lookupUser by enterpriseVm.lookupUser.collectAsStateWithLifecycle()
                    val isLookingUpUser by enterpriseVm.isLookingUpUser.collectAsStateWithLifecycle()
                    val lookupNotFoundQuery by enterpriseVm.lookupNotFoundQuery.collectAsStateWithLifecycle()
                    val walletTx by mainVm.walletTransactions.collectAsStateWithLifecycle()
                    val myWithdrawals by mainVm.myWithdrawals.collectAsStateWithLifecycle()
                    WalletScreen(
                        initialTab = topOverlay.initialTab,
                        effectiveCoins = effectiveCoins,
                        effectivePoints = effectivePoints,
                        pendingDiamonds = profile?.pendingWithdrawalDiamonds ?: 0L,
                        frozenCoins = maxOf(profile?.frozenCoins ?: 0L, profile?.frozenRechargeCoins ?: 0L),
                        financialFreezeActive = profile?.financialFreezeActive == true ||
                            profile?.coinFreezeActive == true ||
                            profile?.completeFinancialFreeze == true,
                        financialFreezeMode = profile?.financialFreezeMode.orEmpty(),
                        financialFreezeReason = profile?.financialFreezeReason.orEmpty(),
                        myLalaId = profile?.lalaId.orEmpty(),
                        userCountryCode = profile?.countryCode?.ifBlank { profile?.countryName.orEmpty() }.orEmpty().ifBlank { "PK" },
                        isCeoOrCoinAdmin = enterpriseVm.isCeo || myStaffRole?.permCoinManagement == true,
                        isCoinSeller = myCoinSeller?.active == true,
                        officialCoinSellers = officialCoinSellers,
                        coinPackages = liveCoinPackages,
                        lookupUser = lookupUser,
                        isLookingUpUser = isLookingUpUser,
                        lookupNotFoundQuery = lookupNotFoundQuery,
                        transactions = walletTx,
                        withdrawals = myWithdrawals,
                        publicProfiles = publicProfiles,
                        onLookupUserById = enterpriseVm::searchTargetUser,
                        onAutoLookupUserById = { q -> enterpriseVm.searchTargetUser(q, showNotFoundToast = false) },
                        onClearLookupUser = enterpriseVm::clearLookupUser,
                        onTopUpOrTransferCoins = { target, amount, note ->
                            val me = profile
                            when {
                                myCoinSeller?.active == true -> {
                                    enterpriseVm.transferCoinsAsSeller(
                                        target = target,
                                        amountCoins = amount,
                                        packageLabel = "Coin Seller ID Recharge",
                                        note = note.ifBlank { "Seller recharge onto ID ${target.lalaId}" }
                                    )
                                }
                                me != null -> {
                                    if (target.userId == me.userId) {
                                        mainVm.notify("Cannot send coins to your own ID.")
                                    } else {
                                        commissionVm.sendDirectCoins(me, target.userId, target.displayName, amount)
                                    }
                                }
                                else -> mainVm.notify("Profile is loading, please try again.")
                            }
                        },
                        onContactCoinSeller = { seller ->
                            val myId = profile?.lalaId.orEmpty().ifBlank { mainVm.uid.take(8) }
                            mainVm.startConversation(
                                peerName = seller.displayName,
                                peerLalaId = seller.lalaId,
                                firstMessage = "Assalam-o-Alaikum! I want to buy LALA LIVE Coins for my ID: $myId"
                            ) {
                                overlayStack = emptyList()
                                currentTab = MainTab.MESSAGE
                            }
                            mainVm.notify("Opened coin recharge chat with ${seller.displayName}")
                        },
                        onCopiedMessage = mainVm::notify,
                        onSubmitWithdrawal = { amount, method, hint ->
                            mainVm.submitWithdrawal(amount, method, hint, appSettings.minWithdrawalPoints.coerceAtLeast(100).toLong())
                        },
                        onOpenCoinsTrading = { pushOverlay(OverlayRoute.CoinsTrading) },
                        onOpenDiamondWallet = { pushOverlay(OverlayRoute.HostDiamondWallet) },
                        onOpenCustomerService = { pushOverlay(OverlayRoute.CustomerService) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.Vip -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureLevelVipStreamsStarted()
                        mainVm.refreshVipStealthPref()
                    }
                    val vipConfig by mainVm.vipConfig.collectAsStateWithLifecycle()
                    val myVipMembership by mainVm.myVipMembership.collectAsStateWithLifecycle()
                    val vipHistory by mainVm.vipHistory.collectAsStateWithLifecycle()
                    val vipStealthEntry by mainVm.vipStealthEntry.collectAsStateWithLifecycle()
                    VipMembershipCenterScreen(
                        profile = profile,
                        vipConfig = vipConfig,
                        membership = myVipMembership,
                        vipHistory = vipHistory,
                        stealthEntryEnabled = vipStealthEntry,
                        onToggleStealthEntry = mainVm::setVipStealthEntry,
                        onPurchaseOrRenew = mainVm::purchaseOrRenewVip,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.LevelGallery -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureLevelVipStreamsStarted()
                        mainVm.ensureAgencyStreamsStarted()
                    }
                    LevelGalleryScreen(
                        profile = profile,
                        levelConfig = levelConfig,
                        myHostRecord = myHostRecord,
                        myAgentProfile = myAgent,
                        onBack = ::popOverlay,
                        isCeo = enterpriseVm.isCeo,
                        onPublishLevelConfig = null,
                        onOpenCustomerService = { pushOverlay(OverlayRoute.CustomerService) }
                    )
                }
                OverlayRoute.Bag -> {
                    LaunchedEffect(Unit) { virtualStoreVm.bindSession(mainVm.uid, false) }
                    val vMyCollection by virtualStoreVm.myCollection.collectAsStateWithLifecycle()
                    val vBusy by virtualStoreVm.busy.collectAsStateWithLifecycle()
                    MyCollectionScreen(
                        profile = profile,
                        myCollection = vMyCollection,
                        busy = vBusy,
                        onToggleEquip = virtualStoreVm::toggleEquipItem,
                        onOpenStore = { pushOverlay(OverlayRoute.Store) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.WatchHistory -> {
                    LaunchedEffect(Unit) { mainVm.ensureSecondaryProfileStreamsStarted() }
                    val watchHistory by mainVm.watchHistory.collectAsStateWithLifecycle()
                    WatchHistoryScreen(
                        history = watchHistory,
                        onDeleteItem = mainVm::clearWatchHistoryItem,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.Settings -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureSecondaryProfileStreamsStarted()
                        mainVm.ensureSupportStreamsStarted()
                    }
                    val blockedUsers by mainVm.blockedUsers.collectAsStateWithLifecycle()
                    val myTickets by mainVm.mySupportTickets.collectAsStateWithLifecycle()
                    val legalPolicies by enterpriseVm.legalPolicies.collectAsStateWithLifecycle()
                    SettingsScreen(
                        profile = profile,
                        preferences = prefs,
                        blockedUsers = blockedUsers,
                        legalConsentSaving = legalConsentSaving,
                        onAcceptLegalConsent = mainVm::recordLegalConsent,
                        onDarkModeChange = mainVm::setDarkMode,
                        onThemePresetChange = mainVm::setThemePreset,
                        onLanguageChange = mainVm::setLanguage,
                        onWatchHistoryToggle = mainVm::setWatchHistoryEnabled,
                        onNotificationsToggle = mainVm::setMessageNotifications,
                        onAutoPlayToggle = mainVm::setAutoPlayVideo,
                        onUnblockUser = mainVm::unblockUser,
                        onSignOut = onSignOut,
                        onBack = ::popOverlay,
                        legalPolicy = legalPolicies,
                        onOpenHelpAndSupport = { pushOverlay(OverlayRoute.HelpAndSupport) },
                        openSupportTicketsCount = myTickets.count { it.status != "solved" },
                        canOpenAdminPanel = enterpriseVm.isCeo || myStaffRole?.active == true,
                        isCeo = enterpriseVm.isCeo,
                        onOpenAdminPanel = { pushOverlay(OverlayRoute.AdminPanel) }
                    )
                }
                is OverlayRoute.AgentCenter -> {
                    AgentCenterOverlayHost(
                        initialSection = topOverlay.section,
                        mainVm = mainVm,
                        socialVm = socialVm,
                        agentVm = agentVm,
                        policyVm = policyVm,
                        agencyCenterVm = agencyCenterVm,
                        profile = profile,
                        myAgent = myAgent,
                        effectivePoints = effectivePoints,
                        effectiveCoins = effectiveCoins,
                        publicProfiles = publicProfiles,
                        facePolicy = facePolicy,
                        isCeoAccount = isCeoAccount,
                        onOpenSupportFund = { pushOverlay(OverlayRoute.Reward) },
                        onOpenFaceVerificationForAgent = {
                            openFaceVerificationWithContext(
                                roleContext = "agent",
                                notice = "Complete live face verification before submitting your Agency application."
                            )
                        },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.AgentRanking -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureAgencyStreamsStarted()
                        socialVm.ensureAgencySocialStarted()
                    }
                    val approvedAgents by mainVm.approvedAgents.collectAsStateWithLifecycle()
                    val allRankingHosts by agencyCenterVm.allRankingHosts.collectAsStateWithLifecycle()
                    val approvedBadges by agencyCenterVm.approvedAgencyBadges.collectAsStateWithLifecycle()
                    val socialAgencyCommissions by socialVm.agencyCommissions.collectAsStateWithLifecycle()
                    com.example.ui.agent.AgencyRankScreen(
                        myAgencyUid = mainVm.uid,
                        agencies = approvedAgents,
                        allHosts = allRankingHosts,
                        commissions = socialAgencyCommissions,
                        approvedBadges = approvedBadges,
                        publicProfiles = publicProfiles,
                        onCollectReward = { rank, period ->
                            mainVm.notify("Agency Rank #$rank (${period.label}) reward claim recorded.")
                        },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.CoinsTrading -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureWalletStreamsStarted()
                        mainVm.ensureAgencyStreamsStarted()
                    }
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val myExchangeHistory by policyVm.myExchanges.collectAsStateWithLifecycle()
                    val walletTx by mainVm.walletTransactions.collectAsStateWithLifecycle()
                    CoinsTradingOverlayHost(
                        mainVm = mainVm,
                        enterpriseVm = enterpriseVm,
                        policyVm = policyVm,
                        profile = profile,
                        myAgent = myAgent,
                        myCoinSeller = myCoinSeller,
                        effectivePoints = effectivePoints,
                        effectiveCoins = effectiveCoins,
                        policy = activePlatformPolicy,
                        exchangeHistory = myExchangeHistory,
                        walletTransactions = walletTx,
                        onOpenDiamondWallet = { pushOverlay(OverlayRoute.HostDiamondWallet) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.HelpCenter -> {
                    LaunchedEffect(Unit) { mainVm.ensureSupportStreamsStarted() }
                    val supportDraft by mainVm.supportDraft.collectAsStateWithLifecycle()
                    val myTickets by mainVm.mySupportTickets.collectAsStateWithLifecycle()
                    val activeTicketMsgs by mainVm.activeTicketMessages.collectAsStateWithLifecycle()
                    HelpCenterFlowScreen(
                        currentUid = mainVm.uid,
                        draft = supportDraft,
                        myTickets = myTickets,
                        activeTicketMessages = activeTicketMsgs,
                        onSaveDraft = mainVm::saveSupportDraft,
                        onCreateTicket = mainVm::createSupportTicket,
                        onOpenTicketChat = mainVm::openTicketChat,
                        onSendTicketReply = mainVm::sendTicketReply,
                        onResolveOrRateTicket = mainVm::resolveOrRateTicket,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.HelpAndSupport -> {
                    LaunchedEffect(Unit) { mainVm.ensureSupportStreamsStarted() }
                    val myTickets by mainVm.mySupportTickets.collectAsStateWithLifecycle()
                    val activeTicketMsgs by mainVm.activeTicketMessages.collectAsStateWithLifecycle()
                    val legalPolicies by enterpriseVm.legalPolicies.collectAsStateWithLifecycle()
                    HelpAndSupportScreen(
                        myTickets = myTickets,
                        activeTicketMessages = activeTicketMsgs,
                        supportHours = appSettings.supportHours,
                        legalPolicy = legalPolicies,
                        onCreateTicket = mainVm::createSupportTicket,
                        onOpenTicketChat = mainVm::openTicketChat,
                        onSendTicketReply = mainVm::sendTicketReply,
                        onResolveOrRateTicket = mainVm::resolveOrRateTicket,
                        onSubmitSafetyReport = mainVm::submitSafetyReport,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.ProfileDetail -> UserProfileDetailScreen(
                    profile = profile,
                    prefs = prefs,
                    agentProfile = myAgent,
                    myPosts = squarePosts.filter { it.authorUid == mainVm.uid },
                    giftCatalog = giftCatalog,
                    levelConfig = levelConfig,
                    onCopyMessage = mainVm::notify,
                    onToggleOnline = { online -> socialVm.updateProfilePrivacyAndPresence(null, online) },
                    onAddPhotoToWall = { uri -> mainVm.uploadPhotoWallImage(uri) },
                    onOpenEditData = { pushOverlay(OverlayRoute.EditProfileData) },
                    onOpenGiftCenter = { pushOverlay(OverlayRoute.GiftCenter()) },
                    onOpenRanking = { pushOverlay(OverlayRoute.Ranking) },
                    onOpenSocialTab = { tabIdx -> pushOverlay(OverlayRoute.SocialHub(initialTab = tabIdx)) },
                    onOpenAuthentication = { pushOverlay(OverlayRoute.FaceVerification) },
                    onOpenMyAgency = { pushOverlay(OverlayRoute.MyAgency()) },
                    onOpenMedalWall = { pushOverlay(OverlayRoute.MedalWall) },
                    onBack = ::popOverlay
                )
                OverlayRoute.EditProfileData -> ProfileEditDataScreen(
                    profile = profile,
                    prefs = prefs,
                    onUpdateProfile = mainVm::updateProfile,
                    onUploadAvatar = { uri ->
                        socialVm.uploadProfileAvatar(uri, profile?.avatarUri) {
                            mainVm.refreshUserProfileAndWallet()
                        }
                    },
                    onUploadCover = { uri -> socialVm.uploadProfileCover(uri, profile?.coverUri) },
                    onSaveDob = mainVm::setProfileDob,
                    onSaveInterestTags = mainVm::setProfileInterestTags,
                    onSavePhotoWall = mainVm::setProfilePhotoWall,
                    onUploadPhotoWallSlot = { uri, slotIdx -> mainVm.uploadPhotoWallImage(uri, slotIdx) },
                    onOpenSettings = { pushOverlay(OverlayRoute.Settings) },
                    onCopyMessage = mainVm::notify,
                    onBack = ::popOverlay
                )
                OverlayRoute.HostDiamondWallet -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureWalletStreamsStarted()
                        socialVm.ensureEconomyHistoryStarted()
                    }
                    DisposableEffect(mainVm.uid) {
                        payrollVm.startHostStreams(mainVm.uid)
                        onDispose { payrollVm.stopHostStreams() }
                    }
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val myExchangeHistory by policyVm.myExchanges.collectAsStateWithLifecycle()
                    val myDiamondLedger by socialVm.myDiamondLedger.collectAsStateWithLifecycle()
                    val myWithdrawals by mainVm.myWithdrawals.collectAsStateWithLifecycle()
                    val walletTx by mainVm.walletTransactions.collectAsStateWithLifecycle()
                    val myHostPayrollOrders by payrollVm.myHostOrders.collectAsStateWithLifecycle()
                    val payrollBusy by payrollVm.busy.collectAsStateWithLifecycle()
                    HostDiamondWalletScreen(
                        profile = profile,
                        diamondLedger = myDiamondLedger,
                        withdrawals = myWithdrawals,
                        minWithdrawalDiamonds = appSettings.minWithdrawalPoints.coerceAtLeast(100).toLong(),
                        onRequestWithdrawal = { amount, method, hint ->
                            mainVm.submitWithdrawal(amount, method, hint, appSettings.minWithdrawalPoints.coerceAtLeast(100).toLong())
                        },
                        onBack = ::popOverlay,
                        policy = activePlatformPolicy,
                        walletTransactions = walletTx,
                        exchangeHistory = myExchangeHistory,
                        sellerCoinBalance = myCoinSeller?.coinBalance ?: 0L,
                        onSubmitPolicyWithdrawal = { gemsAmt, methodId, currency, account, role, countryCode, countryName ->
                            policyVm.submitPolicyWithdrawal(
                                userName = profile?.displayName ?: "Creator",
                                gemsAmount = gemsAmt,
                                paymentMethodId = methodId,
                                currencyCode = currency,
                                accountDetails = account,
                                roleType = role,
                                countryCode = countryCode,
                                countryName = countryName
                            )
                        },
                        onExecuteExchange = { gemsAmt, targetWallet ->
                            policyVm.executeTieredExchange(
                                userName = profile?.displayName ?: "Creator",
                                gemsAmount = gemsAmt,
                                targetWalletType = targetWallet
                            )
                        },
                        onSaveBoundWithdrawal = { countryName, methodId, methodName, account, holder ->
                            policyVm.saveBoundWithdrawalAccount(
                                countryName = countryName,
                                methodId = methodId,
                                methodName = methodName,
                                accountAddress = account,
                                holderName = holder
                            )
                        },
                        onOpenCustomerService = { pushOverlay(OverlayRoute.HelpCenter) },
                        onOpenExchangeCenter = { pushOverlay(OverlayRoute.CoinsTrading) },
                        myHostPayrollOrders = myHostPayrollOrders,
                        payrollBusy = payrollBusy,
                        onConfirmPayrollReceived = { order ->
                            payrollVm.confirmReceiptByHost(mainVm.uid, order)
                        },
                        onReportPayrollNotReceived = { order, reason ->
                            payrollVm.reportNotReceivedByHost(mainVm.uid, order, reason)
                        },
                        onCopyMessage = mainVm::notify
                    )
                }
                OverlayRoute.HostPortal -> {
                    DisposableEffect(Unit) {
                        enterpriseVm.ensurePortalStreamsStarted()
                        onDispose { enterpriseVm.pausePortalStreams() }
                    }
                    val myRewards by enterpriseVm.myRewards.collectAsStateWithLifecycle()
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val myHostViolations by policyVm.myHostViolations.collectAsStateWithLifecycle()
                    val myHostRemovals by agentVm.myHostRemovalRequests.collectAsStateWithLifecycle()
                    HostPortalScreen(
                        hostRecord = myHostRecord,
                        myRewards = myRewards,
                        hostRemovalRequests = myHostRemovals,
                        onRequestHostRemoval = agentVm::hostRequestRemoval,
                        onGoLive = { pushOverlay(OverlayRoute.GoLive(startParty = false)) },
                        onOpenDiamondWallet = { pushOverlay(OverlayRoute.HostDiamondWallet) },
                        onBack = ::popOverlay,
                        policy = activePlatformPolicy,
                        hostViolations = myHostViolations,
                        onOpenTaskCenter = { pushOverlay(OverlayRoute.Reward) }
                    )
                }
                OverlayRoute.CoinSellerPortal -> {
                    DisposableEffect(Unit) {
                        enterpriseVm.ensurePortalStreamsStarted()
                        onDispose { enterpriseVm.pausePortalStreams() }
                    }
                    val officialCoinSellers by enterpriseVm.officialCoinSellers.collectAsStateWithLifecycle()
                    val lookupUser by enterpriseVm.lookupUser.collectAsStateWithLifecycle()
                    val isLookingUpUser by enterpriseVm.isLookingUpUser.collectAsStateWithLifecycle()
                    val lookupNotFoundQuery by enterpriseVm.lookupNotFoundQuery.collectAsStateWithLifecycle()
                    val coinRecharges by enterpriseVm.coinRecharges.collectAsStateWithLifecycle()
                    val lastTransferReceipt by enterpriseVm.lastTransferReceipt.collectAsStateWithLifecycle()
                    CoinSellerPortalScreen(
                        seller = myCoinSeller,
                        officialSellers = officialCoinSellers,
                        coinPackages = liveCoinPackages,
                        lookupUser = lookupUser,
                        isLookingUpUser = isLookingUpUser,
                        lookupNotFoundQuery = lookupNotFoundQuery,
                        recharges = coinRecharges,
                        lastTransferReceipt = lastTransferReceipt,
                        onDismissReceipt = enterpriseVm::clearLastTransferReceipt,
                        onLookupUser = enterpriseVm::searchTargetUser,
                        onAutoLookupUser = { q -> enterpriseVm.searchTargetUser(q, showNotFoundToast = false) },
                        onClearLookupUser = enterpriseVm::clearLookupUser,
                        onRechargeUser = { u, amt, pkg, note ->
                            enterpriseVm.transferCoinsAsSeller(u, amt, pkg, note)
                        },
                        onBack = ::popOverlay
                    )
                }
                is OverlayRoute.OwnerCoinsAndId -> {
                    val lookupUser by enterpriseVm.lookupUser.collectAsStateWithLifecycle()
                    val isLookingUp by enterpriseVm.isLookingUpUser.collectAsStateWithLifecycle()
                    val lookupNotFound by enterpriseVm.lookupNotFoundQuery.collectAsStateWithLifecycle()
                    val recentUsers by enterpriseVm.recentRegisteredUsers.collectAsStateWithLifecycle()
                    val isLoadingRecent by enterpriseVm.isLoadingRecentUsers.collectAsStateWithLifecycle()
                    val coinTxBusy by enterpriseVm.coinTxBusy.collectAsStateWithLifecycle()
                    val lastTransferReceipt by enterpriseVm.lastTransferReceipt.collectAsStateWithLifecycle()
                    val idChangeBusy by enterpriseVm.idChangeBusy.collectAsStateWithLifecycle()
                    val lastIdChangeSummary by enterpriseVm.lastIdChangeSummary.collectAsStateWithLifecycle()
                    val directorySyncBusy by enterpriseVm.directorySyncBusy.collectAsStateWithLifecycle()
                    val ceoAllCoinSellers by enterpriseVm.ceoAllCoinSellers.collectAsStateWithLifecycle()
                    val sellerManageBusy by enterpriseVm.sellerManageBusy.collectAsStateWithLifecycle()
                    val lastSellerActionSummary by enterpriseVm.lastSellerActionSummary.collectAsStateWithLifecycle()
                    com.example.ui.screens.OwnerQuickCoinsAndIdScreen(
                        isCeo = enterpriseVm.isCeo,
                        initialTab = topOverlay.initialTab,
                        currentUserProfile = profile,
                        lookupUser = lookupUser,
                        isLookingUp = isLookingUp,
                        lookupNotFoundQuery = lookupNotFound,
                        recentUsers = recentUsers,
                        isLoadingRecentUsers = isLoadingRecent,
                        coinTxBusy = coinTxBusy,
                        lastTransferReceipt = lastTransferReceipt,
                        idChangeBusy = idChangeBusy,
                        lastIdChangeSummary = lastIdChangeSummary,
                        directorySyncBusy = directorySyncBusy,
                        hiredCoinSellers = ceoAllCoinSellers,
                        sellerManageBusy = sellerManageBusy,
                        lastSellerActionSummary = lastSellerActionSummary,
                        onSearchUser = { q ->
                            enterpriseVm.searchTargetUser(
                                query = q,
                                showNotFoundToast = true,
                                currentUserProfile = profile
                            )
                        },
                        onSelectUser = enterpriseVm::selectLookupUser,
                        onClearLookup = enterpriseVm::clearLookupUser,
                        onRefreshRecentUsers = {
                            enterpriseVm.loadRecentRegisteredUsers(
                                limit = 80,
                                currentUserProfile = profile
                            )
                        },
                        onSyncAllIds = enterpriseVm::ownerSyncAllRegisteredIds,
                        onAdjustCoins = { target, amount, direction, note ->
                            enterpriseVm.ceoDirectAdjustCoins(target, amount, direction, note)
                        },
                        onChangeUserId = { target, newId ->
                            enterpriseVm.ownerChangeUserLalaId(target, newId)
                        },
                        onHireOrUpdateCoinSeller = enterpriseVm::ceoHireOrUpdateCoinSeller,
                        onRemoveCoinSeller = enterpriseVm::ceoRemoveCoinSeller,
                        onNotify = mainVm::notify,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.AdminPanel -> {
                    AdminPanelOverlayHost(
                        mainVm = mainVm,
                        enterpriseVm = enterpriseVm,
                        centralConfigVm = centralConfigVm,
                        policyVm = policyVm,
                        agencyCenterVm = agencyCenterVm,
                        faceVerifyVm = faceVerifyVm,
                        payrollVm = payrollVm,
                        profile = profile,
                        myStaffRole = myStaffRole,
                        levelConfig = levelConfig,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.PayrollOrders -> {
                    DisposableEffect(mainVm.uid) {
                        payrollVm.startAgentStreams(mainVm.uid)
                        onDispose { payrollVm.stopAgentStreams() }
                    }
                    val pConfig by payrollVm.payrollConfig.collectAsStateWithLifecycle()
                    val availablePayrollOrders by payrollVm.availableOrders.collectAsStateWithLifecycle()
                    val myPayrollOrders by payrollVm.myPayrollOrders.collectAsStateWithLifecycle()
                    val payrollBusy by payrollVm.busy.collectAsStateWithLifecycle()
                    com.example.ui.payroll.PayrollOrdersWorkspace(
                        profile = profile,
                        isCeo = enterpriseVm.isCeo,
                        myAgent = myPayrollAgent,
                        payrollConfig = pConfig,
                        availableOrders = availablePayrollOrders,
                        myOrders = myPayrollOrders,
                        busy = payrollBusy,
                        statusMessage = payrollStatusMessage,
                        onClearStatus = payrollVm::clearStatusMessage,
                        onToggleOnline = { online -> payrollVm.toggleOnlineGrabbing(mainVm.uid, online) },
                        onGrabOrder = { order -> payrollVm.grabOrder(order, profile, enterpriseVm.isCeo) },
                        onMarkOrderPaid = { order, uri, ref -> payrollVm.markOrderPaid(order, uri, ref) },
                        onReportIssue = { order, reason -> payrollVm.reportIssueByPayroll(order, reason) },
                        onRefresh = {
                            payrollVm.startAgentStreams(mainVm.uid)
                            mainVm.notify("Payroll orders refreshed")
                        },
                        onNotify = mainVm::notify,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.BdPortal -> {
                    DisposableEffect(Unit) {
                        enterpriseVm.ensurePortalStreamsStarted()
                        onDispose { enterpriseVm.pausePortalStreams() }
                    }
                    val myRewards by enterpriseVm.myRewards.collectAsStateWithLifecycle()
                    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
                    val bdAgencies by enterpriseVm.bdAgencies.collectAsStateWithLifecycle()
                    BdPortalScreen(
                        bdAgencies = bdAgencies,
                        myRewards = myRewards,
                        onBack = ::popOverlay,
                        policy = activePlatformPolicy
                    )
                }
                OverlayRoute.FaceVerification -> {
                    val faceUiState by faceVerifyVm.uiState.collectAsStateWithLifecycle()
                    val myFaceRequests by faceVerifyVm.myRequests.collectAsStateWithLifecycle()
                    FaceVerificationScreen(
                        profile = profile,
                        uiState = faceUiState,
                        myRequests = myFaceRequests,
                        facePolicy = facePolicy,
                        roleContext = faceVerifyRoleContext,
                        mandatoryNotice = faceVerifyNotice,
                        onSubmitVerification = faceVerifyVm::submitLiveVerification,
                        onSubmitDuplicateAppeal = faceVerifyVm::submitDuplicateAppealToCeo,
                        onResetUiState = faceVerifyVm::resetUiState,
                        onCancelVerification = faceVerifyVm::cancelVerification,
                        onBack = {
                            faceVerifyNotice = null
                            faceVerifyRoleContext = "account"
                            popOverlay()
                        }
                    )
                }
                OverlayRoute.DeviceManagement -> DeviceManagementScreen(
                    currentUid = mainVm.uid,
                    profile = profile,
                    onNotify = mainVm::notify,
                    onSignOut = onSignOut,
                    onBack = ::popOverlay
                )
                OverlayRoute.CustomerService -> {
                    LaunchedEffect(Unit) { mainVm.ensureSupportStreamsStarted() }
                    val myTickets by mainVm.mySupportTickets.collectAsStateWithLifecycle()
                    val activeTicketMsgs by mainVm.activeTicketMessages.collectAsStateWithLifecycle()
                    CustomerServiceDeskScreen(
                        myTickets = myTickets,
                        activeTicketMessages = activeTicketMsgs,
                        onCreateCustomerServiceTicket = mainVm::createCustomerServiceTicket,
                        onOpenTicketChat = mainVm::openTicketChat,
                        onSendTicketReply = mainVm::sendTicketReply,
                        onResolveOrRateTicket = mainVm::resolveOrRateTicket,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.FansClub -> FansClubScreen(
                    profile = profile,
                    publicProfiles = publicProfiles,
                    onOpenSocialFollowers = {
                        popOverlay()
                        pushOverlay(OverlayRoute.SocialHub(initialTab = 2))
                    },
                    onBack = ::popOverlay
                )
                OverlayRoute.GameCenter -> GameCenterScreen(
                    effectiveCoins = effectiveCoins,
                    onOpenRecharge = { pushOverlay(OverlayRoute.Wallet("Coins")) },
                    onJoinPartyRooms = {
                        overlayStack = emptyList()
                        currentTab = MainTab.PARTY
                    },
                    onBack = ::popOverlay,
                    onOpenFruitRoller = { pushOverlay(OverlayRoute.FruitRoller) }
                )
                OverlayRoute.FruitRoller -> FruitRollerOverlayHost(
                    profile = profile,
                    onBack = ::popOverlay,
                    onOpenBuyCoins = { pushOverlay(OverlayRoute.Wallet("Coins")) }
                )
                OverlayRoute.EventCenter -> {
                    LaunchedEffect(Unit) { mainVm.ensureEventsAndAnnouncementsStarted() }
                    EventCenterScreen(
                        activeBanners = activeBanners,
                        announcements = officialAnnouncements,
                        onOpenTarget = { target ->
                            when (target.lowercase()) {
                                "invite" -> pushOverlay(OverlayRoute.Invite)
                                "store" -> pushOverlay(OverlayRoute.Store)
                                "ranking" -> pushOverlay(OverlayRoute.Ranking)
                                "agent" -> pushOverlay(OverlayRoute.AgentCenter("Make Money"))
                                else -> pushOverlay(OverlayRoute.Reward)
                            }
                        },
                        onBack = ::popOverlay
                    )
                }
                is OverlayRoute.SocialHub -> {
                    LaunchedEffect(Unit) { socialVm.ensureSocialGraphStarted() }
                    val me = profile
                    if (me != null) {
                        SocialNetworkHubScreen(
                            myProfile = me,
                            socialVm = socialVm,
                            initialTab = topOverlay.initialTab,
                            onBack = ::popOverlay,
                            onOpenChatWithUser = { target ->
                                mainVm.startDirectChatWithProfile(target) { conv ->
                                    pendingOpenConvId = conv.id
                                    pendingOpenConversation = conv
                                    mainVm.openConversation(conv.id)
                                    overlayStack = emptyList()
                                    currentTab = MainTab.MESSAGE
                                }
                            },
                            onStartAudioCall = { target ->
                                socialVm.initiateCall(me, target.userId, target.displayName, "audio", appSettings)
                            },
                            onStartVideoCall = { target ->
                                socialVm.initiateCall(me, target.userId, target.displayName, "video", appSettings)
                            },
                            onSendGiftToUser = { target -> pushOverlay(OverlayRoute.GiftCenter(initialRecipient = target)) },
                            onBlockUser = { target -> mainVm.blockUser(target.userId, target.displayName, target.lalaId) },
                            onReportUser = { target -> mainVm.submitSafetyReport("user", target.userId, "Reported from Social Network", target.displayName) },
                            rooms = publicRooms,
                            onOpenRoom = { room ->
                                mainVm.enterLiveRoomChecked(room) {
                                    pushOverlay(OverlayRoute.LiveRoomView(room))
                                }
                            }
                        )
                    } else {
                        ProfileSyncFallbackBox(
                            onRetry = mainVm::refreshUserProfileAndWallet,
                            onBack = ::popOverlay
                        )
                    }
                }
                is OverlayRoute.MyAgency -> {
                    LaunchedEffect(Unit) {
                        mainVm.ensureAgencyStreamsStarted()
                        socialVm.ensureAgencySocialStarted()
                    }
                    val approvedAgents by mainVm.approvedAgents.collectAsStateWithLifecycle()
                    val me = profile
                    if (me != null) {
                        val myHostRemovals by agentVm.myHostRemovalRequests.collectAsStateWithLifecycle()
                        val incomingInvites by agencyCenterVm.incomingHostInvitesForMe.collectAsStateWithLifecycle()
                        val approvedBadges by agencyCenterVm.approvedAgencyBadges.collectAsStateWithLifecycle()
                        val myViolations by policyVm.myHostViolations.collectAsStateWithLifecycle()
                        val badgesMap = remember(approvedBadges) { approvedBadges.associateBy { it.agencyUid } }
                        MyAgencyScreen(
                            myProfile = me,
                            myOwnAgency = myAgent,
                            approvedAgents = approvedAgents,
                            appSettings = appSettings,
                            socialVm = socialVm,
                            hostRemovalRequests = myHostRemovals,
                            onSubmitQuitAgency = agentVm::hostRequestQuitAgency,
                            onOwnerReviewHostQuit = agentVm::agentReviewHostRemoval,
                            onApplyForOwnAgency = { agencyName, country ->
                                val alreadyVerified = me.hasActiveBlueTick() && facePolicy.reuseVerified
                                if (facePolicy.faceEnabled && facePolicy.requireForAgentApply && !isCeoAccount && !alreadyVerified) {
                                    mainVm.notify("Face verification is required before registering an Agency.")
                                    openFaceVerificationWithContext(
                                        roleContext = "agent",
                                        notice = "Complete live face verification before submitting your Agency application."
                                    )
                                } else {
                                    mainVm.applyAsAgent(agencyName, country)
                                }
                            },
                            onOpenCustomerService = { pushOverlay(OverlayRoute.CustomerService) },
                            onOpenFullAgentCenter = { pushOverlay(OverlayRoute.AgentCenter("Make Money")) },
                            onNotify = mainVm::notify,
                            onBack = ::popOverlay,
                            incomingHostInvites = incomingInvites,
                            approvedBadgesByUid = badgesMap,
                            myHostViolations = myViolations,
                            onRespondHostInvite = { invite, accept ->
                                val alreadyVerified = me.hasActiveBlueTick() && facePolicy.reuseVerified
                                if (accept && facePolicy.faceEnabled && facePolicy.requireForHostApply && !isCeoAccount && !alreadyVerified) {
                                    mainVm.notify("Face verification is required to accept a Host invitation.")
                                    openFaceVerificationWithContext(
                                        roleContext = "host",
                                        notice = "Complete live face verification before joining as an Official Host."
                                    )
                                } else {
                                    agencyCenterVm.respondToHostInvite(invite, accept, me)
                                }
                            },
                            agencyCenterVm = agencyCenterVm,
                            initialSponsorLinkOrCode = topOverlay.initialSponsorLinkOrCode
                        )
                    } else {
                        ProfileSyncFallbackBox(
                            onRetry = mainVm::refreshUserProfileAndWallet,
                            onBack = ::popOverlay
                        )
                    }
                }
                is OverlayRoute.GiftCenter -> {
                    val me = profile
                    if (me != null) {
                        GiftCenterFullScreen(
                            myProfile = me,
                            appSettings = appSettings,
                            socialVm = socialVm,
                            initialRecipient = topOverlay.initialRecipient,
                            onBack = ::popOverlay
                        )
                    } else {
                        ProfileSyncFallbackBox(
                            onRetry = mainVm::refreshUserProfileAndWallet,
                            onBack = ::popOverlay
                        )
                    }
                }
                OverlayRoute.CallHistory -> {
                    val callSessions by socialVm.callSessions.collectAsStateWithLifecycle()
                    CallHistoryScreen(
                        myUid = mainVm.uid,
                        calls = callSessions,
                        onBack = ::popOverlay,
                        onCallback = { peerUid, peerName, callType ->
                            val me = profile
                            if (me != null) {
                                socialVm.initiateCall(me, peerUid, peerName, callType, appSettings)
                            } else {
                                mainVm.notify("Profile is loading, please try again")
                            }
                        }
                    )
                }
                is OverlayRoute.InfoPage -> {
                    val (title, sub, bullets) = when (topOverlay.dest) {
                        ProfileDestination.GUARDIAN -> Triple(
                            "Guardian",
                            "Become a verified Guardian of a creator's room with priority seat access and chat protection.",
                            listOf("Silver & Gold Guardian" to "Stand out at the top of the viewer list in guarded rooms.", "Entry Announcement" to "Automatic spotlight greeting whenever you enter.")
                        )
                        ProfileDestination.LEVEL -> Triple(
                            "Creator & Wealth Level",
                            "Track your dual progression across Wealth Level (supporting) and Charm Level (broadcasting).",
                            listOf("Wealth Level" to "Grows via verified coin gifting and store collections.", "Charm Level" to "Grows from valid live hours, new followers, and points earned.")
                        )
                        ProfileDestination.AUTHENTICATION -> Triple(
                            "Creator Authentication",
                            "Your Google account and Legal Agreement v2026.11-v1 are verified.",
                            listOf("Google Identity" to "Secured with Jetpack Credential Manager & Firebase Authentication.", "Host KYC" to "Submit agency or creator verification requests via Help Center.")
                        )
                        else -> Triple(
                            "Follow Lala Live",
                            "Stay updated on creator tournaments, seasonal PK festivals, and agency bonus cycles.",
                            listOf("Official Announcements" to "Read all verified notices inside Message → Official Announcement.", "24h Help Desk" to "Contact Lala Live CEO Support anytime via Help Center.")
                        )
                    }
                    ProfileFeatureInfoScreen(
                        title = title,
                        profile = profile,
                        subtitle = sub,
                        highlights = bullets,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.CosmeticsCenter -> {
                    LaunchedEffect(Unit) { mainVm.ensureSecondaryProfileStreamsStarted() }
                    val inventory by mainVm.inventory.collectAsStateWithLifecycle()
                    val me = profile
                    if (me != null) {
                        CosmeticsInventoryScreen(
                            profile = me,
                            inventory = inventory,
                            onBack = ::popOverlay,
                            onEquipFrame = mainVm::equipProfileFrame,
                            onEquipEntryEffect = mainVm::equipEntryEffect,
                            onPurchaseFrame = mainVm::purchaseProfileFrame,
                            onPurchaseEntryEffect = mainVm::purchaseEntryEffect
                        )
                    } else {
                        ProfileSyncFallbackBox(
                            onRetry = mainVm::refreshUserProfileAndWallet,
                            onBack = ::popOverlay
                        )
                    }
                }
                OverlayRoute.Visitors -> {
                    LaunchedEffect(Unit) { socialVm.ensureSocialGraphStarted() }
                    val me = profile
                    if (me != null) {
                        VisitorsScreen(
                            myProfile = me,
                            socialVm = socialVm,
                            onOpenChatWithUser = { target ->
                                mainVm.startConversation(target.displayName, target.lalaId, "Hi ${target.displayName}!") { convId ->
                                    mainVm.openConversation(convId)
                                }
                                overlayStack = emptyList()
                                currentTab = MainTab.MESSAGE
                            },
                            onBack = ::popOverlay
                        )
                    } else {
                        ProfileSyncFallbackBox(
                            onRetry = mainVm::refreshUserProfileAndWallet,
                            onBack = ::popOverlay
                        )
                    }
                }
                OverlayRoute.VideoMatchHub -> {
                    ChametCallHubScreen(
                        currentUid = mainVm.uid,
                        myCoins = effectiveCoins,
                        appSettings = appSettings,
                        publicProfiles = publicProfiles,
                        onStartVideoCall = { target ->
                            val me = profile
                            if (me != null) socialVm.initiateCall(me, target.userId, target.displayName, "video", appSettings)
                            else mainVm.notify("Profile is loading, please try again")
                        },
                        onStartAudioCall = { target ->
                            val me = profile
                            if (me != null) socialVm.initiateCall(me, target.userId, target.displayName, "audio", appSettings)
                            else mainVm.notify("Profile is loading, please try again")
                        },
                        onOpenDirectChat = { target ->
                            mainVm.startDirectChatWithProfile(target) { conv ->
                                pendingOpenConvId = conv.id
                                pendingOpenConversation = conv
                                overlayStack = emptyList()
                                currentTab = MainTab.MESSAGE
                            }
                        },
                        onOpenCallHistory = { pushOverlay(OverlayRoute.CallHistory) },
                        onOpenCoinRecharge = { pushOverlay(OverlayRoute.Wallet("Coins")) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.GuardianCenter -> {
                    GuardianCenterScreen(
                        myProfile = profile,
                        myCoins = effectiveCoins,
                        publicProfiles = publicProfiles,
                        onPurchaseGuardian = { tierId, tierTitle, costCoins, targetHost ->
                            mainVm.purchaseGuardianTier(tierId, tierTitle, costCoins, targetHost)
                        },
                        onOpenRecharge = { pushOverlay(OverlayRoute.Wallet("Coins")) },
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.SupportFund -> {
                    SupportFundScreen(
                        myProfile = profile,
                        myAgent = myAgent,
                        onSubmitGrantApplication = { grantTitle, reason ->
                            mainVm.createSupportTicket(
                                category = "Other",
                                issueDetail = "Support Fund • ${grantTitle.take(45)}",
                                description = reason,
                                reportedUserId = null
                            ) {
                                mainVm.notify("Support Fund application submitted to CEO Desk!")
                            }
                        },
                        onBack = ::popOverlay
                    )
                }
            }
        } else {
            // Compute unread count badge for Message tab (Official Announcements + Notifications + Unread Chats)
            val totalMessageUnread = remember(officialAnnouncements, prefs.readAnnouncementIds, notifications, conversations, mainVm.uid) {
                val annUnread = officialAnnouncements.count { it.id !in prefs.readAnnouncementIds }
                val notifUnread = notifications.count { !it.read }
                val chatUnread = conversations.count {
                    com.example.data.chat.ChatDeliveryStateMachine.isConversationUnread(it, mainVm.uid)
                }
                annUnread + notifUnread + chatUnread
            }

            val lalaStrings = LocalLalaStrings.current
            fun MainTab.localizedLabel(): String = when (this) {
                MainTab.EXPLORE -> lalaStrings.tabLive
                MainTab.PARTY -> lalaStrings.tabParty
                MainTab.SQUARE -> lalaStrings.tabMoments
                MainTab.MESSAGE -> lalaStrings.tabMessage
                MainTab.ME -> lalaStrings.tabMe
            }

            // Adaptive Main Shell: NavigationRail on wide/tablet screens, NavigationBar on phones
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 720.dp
                if (useRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        val railBrand = com.example.ui.theme.LocalLalaBrand.current
                        val railActive = if (railBrand.isDark) railBrand.gold else MaterialTheme.colorScheme.primary
                        NavigationRail(
                            containerColor = railBrand.navBarBg,
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val tabLabel = tab.localizedLabel()
                                val iconVec = if (selected) tab.activeIcon else tab.icon
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        if (tab == MainTab.MESSAGE && totalMessageUnread > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = Color(0xFFFF3B30), contentColor = Color.White) {
                                                        Text(if (totalMessageUnread > 99) "99+" else "$totalMessageUnread", fontSize = 9.sp)
                                                    }
                                                }
                                            ) {
                                                Icon(iconVec, contentDescription = tabLabel, modifier = Modifier.size(22.dp))
                                            }
                                        } else {
                                            Icon(iconVec, contentDescription = tabLabel, modifier = Modifier.size(22.dp))
                                        }
                                    },
                                    label = { Text(tabLabel, style = MaterialTheme.typography.labelSmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = railActive,
                                        selectedTextColor = railActive,
                                        unselectedIconColor = railBrand.inkMuted,
                                        unselectedTextColor = railBrand.inkMuted,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = if (railBrand.isDark) 0.22f else 0.14f)
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            Crossfade(
                                targetState = currentTab,
                                animationSpec = tween(durationMillis = 220),
                                label = "rail_tab_crossfade"
                            ) { activeTab ->
                                MainTabContent(
                                    currentTab = activeTab,
                                    mainVm = mainVm,
                                    enterpriseVm = enterpriseVm,
                                    socialVm = socialVm,
                                    followingUids = followingUidSet,
                                    publicProfiles = publicProfiles,
                                    profile = profile,
                                    prefs = prefs,
                                    publicRooms = publicRooms,
                                    appSettings = appSettings,
                                    activeBanners = activeBanners,
                                    squarePosts = squarePosts,
                                    activePostComments = activePostComments,
                                    conversations = conversations,
                                    activeDirectMessages = activeDirectMessages,
                                    notifications = notifications,
                                    officialAnnouncements = officialAnnouncements,
                                    effectiveCoins = effectiveCoins,
                                    effectivePoints = effectivePoints,
                                    myAgent = myAgent,
                                    myStaffRole = myStaffRole,
                                    myCoinSeller = myCoinSeller,
                                    myHostRecord = myHostRecord,
                                    myPayrollAgent = myPayrollAgent,
                                    levelConfig = levelConfig,
                                    giftCatalog = giftCatalog,
                                    onSelectTab = { currentTab = it },
                                    onPushOverlay = ::pushOverlay,
                                    pendingOpenConvId = pendingOpenConvId,
                                    pendingOpenConversation = pendingOpenConversation,
                                    onOpenDirectConversation = { conv ->
                                        pendingOpenConvId = conv.id
                                        pendingOpenConversation = conv
                                        currentTab = MainTab.MESSAGE
                                    },
                                    onConsumedPendingOpenConv = {
                                        pendingOpenConvId = null
                                        pendingOpenConversation = null
                                    }
                                )
                            }
                            val unverifiedProfile = profile
                            if (facePolicy.faceEnabled &&
                                facePolicy.requireForAllAccounts &&
                                !isCeoAccount &&
                                unverifiedProfile != null &&
                                !unverifiedProfile.hasActiveBlueTick()
                            ) {
                                AccountFaceVerificationBanner(
                                    statusCode = unverifiedProfile.faceVerificationStatus,
                                    onVerifyClick = {
                                        openFaceVerificationWithContext(
                                            roleContext = "account",
                                            notice = "Face verification is required for every LALA LIVE account to protect your identity and activate your Blue Tick."
                                        )
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(12.dp)
                                        .widthIn(max = 560.dp)
                                )
                            }
                        }
                    }
                } else {
                    val navSpecs = remember(totalMessageUnread, lalaStrings) {
                        MainTab.entries.map { tab ->
                            LalaNavTabSpec(
                                key = tab.name.lowercase(),
                                label = tab.localizedLabel(),
                                icon = tab.icon,
                                activeIcon = tab.activeIcon,
                                badgeCount = if (tab == MainTab.MESSAGE) totalMessageUnread else 0,
                                isCenterFeatured = false
                            )
                        }
                    }
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            LalaRoyalBottomNavBar(
                                tabs = navSpecs,
                                selectedIndex = MainTab.entries.indexOf(currentTab).coerceAtLeast(0),
                                onSelect = { idx ->
                                    MainTab.entries.getOrNull(idx)?.let { currentTab = it }
                                }
                            )
                        }
                    ) { innerPadding ->
                        val allDiscoverableRooms = remember(publicRooms, minimizedLiveSession) {
                            val nowMs = System.currentTimeMillis()
                            val combined = linkedMapOf<String, LiveRoom>()
                            // Only include actively live, non-stale rooms (never resurrect old ended/abandoned host rooms)
                            minimizedLiveSession?.room
                                ?.takeIf { com.example.data.live.LiveRoomLifecycleEngine.isRoomActiveAndFresh(it, nowMs) }
                                ?.let { combined[it.id] = it }
                            publicRooms
                                .filter { com.example.data.live.LiveRoomLifecycleEngine.isRoomActiveAndFresh(it, nowMs) }
                                .forEach { r ->
                                    val prev = combined[r.id]
                                    if (prev == null || r.lastHeartbeatMillis >= prev.lastHeartbeatMillis) {
                                        combined[r.id] = r
                                    }
                                }
                            combined.values.toList()
                        }
                        Box(modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
                            Crossfade(
                                targetState = currentTab,
                                animationSpec = tween(durationMillis = 220),
                                label = "phone_tab_crossfade"
                            ) { activeTab ->
                                MainTabContent(
                                    currentTab = activeTab,
                                    mainVm = mainVm,
                                    enterpriseVm = enterpriseVm,
                                    socialVm = socialVm,
                                    followingUids = followingUidSet,
                                    publicProfiles = publicProfiles,
                                    profile = profile,
                                    prefs = prefs,
                                    publicRooms = allDiscoverableRooms,
                                    appSettings = appSettings,
                                    activeBanners = activeBanners,
                                    squarePosts = squarePosts,
                                    activePostComments = activePostComments,
                                    conversations = conversations,
                                    activeDirectMessages = activeDirectMessages,
                                    notifications = notifications,
                                    officialAnnouncements = officialAnnouncements,
                                    effectiveCoins = effectiveCoins,
                                    effectivePoints = effectivePoints,
                                    myAgent = myAgent,
                                    myStaffRole = myStaffRole,
                                    myCoinSeller = myCoinSeller,
                                    myHostRecord = myHostRecord,
                                    myPayrollAgent = myPayrollAgent,
                                    levelConfig = levelConfig,
                                    giftCatalog = giftCatalog,
                                    onSelectTab = { currentTab = it },
                                    onPushOverlay = ::pushOverlay,
                                    pendingOpenConvId = pendingOpenConvId,
                                    pendingOpenConversation = pendingOpenConversation,
                                    onOpenDirectConversation = { conv ->
                                        pendingOpenConvId = conv.id
                                        pendingOpenConversation = conv
                                        currentTab = MainTab.MESSAGE
                                    },
                                    onConsumedPendingOpenConv = {
                                        pendingOpenConvId = null
                                        pendingOpenConversation = null
                                    }
                                )
                            }
                            val unverifiedPhoneProfile = profile
                            if (facePolicy.faceEnabled &&
                                facePolicy.requireForAllAccounts &&
                                !isCeoAccount &&
                                unverifiedPhoneProfile != null &&
                                !unverifiedPhoneProfile.hasActiveBlueTick()
                            ) {
                                AccountFaceVerificationBanner(
                                    statusCode = unverifiedPhoneProfile.faceVerificationStatus,
                                    onVerifyClick = {
                                        openFaceVerificationWithContext(
                                            roleContext = "account",
                                            notice = "Face verification is required for every LALA LIVE account to protect your identity and activate your Blue Tick."
                                        )
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .widthIn(max = 560.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        if (topOverlay == null &&
            appSettings.announcementText.isNotBlank() &&
            appSettings.announcementText != "Welcome to Lala Live!" &&
            dismissedAnnouncement != appSettings.announcementText
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .widthIn(max = 560.dp)
                    .testTag("global_ceo_announcement_banner"),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 3.dp,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = "Official Announcement",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = appSettings.announcementText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { dismissedAnnouncement = appSettings.announcementText },
                        modifier = Modifier.size(32.dp).testTag("dismiss_ceo_announcement_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss announcement",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        GlobalLalaOverlays(
            mainVm = mainVm,
            socialVm = socialVm,
            activeCall = activeCall,
            incomingRingingCall = incomingRingingCall,
            topOverlay = topOverlay,
            effectiveCoins = effectiveCoins,
            publicProfiles = publicProfiles,
            latestGiftEffect = latestGiftEffect,
            socialMediaUploadState = socialMediaUploadState,
            coverUploadState = coverUploadState,
            minimizedLiveSession = minimizedLiveSession,
            publicRooms = publicRooms,
            myHostRooms = myHostRooms,
            zegoState = zegoState,
            levelUpEvent = levelUpEvent,
            levelConfig = levelConfig,
            connectivityState = connectivityState,
            activeForegroundPush = activeForegroundPush,
            snackbarHostState = snackbarHostState,
            onPushOverlay = ::pushOverlay,
            onOpenForegroundPush = { navigateFromNotification(it) },
            onDismissForegroundPush = { activeForegroundPush = null }
        )
    }
}

@Composable
private fun BoxScope.GlobalLalaOverlays(
    mainVm: MainViewModel,
    socialVm: SocialEconomyViewModel,
    activeCall: com.example.data.CallSession?,
    incomingRingingCall: com.example.data.CallSession?,
    topOverlay: OverlayRoute?,
    effectiveCoins: Long,
    publicProfiles: List<PublicProfile>,
    latestGiftEffect: com.example.viewmodel.GiftAnimationEvent?,
    socialMediaUploadState: MediaUploadState,
    coverUploadState: MediaUploadState,
    minimizedLiveSession: com.example.data.live.MinimizedLiveSession?,
    publicRooms: List<LiveRoom>,
    myHostRooms: List<LiveRoom>,
    zegoState: com.example.live.zego.ZegoSessionUiState,
    levelUpEvent: Int?,
    levelConfig: LevelConfig,
    connectivityState: com.example.live.network.ConnectivityUiState,
    activeForegroundPush: LalaNotificationPayload?,
    snackbarHostState: SnackbarHostState,
    onPushOverlay: (OverlayRoute) -> Unit,
    onOpenForegroundPush: (LalaNotificationPayload) -> Unit,
    onDismissForegroundPush: () -> Unit
) {
    // Global Full-Screen Active Audio/Video Call Stage (powered by ZegoCloud Express RTC)
    activeCall?.let { call ->
        ActiveCallScreen(
            call = call,
            myUid = mainVm.uid,
            myCoinsBalance = effectiveCoins,
            onEndCall = { seconds ->
                mainVm.leaveZegoCall(call.id)
                socialVm.endActiveCall(seconds)
                mainVm.refreshUserProfileAndWallet()
            },
            onOpenInCallGift = { peerUid, peerName ->
                val target = publicProfiles.firstOrNull { it.userId == peerUid }
                    ?: PublicProfile(userId = peerUid, displayName = peerName)
                onPushOverlay(OverlayRoute.GiftCenter(initialRecipient = target))
            },
            onQuickTopUpCoins = { onPushOverlay(OverlayRoute.Wallet("Coins")) },
            zegoState = zegoState,
            onJoinZegoCall = mainVm::joinZegoForCall,
            onLeaveZegoCall = mainVm::leaveZegoCall,
            onBindLocalVideo = mainVm::bindZegoLocalPreview,
            onUnbindLocalVideo = mainVm::unbindZegoLocalPreview,
            onBindRemoteVideo = mainVm::bindZegoRemoteVideo,
            onUnbindRemoteVideo = mainVm::unbindZegoRemoteVideo,
            onSetMicMuted = mainVm::setZegoMicMuted,
            onSetSpeakerRoute = mainVm::setZegoSpeakerRoute,
            onSetCameraEnabled = mainVm::setZegoCameraEnabled,
            onSwitchCamera = mainVm::switchZegoCamera,
            onChargeCallInterval = { activeSession, minIdx ->
                socialVm.chargeActiveCallInterval(
                    call = activeSession,
                    minuteIndex = minIdx,
                    onBalanceExhausted = {
                        mainVm.leaveZegoCall(activeSession.id)
                        mainVm.refreshUserProfileAndWallet()
                    },
                    onCoinsCharged = {
                        mainVm.refreshUserProfileAndWallet()
                    }
                )
            }
        )
    }

    // Global Incoming Call Banner Overlay
    incomingRingingCall?.takeIf { activeCall == null }?.let { call ->
        IncomingCallOverlay(
            call = call,
            onAccept = { socialVm.acceptIncomingCall(call) },
            onReject = { socialVm.rejectIncomingCall(call) },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Global Animated Gift Overlay outside Live Room / Gift Center
    if (topOverlay !is OverlayRoute.LiveRoomView && topOverlay !is OverlayRoute.GiftCenter) {
        AnimatedGiftEffectOverlay(
            event = latestGiftEffect,
            onFinished = socialVm::clearGiftEffect,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp)
        )
    }

    // Global Cloud Storage Upload Progress & Status Banner (covers Avatar, Cover, Photo Wall, Moments, Chat)
    val activeUploadState = when {
        socialMediaUploadState !is MediaUploadState.Idle -> socialMediaUploadState
        coverUploadState !is MediaUploadState.Idle -> coverUploadState
        else -> MediaUploadState.Idle
    }
    LaunchedEffect(activeUploadState) {
        if (activeUploadState is MediaUploadState.Success) {
            kotlinx.coroutines.delay(2400)
            socialVm.clearMediaUploadState()
            mainVm.clearCoverUploadState()
        }
    }
    if (activeUploadState !is MediaUploadState.Idle) {
        MediaUploadStatusBanner(
            state = activeUploadState,
            onDismiss = {
                socialVm.clearMediaUploadState()
                mainVm.clearCoverUploadState()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .widthIn(max = 520.dp)
        )
    }

    // Phase 3: Persistent In-App Floating Mini Live Player (keeps broadcast & seat alive while browsing)
    val activeRoomSnapshotForMini by mainVm.activeRoomSnapshot.collectAsStateWithLifecycle()
    LaunchedEffect(minimizedLiveSession, activeRoomSnapshotForMini) {
        val mini = minimizedLiveSession ?: return@LaunchedEffect
        val snap = activeRoomSnapshotForMini ?: return@LaunchedEffect
        if (snap.id == mini.room.id && (!snap.status.equals("live", ignoreCase = true) || snap.endedAtMillis > 0L)) {
            mainVm.endOrLeaveMinimizedRoom()
            mainVm.notify("Live session ended")
        }
    }
    minimizedLiveSession?.takeIf { topOverlay !is OverlayRoute.LiveRoomView }?.let { mini ->
        val liveObj = activeRoomSnapshotForMini?.takeIf { it.id == mini.room.id }
            ?: publicRooms.firstOrNull { it.id == mini.room.id }
            ?: myHostRooms.firstOrNull { it.id == mini.room.id }
            ?: mini.room
        MiniLivePlayerOverlay(
            session = mini,
            liveRoom = liveObj,
            onToggleMute = mainVm::toggleMinimizedMic,
            onRestore = {
                val restored = mainVm.restoreMinimizedLiveRoom()
                if (restored != null) {
                    onPushOverlay(OverlayRoute.LiveRoomView(restored))
                }
            },
            onCloseOrEnd = mainVm::endOrLeaveMinimizedRoom,
            zegoState = zegoState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 92.dp)
        )
    }

    // Phase 3: Level-Up Celebration Banner (fires only on verified completed sender gifting progression)
    LevelUpCelebrationOverlay(
        newLevel = levelUpEvent,
        customBadgeUrls = levelConfig.customBadgeUrls,
        onDismiss = mainVm::dismissLevelUpEvent,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
    )

    // Phase 3: Global Smart Internet Connection Banner (No Internet / Reconnecting Live / Back Online)
    SmartConnectivityBanner(
        connectivity = connectivityState,
        hasActiveLiveSession = topOverlay is OverlayRoute.LiveRoomView || minimizedLiveSession != null,
        onRetry = mainVm::retryConnectionNow,
        onClearRestoredNotice = mainVm::clearConnectivityRestoredNotice,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
    )

    // Phase 1 FCM: Floating Foreground Push Notification Banner
    ForegroundPushBanner(
        payload = activeForegroundPush,
        onOpen = onOpenForegroundPush,
        onDismiss = onDismissForegroundPush,
        modifier = Modifier.align(Alignment.TopCenter)
    )

    // Global Snackbar Host above all screens
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 80.dp)
    )
}

@Composable
private fun MainTabContent(
    currentTab: MainTab,
    mainVm: MainViewModel,
    enterpriseVm: EnterpriseViewModel,
    socialVm: SocialEconomyViewModel,
    followingUids: Set<String>,
    publicProfiles: List<com.example.data.PublicProfile>,
    profile: com.example.data.UserProfile?,
    prefs: com.example.core.AppPreferences,
    publicRooms: List<LiveRoom>,
    appSettings: com.example.data.AppSettings,
    activeBanners: List<com.example.data.PromoBanner>,
    squarePosts: List<com.example.data.SquarePost>,
    activePostComments: List<com.example.data.SquareComment>,
    conversations: List<com.example.data.Conversation>,
    activeDirectMessages: List<com.example.data.DirectMessage>,
    notifications: List<com.example.data.AppNotification>,
    officialAnnouncements: List<com.example.data.OfficialAnnouncement>,
    effectiveCoins: Long,
    effectivePoints: Long,
    myAgent: com.example.data.AgentProfile?,
    myStaffRole: com.example.data.StaffRole?,
    myCoinSeller: com.example.data.CoinSeller?,
    myHostRecord: com.example.data.HostRecord?,
    myPayrollAgent: com.example.data.payroll.PayrollAgentRecord? = null,
    levelConfig: LevelConfig,
    giftCatalog: List<com.example.data.GiftCenterItem>,
    onSelectTab: (MainTab) -> Unit,
    onPushOverlay: (OverlayRoute) -> Unit,
    pendingOpenConvId: String? = null,
    pendingOpenConversation: com.example.data.Conversation? = null,
    onOpenDirectConversation: (com.example.data.Conversation) -> Unit = {},
    onConsumedPendingOpenConv: () -> Unit = {}
) {
    val toggleFollowAction: (com.example.data.PublicProfile) -> Unit = { target ->
        val me = profile
        if (me != null) {
            socialVm.toggleFollow(me, target)
        }
    }
    val startChatAction: (com.example.data.PublicProfile) -> Unit = { target ->
        mainVm.startDirectChatWithProfile(target) { conv ->
            mainVm.openConversation(conv.id)
            onOpenDirectConversation(conv)
        }
    }

    val navContext = LocalContext.current
    val bannerAudienceContext = remember(profile, myHostRecord, myAgent) {
        com.example.data.banner.BannerAudienceContext(
            userId = mainVm.uid,
            isHost = myHostRecord?.verified == true || profile?.role == "host",
            isAgency = myAgent?.status == "approved" || profile?.agentActive == true,
            vipTier = profile?.vipTier ?: 0,
            userLevel = profile?.userLevel ?: 1,
            accountCreatedAtMillis = (profile?.createdAt?.seconds ?: 0L) * 1000L
        )
    }
    val handleGlobalBannerClick: (com.example.data.PromoBanner) -> Unit = { banner ->
        enterpriseVm.trackBannerClick(banner)
        when (val dest = com.example.data.banner.BannerDeliveryEngine.resolveClickDestination(banner.actionTarget)) {
            com.example.data.banner.BannerClickDestination.Ranking -> onPushOverlay(OverlayRoute.Ranking)
            com.example.data.banner.BannerClickDestination.Rewards -> onPushOverlay(OverlayRoute.Reward)
            com.example.data.banner.BannerClickDestination.VirtualStore -> onPushOverlay(OverlayRoute.Store)
            com.example.data.banner.BannerClickDestination.GiftCenter -> onPushOverlay(OverlayRoute.GiftCenter())
            com.example.data.banner.BannerClickDestination.VipCenter -> onPushOverlay(OverlayRoute.Vip)
            com.example.data.banner.BannerClickDestination.AgencyCenter -> onPushOverlay(OverlayRoute.MyAgency())
            com.example.data.banner.BannerClickDestination.Wallet -> onPushOverlay(OverlayRoute.Wallet("coins"))
            com.example.data.banner.BannerClickDestination.Invite -> onPushOverlay(OverlayRoute.Invite)
            com.example.data.banner.BannerClickDestination.PartyTab -> onSelectTab(MainTab.PARTY)
            com.example.data.banner.BannerClickDestination.MomentsTab -> onSelectTab(MainTab.SQUARE)
            com.example.data.banner.BannerClickDestination.LiveTab -> onSelectTab(MainTab.EXPLORE)
            is com.example.data.banner.BannerClickDestination.ExternalUrl -> {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(dest.url))
                    navContext.startActivity(intent)
                }
            }
        }
    }

    val blockedUsers by mainVm.blockedUsers.collectAsStateWithLifecycle()
    val blockedUidSet = remember(blockedUsers) {
        blockedUsers.mapNotNull { b -> b.targetUserId.ifBlank { b.id }.takeIf { it.isNotBlank() } }.toSet()
    }
    val visiblePublicProfiles = remember(publicProfiles, blockedUidSet) {
        if (blockedUidSet.isEmpty()) publicProfiles
        else publicProfiles.filter { it.userId !in blockedUidSet }
    }
    val visibleRooms = remember(publicRooms, blockedUidSet) {
        if (blockedUidSet.isEmpty()) publicRooms
        else publicRooms.filter { it.hostUid !in blockedUidSet }
    }
    val visiblePosts = remember(squarePosts, blockedUidSet) {
        if (blockedUidSet.isEmpty()) squarePosts
        else squarePosts.filter { it.authorUid !in blockedUidSet }
    }
    val visibleConversations = remember(conversations, blockedUidSet, mainVm.uid) {
        if (blockedUidSet.isEmpty()) conversations
        else conversations.filter { conv ->
            if (conv.isGroup) true
            else {
                val peerUid = conv.participantUids.firstOrNull { it != mainVm.uid }.orEmpty()
                peerUid !in blockedUidSet
            }
        }
    }

    when (currentTab) {
        MainTab.EXPLORE -> ExploreScreen(
            currentUid = mainVm.uid,
            rooms = visibleRooms,
            appSettings = appSettings,
            promoBanners = activeBanners,
            publicProfiles = visiblePublicProfiles,
            posts = visiblePosts,
            followingUids = followingUids,
            onBannerClick = handleGlobalBannerClick,
            onBannerImpression = enterpriseVm::trackBannerImpression,
            bannerAudienceContext = bannerAudienceContext,
            onToggleFollow = toggleFollowAction,
            onStartChatWithProfile = startChatAction,
            onOpenRoom = { room ->
                mainVm.enterLiveRoomChecked(room) {
                    onPushOverlay(OverlayRoute.LiveRoomView(room))
                }
            },
            onOpenRanking = { onPushOverlay(OverlayRoute.Ranking) },
            onOpenRewards = { onPushOverlay(OverlayRoute.Reward) },
            onOpenGiftCenter = { onPushOverlay(OverlayRoute.GiftCenter()) },
            onGoLive = { onPushOverlay(OverlayRoute.GoLive(startParty = false)) }
        )

        MainTab.PARTY -> PartyScreen(
            currentUid = mainVm.uid,
            rooms = visibleRooms,
            preferences = prefs,
            promoBanners = activeBanners,
            publicProfiles = visiblePublicProfiles,
            posts = visiblePosts,
            followingUids = followingUids,
            onBannerClick = handleGlobalBannerClick,
            onBannerImpression = enterpriseVm::trackBannerImpression,
            bannerAudienceContext = bannerAudienceContext,
            onToggleFollow = toggleFollowAction,
            onStartChatWithProfile = startChatAction,
            onSaveFilters = mainVm::savePartyFilters,
            onOpenRoom = { room ->
                mainVm.enterLiveRoomChecked(room) {
                    onPushOverlay(OverlayRoute.LiveRoomView(room))
                }
            },
            onOpenRanking = { onPushOverlay(OverlayRoute.Ranking) },
            onOpenInvite = { onPushOverlay(OverlayRoute.Invite) },
            onHoldParty = {
                val isCeo = profile?.role.equals("ceo", ignoreCase = true) ||
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
                        .equals("abudulrouf31@gmail.com", ignoreCase = true)
                if (!appSettings.partyRoomsEnabled && !isCeo) {
                    mainVm.notify("Party rooms are currently paused by LALA LIVE administration.")
                } else {
                    onPushOverlay(OverlayRoute.GoLive(startParty = true))
                }
            }
        )

        MainTab.SQUARE -> {
            val isSendingMomentGift by socialVm.isSendingGift.collectAsStateWithLifecycle()
            SquareScreen(
            currentUid = mainVm.uid,
            posts = visiblePosts,
            activeComments = activePostComments,
            followingUids = followingUids,
            publicProfiles = visiblePublicProfiles,
            promoBanners = activeBanners,
            rooms = visibleRooms,
            giftCatalog = giftCatalog,
            effectiveCoins = effectiveCoins,
            isSendingGift = isSendingMomentGift,
            onBannerClick = handleGlobalBannerClick,
            onBannerImpression = enterpriseVm::trackBannerImpression,
            bannerAudienceContext = bannerAudienceContext,
            onPublishPost = mainVm::publishSquarePost,
            onPublishMediaPost = { topic, content, mediaType, uris, vis ->
                val me = profile
                if (me != null) {
                    socialVm.publishMediaPost(me, topic, content, mediaType, uris, vis)
                } else {
                    mainVm.publishSquarePost(content, topic, mediaType, vis)
                }
            },
            onLikePost = mainVm::likeSquarePost,
            onSharePost = socialVm::recordPostShare,
            onSharePostToUser = mainVm::sharePostToUser,
            onSendPostGift = { post, gift, qty ->
                val me = profile
                if (me != null) {
                    socialVm.sendGift(
                        sender = me,
                        receiverUid = post.authorUid,
                        receiverName = post.authorName,
                        gift = gift,
                        quantity = qty,
                        roomId = null,
                        settings = appSettings,
                        levelThresholds = levelConfig.thresholds,
                        sourceType = "moment_gift",
                        onSuccess = { tx ->
                            mainVm.recordPostGiftOnPost(post, tx.quantity, tx.coinsSpent)
                            mainVm.refreshUserProfileAndWallet()
                        }
                    )
                } else {
                    mainVm.notify("Profile loading, please try again")
                }
            },
            onDeletePost = mainVm::deleteSquarePost,
            onOpenComments = mainVm::openPostComments,
            onAddComment = mainVm::addPostComment,
            onReportPost = { post -> mainVm.submitSafetyReport("post", post.id, "Inappropriate Moment Post", post.content.take(100)) },
            onToggleFollow = toggleFollowAction,
            onStartChatWithProfile = startChatAction,
            onOpenRoom = { room ->
                mainVm.enterLiveRoomChecked(room) {
                    onPushOverlay(OverlayRoute.LiveRoomView(room))
                }
            },
            onRefresh = mainVm::refreshSquarePosts,
            onOpenRanking = { onPushOverlay(OverlayRoute.Ranking) }
        )
        }

        MainTab.MESSAGE -> {
            LaunchedEffect(Unit) {
                mainVm.ensureEventsAndAnnouncementsStarted()
                socialVm.ensureSocialGraphStarted()
            }
            MessageScreen(
                currentUid = mainVm.uid,
                notifications = notifications,
                officialAnnouncements = officialAnnouncements,
                readAnnouncementIds = prefs.readAnnouncementIds,
                allPublicProfiles = visiblePublicProfiles,
                conversations = visibleConversations,
                activeMessages = activeDirectMessages,
                messageNotificationsEnabled = prefs.messageNotifications,
                onMarkNotificationRead = mainVm::markNotificationRead,
                onMarkAnnouncementsRead = mainVm::markAnnouncementsRead,
                onMarkAllUnreadRead = mainVm::markAllUnreadAsRead,
                onEmptyMessageList = mainVm::emptyMessageList,
                onDeleteConversations = mainVm::deleteConversations,
                onToggleMessageNotifications = mainVm::setMessageNotifications,
                onStartChatWithProfile = { target, onOpened ->
                    mainVm.startDirectChatWithProfile(target, onOpened = onOpened)
                },
                onCreateGroupChat = mainVm::createGroupChat,
                onOpenConversation = mainVm::openConversation,
                onSendDirectMessage = { conv, text -> mainVm.sendDirectMessage(conv, text) },
                onSendRichMessage = { conv, text, type, uri, durationSec ->
                    socialVm.sendRichMessage(
                        convId = conv.id,
                        participantUids = conv.participantUids,
                        senderName = profile?.displayName ?: "Creator",
                        text = text,
                        msgType = type,
                        pickedMediaUri = uri,
                        audioDurationSec = durationSec
                    )
                },
                onDeleteMessage = socialVm::deleteMessage,
                onTypingChanged = socialVm::setTyping,
                onMarkDelivered = socialVm::markDelivered,
                onMarkRead = { conv, unreadIds -> socialVm.markRead(conv.id, conv.participantUids, unreadIds) },
                onStartAudioCall = { peerUid, peerName ->
                    val me = profile
                    if (me != null) socialVm.initiateCall(me, peerUid, peerName, "audio", appSettings)
                    else mainVm.notify("Profile is loading, please try again")
                },
                onStartVideoCall = { peerUid, peerName ->
                    val me = profile
                    if (me != null) socialVm.initiateCall(me, peerUid, peerName, "video", appSettings)
                    else mainVm.notify("Profile is loading, please try again")
                },
                onBlockUser = mainVm::blockUser,
                onClearChat = mainVm::clearChat,
                onReportUser = { uid, reason -> mainVm.submitSafetyReport("user", uid, reason, null) },
                onNavigateAnnouncementTarget = { target ->
                    when (target) {
                        "gift_center" -> onPushOverlay(OverlayRoute.GiftCenter())
                        "store" -> onPushOverlay(OverlayRoute.Store)
                        "vip" -> onPushOverlay(OverlayRoute.Vip)
                        "reward" -> onPushOverlay(OverlayRoute.Reward)
                        "ranking" -> onPushOverlay(OverlayRoute.Ranking)
                        "help_center" -> onPushOverlay(OverlayRoute.HelpCenter)
                        else -> onPushOverlay(OverlayRoute.GiftCenter())
                    }
                },
                onOpenHelpCenter = { onPushOverlay(OverlayRoute.HelpCenter) },
                initialOpenConvId = pendingOpenConvId,
                initialOpenConversation = pendingOpenConversation,
                onConsumedInitialOpenConv = onConsumedPendingOpenConv,
                mutualFriendUids = socialVm.friendUids(),
                newFollowersCount = socialVm.followerUids().size,
                activePartyCount = publicRooms.count { it.roomType == "voice_party" },
                onOpenFriendsList = { onPushOverlay(OverlayRoute.SocialHub(initialTab = 2)) },
                onOpenEventCenter = { onPushOverlay(OverlayRoute.EventCenter) },
                onOpenSettings = { onPushOverlay(OverlayRoute.Settings) },
                onOpenPartyTab = { onSelectTab(MainTab.PARTY) },
                onOpenVideoMatchHub = { onPushOverlay(OverlayRoute.VideoMatchHub) },
                followingUids = followingUids,
                onToggleFollow = toggleFollowAction,
                rooms = visibleRooms,
                onOpenRoom = { room ->
                    mainVm.enterLiveRoomChecked(room) {
                        onPushOverlay(OverlayRoute.LiveRoomView(room))
                    }
                }
            )
        }

        MainTab.ME -> {
            LaunchedEffect(Unit) {
                mainVm.ensureLevelVipStreamsStarted()
                mainVm.ensureAgencyStreamsStarted()
                socialVm.ensureSocialGraphStarted()
            }
            ProfileScreen(
                profile = profile,
                prefs = prefs,
                effectiveCoins = effectiveCoins,
                effectivePoints = effectivePoints,
                agentProfile = myAgent,
                activeBanners = activeBanners,
                legalPolicy = enterpriseVm.legalPolicies.collectAsStateWithLifecycle().value,
                isCeo = enterpriseVm.isCeo,
                myStaffRole = myStaffRole,
                myCoinSeller = myCoinSeller,
                myHostRecord = myHostRecord,
                myPayrollAgent = myPayrollAgent,
                levelConfig = levelConfig,
                onCopyMessage = mainVm::notify,
                onUpdateProfile = mainVm::updateProfile,
                onUploadAvatar = { uri ->
                    socialVm.uploadProfileAvatar(uri, profile?.avatarUri) {
                        mainVm.refreshUserProfileAndWallet()
                    }
                },
                onUploadCover = { uri -> socialVm.uploadProfileCover(uri, profile?.coverUri) },
                onUpdatePrivacyAndOnline = socialVm::updateProfilePrivacyAndPresence,
                onOpenSocialTab = { tabIdx ->
                    if (tabIdx == 4) onPushOverlay(OverlayRoute.Visitors)
                    else onPushOverlay(OverlayRoute.SocialHub(initialTab = tabIdx))
                },
                onOpenProfileDetail = { onPushOverlay(OverlayRoute.ProfileDetail) },
                onOpenEditData = { onPushOverlay(OverlayRoute.EditProfileData) },
                onSelectThemePreset = mainVm::setThemePreset,
                onToggleDarkMode = mainVm::setDarkMode,
                onNavigate = { dest ->
                    when (dest) {
                        ProfileDestination.SETTINGS -> onPushOverlay(OverlayRoute.Settings)
                        ProfileDestination.REWARD -> onPushOverlay(OverlayRoute.Reward)
                        ProfileDestination.RANK -> onPushOverlay(OverlayRoute.Ranking)
                        ProfileDestination.STORE -> onPushOverlay(OverlayRoute.Store)
                    ProfileDestination.INVITE -> onPushOverlay(OverlayRoute.Invite)
                    ProfileDestination.MEDAL_WALL -> onPushOverlay(OverlayRoute.MedalWall)
                    ProfileDestination.WALLET_COINS -> onPushOverlay(OverlayRoute.Wallet("Coins"))
                    ProfileDestination.WALLET_POINTS -> onPushOverlay(OverlayRoute.HostDiamondWallet)
                    ProfileDestination.VIP -> onPushOverlay(OverlayRoute.Vip)
                    ProfileDestination.GUARDIAN -> onPushOverlay(OverlayRoute.GuardianCenter)
                    ProfileDestination.SUPPORT_FUND -> onPushOverlay(OverlayRoute.SupportFund)
                    ProfileDestination.VIDEO_MATCH -> onPushOverlay(OverlayRoute.VideoMatchHub)
                    ProfileDestination.LEVEL -> onPushOverlay(OverlayRoute.LevelGallery)
                    ProfileDestination.AGENT_CENTER -> onPushOverlay(OverlayRoute.AgentCenter("Make Money"))
                    ProfileDestination.AGENT_ADD_HOST -> onPushOverlay(OverlayRoute.AgentCenter("AddHost"))
                    ProfileDestination.AGENT_INVITE -> onPushOverlay(OverlayRoute.AgentCenter("Invite"))
                    ProfileDestination.COINS_TRADING -> onPushOverlay(OverlayRoute.CoinsTrading)
                    ProfileDestination.AGENT_RANKING -> onPushOverlay(OverlayRoute.AgentRanking)
                    ProfileDestination.STREAMER_CENTER -> onPushOverlay(OverlayRoute.StreamerCenter)
                    ProfileDestination.HELP_CENTER -> onPushOverlay(OverlayRoute.HelpCenter)
                    ProfileDestination.WATCH_HISTORY -> onPushOverlay(OverlayRoute.WatchHistory)
                    ProfileDestination.BAG -> onPushOverlay(OverlayRoute.Bag)
                    ProfileDestination.COIN_SELLER_PORTAL -> onPushOverlay(OverlayRoute.CoinSellerPortal)
                    ProfileDestination.BD_PORTAL -> onPushOverlay(OverlayRoute.BdPortal)
                    ProfileDestination.HOST_PORTAL -> onPushOverlay(OverlayRoute.HostPortal)
                    ProfileDestination.SOCIAL_HUB -> onPushOverlay(OverlayRoute.SocialHub(initialTab = 0))
                    ProfileDestination.MY_AGENCY -> onPushOverlay(OverlayRoute.MyAgency())
                    ProfileDestination.GIFT_CENTER -> onPushOverlay(OverlayRoute.GiftCenter())
                    ProfileDestination.CALL_HISTORY -> onPushOverlay(OverlayRoute.CallHistory)
                    ProfileDestination.COSMETICS_CENTER -> onPushOverlay(OverlayRoute.CosmeticsCenter)
                    ProfileDestination.AUTHENTICATION -> onPushOverlay(OverlayRoute.FaceVerification)
                    ProfileDestination.DEVICE_MANAGEMENT -> onPushOverlay(OverlayRoute.DeviceManagement)
                    ProfileDestination.CUSTOMER_SERVICE -> onPushOverlay(OverlayRoute.CustomerService)
                    ProfileDestination.FANS_CLUB -> onPushOverlay(OverlayRoute.FansClub)
                    ProfileDestination.GAMES -> onPushOverlay(OverlayRoute.GameCenter)
                    ProfileDestination.EVENT_CENTER -> onPushOverlay(OverlayRoute.EventCenter)
                    ProfileDestination.ADMIN_PANEL -> onPushOverlay(OverlayRoute.AdminPanel)
                    ProfileDestination.PAYROLL -> onPushOverlay(OverlayRoute.PayrollOrders)
                    ProfileDestination.OWNER_UNLIMITED_COINS -> onPushOverlay(OverlayRoute.OwnerCoinsAndId(initialTab = 0))
                    ProfileDestination.OWNER_CHANGE_ID -> onPushOverlay(OverlayRoute.OwnerCoinsAndId(initialTab = 1))
                    ProfileDestination.SELLING_COINS -> {
                        val isApprovedAgencyAccount = mainVm.isCeo ||
                            myAgent?.status.equals("approved", ignoreCase = true) ||
                            profile?.agentActive == true
                        if (myCoinSeller?.active == true && !isApprovedAgencyAccount) {
                            onPushOverlay(OverlayRoute.CoinSellerPortal)
                        } else {
                            onPushOverlay(OverlayRoute.CoinsTrading)
                        }
                    }
                    else -> onPushOverlay(OverlayRoute.InfoPage(dest))
                }
            }
            )
        }
    }
}

/**
 * Full-screen real-time lockout rendered immediately whenever a user's Firestore accountStatus
 * transitions to "banned" or "suspended". All live services and Firestore listeners are stopped
 * before this screen renders, and back navigation is intercepted so restricted users cannot
 * bypass the lockout.
 */
@Composable
private fun AccountRestrictedScreen(
    accountStatus: String,
    lalaId: String,
    onSignOut: () -> Unit
) {
    androidx.activity.compose.BackHandler(enabled = true) { /* Prevent escaping ban lockout */ }
    val isBanned = accountStatus.equals("banned", ignoreCase = true)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GppBad,
                            contentDescription = if (isBanned) "Account Banned" else "Account Suspended",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        text = androidx.compose.ui.res.stringResource(
                            if (isBanned) R.string.account_banned_title else R.string.account_suspended_title
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(R.string.account_restricted_user_id, lalaId),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        text = androidx.compose.ui.res.stringResource(R.string.account_restricted_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = androidx.compose.ui.res.stringResource(R.string.account_restricted_appeal_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("restricted_account_sign_out_button")
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = androidx.compose.ui.res.stringResource(R.string.account_restricted_sign_out),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveRoomOverlayHost(
    initialRoom: LiveRoom,
    mainVm: MainViewModel,
    socialVm: SocialEconomyViewModel,
    profile: com.example.data.UserProfile?,
    appSettings: com.example.data.AppSettings,
    levelConfig: com.example.data.level.LevelConfig,
    publicRooms: List<LiveRoom>,
    myHostRooms: List<LiveRoom>,
    conversations: List<com.example.data.Conversation>,
    activeRoomMsgs: List<com.example.data.LiveRoomMessage>,
    activeRoomSeats: List<com.example.data.LiveRoomSeat>,
    effectiveCoins: Long,
    giftCatalog: List<com.example.data.GiftCenterItem>,
    latestGiftEffect: com.example.viewmodel.GiftAnimationEvent?,
    giftStatusBanner: String? = null,
    publicProfiles: List<PublicProfile>,
    followingUidSet: Set<String>,
    networkQuality: com.example.data.live.NetworkQualityLevel,
    roomSeatInvitations: List<com.example.data.live.SeatInvitation>,
    zegoState: com.example.live.zego.ZegoSessionUiState,
    musicState: com.example.live.music.LiveMusicUiState,
    connectivityState: com.example.live.network.ConnectivityUiState,
    onPushOverlay: (OverlayRoute) -> Unit,
    onReplaceTopOverlay: (OverlayRoute) -> Unit,
    onPopOverlay: () -> Unit,
    onOpenMessagesTab: (com.example.data.Conversation?) -> Unit
) {
    val pkInvitations by mainVm.pkInvitations.collectAsStateWithLifecycle()
    val activeRandomPkSearchId by mainVm.activeRandomPkSearchId.collectAsStateWithLifecycle()
    val activePkBattle by mainVm.activePkBattle.collectAsStateWithLifecycle()
    val pkBattleHistory by mainVm.pkBattleHistory.collectAsStateWithLifecycle()
    val pkWinnerAnnouncement by mainVm.pkWinnerAnnouncement.collectAsStateWithLifecycle()
    val liveRoomSyncError by mainVm.liveRoomSyncError.collectAsStateWithLifecycle()
    val activeRoomSnapshot by mainVm.activeRoomSnapshot.collectAsStateWithLifecycle()
    val activeRoomViewers by mainVm.activeRoomViewers.collectAsStateWithLifecycle()
    val activeRoomRoles by mainVm.activeRoomRoles.collectAsStateWithLifecycle()
    val activeRoomBans by mainVm.activeRoomBans.collectAsStateWithLifecycle()
    val myActiveRoomBan by mainVm.myActiveRoomBan.collectAsStateWithLifecycle()
    val isSendingGift by socialVm.isSendingGift.collectAsStateWithLifecycle()
    val liveObj = activeRoomSnapshot?.takeIf { it.id == initialRoom.id }
        ?: publicRooms.firstOrNull { it.id == initialRoom.id }
        ?: myHostRooms.firstOrNull { it.id == initialRoom.id }
        ?: initialRoom
    val unreadMsgsCount = remember(conversations, mainVm.uid) {
        conversations.count {
            com.example.data.chat.ChatDeliveryStateMachine.isConversationUnread(it, mainVm.uid)
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LiveRoomScreen(
            currentUid = mainVm.uid,
            room = liveObj,
            messages = activeRoomMsgs,
        seats = activeRoomSeats,
        activeViewers = activeRoomViewers,
        effectiveCoins = effectiveCoins,
        otherLiveRooms = publicRooms.filter { it.id != liveObj.id && it.status == "live" },
        giftCatalog = giftCatalog,
        latestGiftEffect = latestGiftEffect,
        isSendingGift = isSendingGift,
        onEnqueueRoomGiftAnimation = socialVm::enqueueRoomGiftAnimation,
        onClearGiftEffect = socialVm::clearGiftEffect,
        onSendChat = { text -> mainVm.sendLiveChat(liveObj.id, text, liveObj.textBubbleStyle) },
        onSendSticker = { sticker -> mainVm.sendLiveSticker(liveObj, sticker) },
        onRollDice = { mainVm.rollRoomDice(liveObj) },
        onSendGift = { gift, qty ->
            val me = profile
            if (!liveObj.allowAudienceGifts && liveObj.hostUid != mainVm.uid) {
                mainVm.notify("Host has disabled audience gifting in this room.")
            } else if (me != null) {
                val unifiedGift = com.example.data.GiftCenterItem(
                    id = gift.id,
                    name = gift.name,
                    category = "Standard",
                    coinCost = gift.coinCost,
                    emoji = gift.emoji,
                    effectLabel = "Live Room Gift",
                    enabled = true
                )
                val giftSourceType = when {
                    liveObj.pkActive -> "pk_gift"
                    liveObj.roomType == "voice_party" -> "party_gift"
                    else -> "live_gift"
                }
                socialVm.sendGift(
                    me, liveObj.hostUid, liveObj.hostName, unifiedGift, qty, liveObj.id,
                    appSettings, levelConfig.thresholds, sourceType = giftSourceType,
                    onSuccess = { mainVm.refreshUserProfileAndWallet() }
                )
            } else {
                mainVm.notify("Profile loading, please try again")
            }
        },
        onSendEconomyGift = { gift, qty ->
            val me = profile
            if (!liveObj.allowAudienceGifts && liveObj.hostUid != mainVm.uid) {
                mainVm.notify("Host has disabled audience gifting in this room.")
            } else if (me != null) {
                val giftSourceType = when {
                    liveObj.pkActive -> "pk_gift"
                    liveObj.roomType == "voice_party" -> "party_gift"
                    else -> "live_gift"
                }
                socialVm.sendGift(
                    me, liveObj.hostUid, liveObj.hostName, gift, qty, liveObj.id,
                    appSettings,
                    levelThresholds = levelConfig.effectiveWealthThresholds(),
                    charmThresholds = levelConfig.effectiveCharmThresholds(),
                    sourceType = giftSourceType,
                    onSuccess = { mainVm.refreshUserProfileAndWallet() }
                )
            } else {
                mainVm.notify("Profile loading, please try again")
            }
        },
        onSendGiftToTarget = { gift, qty, targetUid, targetName ->
            val me = profile
            if (!liveObj.allowAudienceGifts && liveObj.hostUid != mainVm.uid) {
                mainVm.notify("Host has disabled audience gifting in this room.")
            } else if (me != null) {
                val giftSourceType = when {
                    liveObj.pkActive -> "pk_gift"
                    liveObj.roomType == "voice_party" -> "party_gift"
                    else -> "live_gift"
                }
                socialVm.sendGift(
                    me, targetUid, targetName, gift, qty, liveObj.id,
                    appSettings,
                    levelThresholds = levelConfig.effectiveWealthThresholds(),
                    charmThresholds = levelConfig.effectiveCharmThresholds(),
                    sourceType = giftSourceType,
                    onSuccess = { mainVm.refreshUserProfileAndWallet() }
                )
            } else {
                mainVm.notify("Profile loading, please try again")
            }
        },
        onStartPkBattle = { oppUid, oppName, oppAvatar, duration ->
            mainVm.startPkBattle(liveObj, oppUid, oppName, oppAvatar, duration)
        },
        onEndPkBattle = { mainVm.toggleRoomPk(liveObj) },
        onBoostPkFlower = { mainVm.boostPkFlower(liveObj, forHost = true, delta = 10) },
        onActivateGuardian = { tier -> mainVm.activateRoomGuardian(liveObj, tier) },
        onSeatAction = { seat, act -> mainVm.interactWithSeat(liveObj, seat, act) },
        onRequestMic = { socialVm.requestMic(liveObj, profile?.displayName ?: "Guest") },
        onApproveMicRequest = { entry -> mainVm.approveMicRequest(liveObj, entry) },
        onRejectMicRequest = { entry -> mainVm.rejectMicRequest(liveObj, entry) },
        onAssignUserToSeat = { target -> mainVm.assignUserToOpenSeat(liveObj, target) },
        onToggleModerator = { targetUid -> socialVm.toggleModerator(liveObj, targetUid) },
        onResizeSeats = { newCount -> mainVm.resizeRoomSeats(liveObj, newCount) },
        onUpdateRoomSetting = { fields, toast -> mainVm.updateRoomSettings(liveObj, fields, toast) },
        friendsList = publicProfiles,
        giftStatusBanner = giftStatusBanner,
        pkInvitations = pkInvitations,
        activeRandomPkSearchId = activeRandomPkSearchId,
        activePkBattle = activePkBattle,
        pkBattleHistory = pkBattleHistory,
        pkWinnerAnnouncement = pkWinnerAnnouncement,
        defaultPkDurationSeconds = appSettings.pkDefaultDurationSeconds,
        followedUids = followingUidSet,
        onInitiateRandomPk = { dur -> mainVm.initiateRandomPkMatch(liveObj, dur) },
        onCancelRandomPk = { mainVm.cancelRandomPkMatch() },
        onSendPkInvite = { targetRoom, mode, dur -> mainVm.sendPkInviteToRoom(liveObj, targetRoom, mode, dur) },
        onSendPkInviteById = { query, mode, dur -> mainVm.sendPkInviteByLalaId(liveObj, query, mode, dur) },
        onCancelPkInvite = { inviteId -> mainVm.cancelOutgoingPkInvite(inviteId) },
        onRespondPkInvite = { inv, accept -> mainVm.respondToPkInvite(inv, liveObj, accept) },
        onMutePkOpponentAudio = { muted -> mainVm.setPkOpponentAudioMuted(muted) },
        onPkTimerExpired = { mainVm.endActivePkBattle(liveObj, reason = "timer_expired") },
        onDismissPkWinnerAnnouncement = { mainVm.dismissPkWinnerAnnouncement() },
        onToggleFollowUser = { target -> profile?.let { socialVm.toggleFollow(it, target) } },
        onOpenDirectChatWithUser = { target ->
            mainVm.startDirectChatWithProfile(target) { conv ->
                mainVm.openConversation(conv.id)
                onOpenMessagesTab(conv)
            }
        },
        unreadMessagesCount = unreadMsgsCount,
        onClearRoomChat = { mainVm.clearRoomChat(liveObj) },
        onUploadPartyBackground = { uri, onUploaded -> mainVm.uploadPartyBackgroundPhoto(uri, onUploaded) },
        networkQuality = networkQuality,
        seatInvitations = roomSeatInvitations,
        customBadgeUrls = levelConfig.customBadgeUrls,
        zegoState = zegoState,
        onBindZegoLocal = mainVm::bindZegoLocalPreview,
        onUnbindZegoLocal = mainVm::unbindZegoLocalPreview,
        onBindZegoRemote = mainVm::bindZegoRemoteVideo,
        onUnbindZegoRemote = mainVm::unbindZegoRemoteVideo,
        onZegoCameraToggle = mainVm::setZegoCameraEnabled,
        onZegoSwitchCamera = mainVm::switchZegoCamera,
        onZegoMicMute = mainVm::setZegoMicMuted,
        onRespondSeatInvitation = { inv, accept -> mainVm.respondToSeatInvitation(inv, accept, liveObj) },
        onMinimize = { camEnabled, micMuted, frontCam, elapsedSecs ->
            mainVm.minimizeLiveRoom(
                room = liveObj,
                isHost = liveObj.hostUid == mainVm.uid,
                cameraEnabled = camEnabled,
                micMuted = micMuted,
                useFrontCamera = frontCam,
                elapsedSeconds = elapsedSecs
            )
            onPopOverlay()
        },
        onInviteFriend = { friend ->
            mainVm.startDirectChatWithProfile(
                target = friend,
                initialMessage = "🎉 Join my Live Room \"${liveObj.title}\" on Lala Live!"
            ) {}
            mainVm.notify("Invitation sent to ${friend.displayName}")
        },
        onOpenFeatureRoute = { routeKey ->
            when (routeKey) {
                "fruit_roller" -> onPushOverlay(OverlayRoute.FruitRoller)
                "games" -> onPushOverlay(OverlayRoute.GameCenter)
                "ranking" -> onPushOverlay(OverlayRoute.Ranking)
                "reward" -> onPushOverlay(OverlayRoute.Reward)
                "store" -> onPushOverlay(OverlayRoute.Store)
                "vip" -> onPushOverlay(OverlayRoute.Vip)
                "gift_center" -> onPushOverlay(OverlayRoute.GiftCenter())
                "bag" -> onPushOverlay(OverlayRoute.Bag)
                "medals" -> onPushOverlay(OverlayRoute.MedalWall)
                "coins_trading" -> onPushOverlay(OverlayRoute.CoinsTrading)
                "streamer_center" -> onPushOverlay(OverlayRoute.StreamerCenter)
                "messages" -> onOpenMessagesTab(null)
            }
        },
        musicState = musicState,
        onPickLocalMusicUris = mainVm::addLocalMusicUris,
        onSearchOnlineMusic = mainVm::searchOnlineMusic,
        onPlayOnlineMusicTrack = mainVm::playOnlineMusicTrack,
        onEnqueueOnlineMusicTrack = mainVm::enqueueOnlineMusicTrack,
        onPlayMusicQueueIndex = mainVm::playMusicQueueIndex,
        onRemoveMusicFromQueue = mainVm::removeMusicFromQueue,
        onToggleMusicPlayPause = mainVm::toggleMusicPlayPause,
        onPrevMusic = mainVm::playPreviousMusicTrack,
        onNextMusic = mainVm::playNextMusicTrack,
        onMusicVolumeChange = mainVm::setLiveMusicVolume,
        onMicVolumeChange = mainVm::setLiveMicVolume,
        onCloseMusicBar = mainVm::closeLiveMusicPlayer,
        onMuteUserInRoom = { targetUid, targetName, mute ->
            mainVm.muteUserInRoom(liveObj.id, targetUid, targetName, mute)
        },
        onKickUserFromRoom = { targetUid, targetName ->
            mainVm.kickUserFromRoom(liveObj, targetUid, targetName)
        },
        onRoomPlayVolumeChange = mainVm::setZegoRoomPlayVolume,
        onSpeakerRouteToggle = mainVm::setZegoSpeakerRoute,
        onAudioEnhancementsChange = mainVm::setZegoAudioEnhancements,
        onVoiceReverbChange = { preset -> mainVm.setZegoVoiceReverbPreset(liveObj, preset) },
        onVideoQualityChange = { preset -> mainVm.setZegoVideoQualityPreset(liveObj, preset) },
        onAudioQualityChange = mainVm::setZegoAudioQualityPreset,
        onDeleteRoomMessage = { msgId -> mainVm.deleteRoomMessage(liveObj.id, msgId) },
        onUpdateRoomAnnouncement = { text -> mainVm.updateRoomAnnouncement(liveObj.id, text) },
        onBlockUserInRoom = { targetUid, targetName ->
            mainVm.blockUser(targetUid, targetName, null)
        },
        connectivityState = connectivityState,
        onUpdateBeautySettings = mainVm::updateBeautySettings,
        onAutoStreamQualityChange = mainVm::setAutoStreamQuality,
        onReconnectLiveNow = mainVm::retryConnectionNow,
        roomModeration = RoomModerationProps(
            roomRoles = activeRoomRoles,
            roomBans = activeRoomBans,
            myActiveRoomBan = myActiveRoomBan,
            onAssignOrUpdateRoomRole = { targetUid, targetName, targetAvatar, role, perms ->
                mainVm.assignOrUpdateRoomRole(liveObj, targetUid, targetName, targetAvatar, role, perms)
            },
            onRemoveRoomRole = { targetUid, targetName ->
                mainVm.removeRoomRole(liveObj, targetUid, targetName)
            },
            onBanUserInRoom = { targetUid, targetName, duration, reason ->
                mainVm.banUserInRoom(liveObj, targetUid, targetName, duration, reason)
            },
            onUnbanUserInRoom = { ban ->
                mainVm.unbanUserInRoom(liveObj, ban)
            }
        ),
        onReportRoom = { mainVm.submitSafetyReport("room", liveObj.id, "Inappropriate Live Room", liveObj.title) },
        onEndOrLeave = { durationSecs ->
            mainVm.clearLiveRoomSyncError()
            if (liveObj.hostUid == mainVm.uid) {
                mainVm.endLiveRoom(liveObj, durationSecs) {
                    onReplaceTopOverlay(OverlayRoute.LiveSummary)
                }
            } else {
                mainVm.closeLiveMusicPlayer()
                mainVm.leaveRoomDetails()
                onPopOverlay()
            }
        }
        )

        if (liveObj.hostUid == mainVm.uid && !liveRoomSyncError.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 56.dp)
                    .widthIn(max = 520.dp)
                    .testTag("live_room_sync_error_banner"),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = "Room sync failed",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = liveRoomSyncError ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        onClick = mainVm::retryActiveLiveRoomSync,
                        modifier = Modifier.testTag("live_room_retry_sync_button")
                    ) {
                        Text(
                            text = "Retry Sync",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact overlay host for `OverlayRoute.CoinsTrading`.
 * Automatically unlocks [AgencyCoinTradingScreen] for every Approved Agency, Official Coin Seller,
 * and the CEO account (with live recharge history & recipient lookup), while standard users open
 * the [TieredExchangeCenterScreen] Gems-to-Coins exchange hub.
 */
@Composable
private fun CoinsTradingOverlayHost(
    mainVm: MainViewModel,
    enterpriseVm: EnterpriseViewModel,
    policyVm: com.example.viewmodel.PlatformPolicyViewModel,
    profile: com.example.data.UserProfile?,
    myAgent: com.example.data.AgentProfile?,
    myCoinSeller: com.example.data.CoinSeller?,
    effectivePoints: Long,
    effectiveCoins: Long,
    policy: com.example.data.policy.PlatformPolicyConfig,
    exchangeHistory: List<com.example.data.policy.ExchangeTransactionRecord>,
    walletTransactions: List<com.example.data.WalletTransaction>,
    onOpenDiamondWallet: () -> Unit,
    onBack: () -> Unit
) {
    val canTradeCoins = mainVm.isCeo ||
        myAgent?.status.equals("approved", ignoreCase = true) ||
        profile?.agentActive == true ||
        myCoinSeller?.active == true

    if (canTradeCoins) {
        val lookupUser by enterpriseVm.lookupUser.collectAsStateWithLifecycle()
        val isLookingUpUser by enterpriseVm.isLookingUpUser.collectAsStateWithLifecycle()
        val lookupNotFoundQuery by enterpriseVm.lookupNotFoundQuery.collectAsStateWithLifecycle()
        val recharges by enterpriseVm.coinRecharges.collectAsStateWithLifecycle()
        val lastReceipt by enterpriseVm.lastTransferReceipt.collectAsStateWithLifecycle()
        val txBusy by enterpriseVm.coinTxBusy.collectAsStateWithLifecycle()

        DisposableEffect(Unit) {
            enterpriseVm.ensurePortalStreamsStarted()
            onDispose { enterpriseVm.pausePortalStreams() }
        }

        AgencyCoinTradingScreen(
            currentUid = mainVm.uid,
            profile = profile,
            myAgent = myAgent,
            myCoinSeller = myCoinSeller,
            isCeo = mainVm.isCeo,
            availableGems = effectivePoints,
            availableCoins = effectiveCoins,
            lookupUser = lookupUser,
            isLookingUpUser = isLookingUpUser,
            lookupNotFoundQuery = lookupNotFoundQuery,
            recharges = recharges,
            lastTransferReceipt = lastReceipt,
            txBusy = txBusy,
            policy = policy,
            exchangeHistory = exchangeHistory,
            walletTransactions = walletTransactions,
            onLookupUser = enterpriseVm::searchTargetUser,
            onAutoLookupUser = { q -> enterpriseVm.searchTargetUser(q, showNotFoundToast = false) },
            onClearLookupUser = enterpriseVm::clearLookupUser,
            onAgencyTransferCoins = { agencyName, target, amountCoins, sourceWallet, note ->
                enterpriseVm.transferCoinsAsApprovedAgency(
                    agencyName = agencyName,
                    target = target,
                    amountCoins = amountCoins,
                    sourceWallet = sourceWallet,
                    note = note
                )
            },
            onSellerTransferCoins = { target, amountCoins, packageLabel, note ->
                enterpriseVm.transferCoinsAsSeller(
                    target = target,
                    amountCoins = amountCoins,
                    packageLabel = packageLabel,
                    note = note
                )
            },
            onCeoAdjustCoins = { target, amountCoins, direction, note ->
                enterpriseVm.ceoDirectAdjustCoins(
                    target = target,
                    amountCoins = amountCoins,
                    direction = direction,
                    note = note
                )
            },
            onExecuteExchange = { gemsAmt, targetWallet ->
                policyVm.executeTieredExchange(
                    userName = profile?.displayName ?: "Creator",
                    gemsAmount = gemsAmt,
                    targetWalletType = targetWallet
                )
            },
            onDismissReceipt = enterpriseVm::clearLastTransferReceipt,
            onOpenDiamondWallet = onOpenDiamondWallet,
            onBack = onBack
        )
    } else {
        TieredExchangeCenterScreen(
            profile = profile,
            availableGems = effectivePoints,
            availableCoins = effectiveCoins,
            policy = policy,
            exchangeHistory = exchangeHistory,
            walletTransactions = walletTransactions,
            onExecuteExchange = { gemsAmt, targetWallet ->
                policyVm.executeTieredExchange(
                    userName = profile?.displayName ?: "Creator",
                    gemsAmount = gemsAmt,
                    targetWalletType = targetWallet
                )
            },
            onOpenDiamondWallet = onOpenDiamondWallet,
            onBack = onBack
        )
    }
}

@Composable
private fun ProfileSyncFallbackBox(
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    var timedOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        onRetry()
        kotlinx.coroutines.delay(3_000L)
        timedOut = true
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            if (!timedOut) {
                CircularProgressIndicator()
                Text(
                    text = "Syncing your profile...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Still connecting to LALA LIVE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Check your internet connection and retry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_sync_back_btn")
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = {
                            timedOut = false
                            onRetry()
                        },
                        modifier = Modifier.testTag("profile_sync_retry_btn")
                    ) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountFaceVerificationBanner(
    statusCode: String?,
    onVerifyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPendingReview = statusCode.equals("ceo_approval_required", ignoreCase = true) ||
        statusCode.equals("pending_verification", ignoreCase = true)
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = Color(0xFF131B31),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isPendingReview) Color(0xFFFACC15).copy(alpha = 0.7f) else Color(0xFF38BDF8).copy(alpha = 0.75f)
        ),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = "Face Verification Required",
                tint = if (isPendingReview) Color(0xFFFACC15) else Color(0xFF38BDF8),
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPendingReview) "Face Verification Under Review" else "Verify Your Face (Required)",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = if (isPendingReview) {
                        "Your live scan is queued for Admin review."
                    } else {
                        "Quick camera liveness check unlocks Blue Tick & full access."
                    },
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onVerifyClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPendingReview) Color(0xFFFACC15) else Color(0xFF1D9BF0),
                    contentColor = if (isPendingReview) Color(0xFF111827) else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("global_face_verify_banner_btn")
            ) {
                Text(
                    text = if (isPendingReview) "Status" else "Verify Now",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun AgentCenterOverlayHost(
    initialSection: String = "Make Money",
    mainVm: MainViewModel,
    socialVm: SocialEconomyViewModel,
    agentVm: AgentManagementViewModel,
    policyVm: com.example.viewmodel.PlatformPolicyViewModel,
    agencyCenterVm: com.example.viewmodel.AgencyCenterViewModel,
    profile: com.example.data.UserProfile?,
    myAgent: com.example.data.AgentProfile?,
    effectivePoints: Long,
    effectiveCoins: Long,
    publicProfiles: List<com.example.data.PublicProfile>,
    facePolicy: com.example.data.faceverification.FaceVerificationPolicy,
    isCeoAccount: Boolean,
    onOpenSupportFund: () -> Unit,
    onOpenFaceVerificationForAgent: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        mainVm.ensureAgencyStreamsStarted()
        socialVm.ensureAgencySocialStarted()
    }
    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
    val agencyHostViolations by policyVm.agencyHostViolations.collectAsStateWithLifecycle()
    val approvedAgents by mainVm.approvedAgents.collectAsStateWithLifecycle()
    val hostApps by mainVm.hostApplications.collectAsStateWithLifecycle()
    val myAgentWallet by agentVm.myAgentWallet.collectAsStateWithLifecycle()
    val mySubAgencies by agentVm.mySubAgencies.collectAsStateWithLifecycle()
    val myDirectHosts by agentVm.myDirectHosts.collectAsStateWithLifecycle()
    val myAgentLedger by agentVm.myCommissionLedger.collectAsStateWithLifecycle()
    val myHostRemovals by agentVm.myHostRemovalRequests.collectAsStateWithLifecycle()
    val myAgencyBadge by agencyCenterVm.myAgencyBadge.collectAsStateWithLifecycle()
    val approvedAgencyBadges by agencyCenterVm.approvedAgencyBadges.collectAsStateWithLifecycle()
    val agencyHostInvites by agencyCenterVm.agencyHostInvites.collectAsStateWithLifecycle()
    val allRankingHosts by agencyCenterVm.allRankingHosts.collectAsStateWithLifecycle()
    val agencyCenterBusy by agencyCenterVm.busy.collectAsStateWithLifecycle()
    val subAgentTargetUser by agencyCenterVm.subAgentTargetUser.collectAsStateWithLifecycle()
    val subAgentCodeRecord by agencyCenterVm.subAgentCodeRecord.collectAsStateWithLifecycle()
    val subAgentBusy by agencyCenterVm.subAgentBusy.collectAsStateWithLifecycle()
    val subAgentStatusMessage by agencyCenterVm.subAgentStatusMessage.collectAsStateWithLifecycle()
    val subAgentError by agencyCenterVm.subAgentError.collectAsStateWithLifecycle()
    val socialAgencyCommissions by socialVm.agencyCommissions.collectAsStateWithLifecycle()
    val myExchangeHistory by policyVm.myExchanges.collectAsStateWithLifecycle()
    val walletTx by mainVm.walletTransactions.collectAsStateWithLifecycle()

    LaunchedEffect(mainVm.uid) {
        mainVm.ensureWalletStreamsStarted()
    }

    val approvedMyAgent = myAgent?.takeIf { it.status.equals("approved", ignoreCase = true) }
    if (approvedMyAgent != null) {
        com.example.ui.agent.AgencyCenterMainScreen(
            currentUid = mainVm.uid,
            agentProfile = approvedMyAgent,
            agentWallet = myAgentWallet,
            availableUserGems = effectivePoints.toLong(),
            availableUserCoins = effectiveCoins.toLong(),
            managedHosts = myDirectHosts,
            subAgencies = mySubAgencies,
            allApprovedAgents = approvedAgents,
            allRankingHosts = allRankingHosts,
            publicProfiles = publicProfiles,
            hostInvites = agencyHostInvites,
            hostApplications = hostApps,
            hostRemovalRequests = myHostRemovals,
            hostCommissions = socialAgencyCommissions,
            agentLedger = myAgentLedger,
            hostViolations = agencyHostViolations,
            myAgencyBadge = myAgencyBadge,
            approvedAgencyBadges = approvedAgencyBadges,
            policy = activePlatformPolicy,
            exchangeHistory = myExchangeHistory,
            walletTransactions = walletTx,
            busy = agencyCenterBusy,
            onSendHostInvite = { hostId -> agencyCenterVm.sendAddHostInvite(approvedMyAgent, hostId) },
            onUpdateReviewMode = { mode -> agencyCenterVm.updateReviewMode(approvedMyAgent.agentUid, mode) },
            onReviewJoinApplication = { app, st -> mainVm.updateHostApplication(app.id, st) },
            onReviewQuitRequest = agentVm::agentReviewHostRemoval,
            onRemoveHost = { host, reason -> agencyCenterVm.removeHostPreservingHistory(approvedMyAgent, host, reason) },
            onSubmitBadge = { text, inc30d -> agencyCenterVm.submitBadge(approvedMyAgent, text, inc30d) },
            onExecuteExchange = { gems, targetType ->
                policyVm.executeTieredExchange(
                    userName = profile?.displayName ?: approvedMyAgent.agencyName,
                    gemsAmount = gems,
                    targetWalletType = targetType
                )
            },
            onCollectRankReward = { rank, period ->
                mainVm.notify("Agency Rank #$rank (${period.label}) reward claim recorded for cycle payout.")
            },
            onOpenSupportFund = onOpenSupportFund,
            onNotify = mainVm::notify,
            onBack = onBack,
            initialSection = initialSection,
            subAgentTargetUser = subAgentTargetUser,
            subAgentCodeRecord = subAgentCodeRecord,
            subAgentBusy = subAgentBusy,
            subAgentStatusMessage = subAgentStatusMessage,
            subAgentError = subAgentError,
            onLookupTargetUserForSubAgent = agencyCenterVm::lookupTargetUserForSubAgent,
            onRequestSubAgentCode = agencyCenterVm::requestSubAgentCode,
            onVerifyAndOpenSubAgency = { sponsor, targetId, otp, agName, ctry, onDone ->
                agencyCenterVm.verifyAndOpenSubAgency(
                    sponsor = sponsor,
                    targetUserIdInput = targetId,
                    verificationCode = otp,
                    customAgencyName = agName,
                    country = ctry
                ) {
                    agencyCenterVm.resetSubAgentFlow()
                    onDone()
                }
            },
            onResetSubAgentFlow = agencyCenterVm::resetSubAgentFlow
        )
    } else {
        com.example.ui.agent.AgencyApplyOnboardingScreen(
            existingAgent = myAgent,
            policy = activePlatformPolicy,
            onApplyAsAgent = { agencyName, country ->
                val alreadyVerified = profile?.hasActiveBlueTick() == true && facePolicy.reuseVerified
                if (facePolicy.faceEnabled && facePolicy.requireForAgentApply && !isCeoAccount && !alreadyVerified) {
                    mainVm.notify("Face verification is required before registering an Agency.")
                    onOpenFaceVerificationForAgent()
                } else {
                    mainVm.applyAsAgent(agencyName, country)
                }
            },
            onBack = onBack
        )
    }
}

@Composable
private fun AdminPanelOverlayHost(
    mainVm: MainViewModel,
    enterpriseVm: EnterpriseViewModel,
    centralConfigVm: com.example.viewmodel.CentralConfigViewModel,
    policyVm: com.example.viewmodel.PlatformPolicyViewModel,
    agencyCenterVm: com.example.viewmodel.AgencyCenterViewModel,
    faceVerifyVm: com.example.viewmodel.FaceVerificationViewModel,
    payrollVm: com.example.viewmodel.PayrollViewModel,
    profile: com.example.data.UserProfile?,
    myStaffRole: com.example.data.StaffRole?,
    levelConfig: LevelConfig,
    onBack: () -> Unit
) {
    val masterAdminVm: com.example.viewmodel.MasterAdminOperationsViewModel = viewModel()
    DisposableEffect(mainVm.uid, enterpriseVm.isCeo, myStaffRole) {
        masterAdminVm.startMasterStreams(mainVm.uid, enterpriseVm.isCeo, myStaffRole)
        payrollVm.startCeoStreams()
        onDispose {
            masterAdminVm.stopMasterStreams()
            payrollVm.stopCeoStreams()
        }
    }
    LaunchedEffect(enterpriseVm.isCeo, myStaffRole) {
        mainVm.ensureLevelVipStreamsStarted()
        centralConfigVm.startAdminStreams(enterpriseVm.isCeo, myStaffRole)
        faceVerifyVm.startCeoObservers()
    }
    val centralSettings by centralConfigVm.appSettings.collectAsStateWithLifecycle()
    val syncMeta by centralConfigVm.syncMetadata.collectAsStateWithLifecycle()
    val adminGifts by centralConfigVm.adminGifts.collectAsStateWithLifecycle()
    val adminBanners by centralConfigVm.adminBanners.collectAsStateWithLifecycle()
    val adminPkgs by centralConfigVm.adminCoinPackages.collectAsStateWithLifecycle()
    val adminVItems by centralConfigVm.adminVirtualItems.collectAsStateWithLifecycle()
    val adminAnns by centralConfigVm.adminAnnouncements.collectAsStateWithLifecycle()
    val cfgVersions by centralConfigVm.configVersions.collectAsStateWithLifecycle()
    val cfgAudits by centralConfigVm.configAuditLogs.collectAsStateWithLifecycle()
    val vipCfg by mainVm.vipConfig.collectAsStateWithLifecycle()
    val savingDomain by centralConfigVm.savingDomain.collectAsStateWithLifecycle()
    val lastMutation by centralConfigVm.lastMutationResult.collectAsStateWithLifecycle()
    val activePlatformPolicy by policyVm.activePolicy.collectAsStateWithLifecycle()
    val ceoAgencies by agencyCenterVm.allAgenciesForCeo.collectAsStateWithLifecycle()
    val ceoHosts by agencyCenterVm.allRankingHosts.collectAsStateWithLifecycle()
    val ceoAgencyBadges by agencyCenterVm.allAgencyBadgesForCeo.collectAsStateWithLifecycle()
    val ceoHostInvites by agencyCenterVm.allHostInvitesForCeo.collectAsStateWithLifecycle()
    val ceoHostViolations by agencyCenterVm.allHostViolationsForCeo.collectAsStateWithLifecycle()
    val agencyCenterBusy by agencyCenterVm.busy.collectAsStateWithLifecycle()
    val ceoFaceRequests by faceVerifyVm.ceoAllRequests.collectAsStateWithLifecycle()
    val ceoFaceLogs by faceVerifyVm.ceoLogs.collectAsStateWithLifecycle()
    val ceoFaceBusy by faceVerifyVm.ceoActionBusy.collectAsStateWithLifecycle()
    val masterUsers by masterAdminVm.allUsers.collectAsStateWithLifecycle()
    val masterSelectedUser by masterAdminVm.selectedUser.collectAsStateWithLifecycle()
    val masterSearchingUser by masterAdminVm.searchingUser.collectAsStateWithLifecycle()
    val masterLiveRooms by masterAdminVm.allLiveRooms.collectAsStateWithLifecycle()
    val masterWithdrawals by masterAdminVm.allWithdrawals.collectAsStateWithLifecycle()
    val masterStaffRoles by masterAdminVm.allStaffRoles.collectAsStateWithLifecycle()
    val masterCoinSellers by masterAdminVm.allCoinSellers.collectAsStateWithLifecycle()
    val masterSupportTickets by masterAdminVm.allSupportTickets.collectAsStateWithLifecycle()
    val masterSafetyReports by masterAdminVm.allSafetyReports.collectAsStateWithLifecycle()
    val masterBusyTag by masterAdminVm.busyTag.collectAsStateWithLifecycle()
    val masterOpStatus by masterAdminVm.opStatus.collectAsStateWithLifecycle()
    val payrollCfg by payrollVm.payrollConfig.collectAsStateWithLifecycle()
    val ceoPayrollAgents by payrollVm.ceoAllAgents.collectAsStateWithLifecycle()
    val ceoPayrollOrders by payrollVm.ceoAllOrders.collectAsStateWithLifecycle()
    val payrollBusy by payrollVm.busy.collectAsStateWithLifecycle()
    val actorName = profile?.displayName?.ifBlank { "Administrator" } ?: "Administrator"
    val actorProfile = profile ?: com.example.data.UserProfile(userId = mainVm.uid, displayName = actorName)

    CentralConfigAdminScreen(
        actorUid = mainVm.uid,
        actorName = actorName,
        isCeo = enterpriseVm.isCeo,
        staffRole = myStaffRole,
        appSettings = centralSettings,
        syncMetadata = syncMeta,
        adminGifts = adminGifts,
        adminBanners = adminBanners,
        adminCoinPackages = adminPkgs,
        adminVirtualItems = adminVItems,
        adminAnnouncements = adminAnns,
        levelConfig = levelConfig,
        vipConfig = vipCfg,
        configVersions = cfgVersions,
        configAuditLogs = cfgAudits,
        savingDomain = savingDomain,
        lastMutationResult = lastMutation,
        onDismissResult = centralConfigVm::clearMutationResult,
        onForceRefresh = centralConfigVm::forceRefreshFromServer,
        onSaveEconomy = { updated ->
            centralConfigVm.saveEconomySettings(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, updated)
        },
        onSaveGift = { item, prev ->
            centralConfigVm.saveGift(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, item, prev)
        },
        onRemoveGift = { gift ->
            centralConfigVm.removeGift(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, gift)
        },
        onSaveBanner = { id, title, sub, placement, target, prio, active, mediaUrl ->
            centralConfigVm.saveBanner(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, id, title, sub, placement, target, prio, active, mediaUrl)
        },
        onDeleteBanner = { banner ->
            centralConfigVm.deleteBanner(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, banner)
        },
        onSaveCoinPackage = { pkg ->
            centralConfigVm.saveCoinPackage(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, pkg)
        },
        onDeleteCoinPackage = { pkg ->
            centralConfigVm.deleteCoinPackage(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, pkg)
        },
        onSaveVirtualItem = { id, name, desc, type, url, fmt, opts, pub, arch, order, vipTier, uri ->
            centralConfigVm.saveVirtualStoreItem(
                mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole,
                id, name, desc, type, url, fmt, opts, pub, arch, order, vipTier, uri
            )
        },
        onSetVirtualItemStatus = { item, status ->
            centralConfigVm.setVirtualStoreItemStatus(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, item, status)
        },
        onSaveLevelConfig = { updated, note ->
            centralConfigVm.saveLevelConfig(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, levelConfig, updated, note)
        },
        onSaveVipConfig = { updated ->
            centralConfigVm.saveVipConfig(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, vipCfg, updated)
        },
        onSaveAnnouncement = { id, title, body, actLabel, actTarget, active ->
            centralConfigVm.saveAnnouncement(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, id, title, body, actLabel, actTarget, active)
        },
        onDeleteAnnouncement = { ann ->
            centralConfigVm.deleteAnnouncement(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, ann)
        },
        onRollbackVersion = { entry ->
            centralConfigVm.rollbackVersion(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, entry)
        },
        platformPolicy = activePlatformPolicy,
        ceoAgencies = ceoAgencies,
        ceoHosts = ceoHosts,
        ceoAgencyBadges = ceoAgencyBadges,
        ceoHostInvites = ceoHostInvites,
        ceoHostViolations = ceoHostViolations,
        agencyCenterBusy = agencyCenterBusy,
        onOpenAgencyForUserByCeo = { targetUser, agName, ctry, rate ->
            agencyCenterVm.ceoOpenAgencyForUser(targetUser, agName, ctry, rate, actorName)
        },
        onSaveAgencyCommissionTiers = { tiers ->
            agencyCenterVm.ceoSaveCommissionTiers(activePlatformPolicy, tiers, actorName)
        },
        onUpdateAgencyByCeo = { ag, status, rate ->
            agencyCenterVm.ceoUpdateAgency(ag, status, rate)
        },
        onReviewAgencyBadgeByCeo = { agUid, approve, note ->
            agencyCenterVm.ceoReviewBadge(agUid, approve, note)
        },
        onIssueHostViolationByCeo = { host, sev, reason, ev, hrs, perm ->
            agencyCenterVm.ceoIssueHostViolation(host, sev, reason, ev, hrs, perm, actorName)
        },
        onRefreshAllUsersLevels = {
            centralConfigVm.refreshAllUsersLevels(mainVm.uid, actorName, enterpriseVm.isCeo, levelConfig)
        },
        onSweepStaleLiveRooms = {
            centralConfigVm.sweepStaleLiveRooms(mainVm.uid, actorName, enterpriseVm.isCeo)
        },
        onResetAllUsersCoins = { excludeCeo ->
            centralConfigVm.resetAllUsersCoinsToZero(mainVm.uid, actorName, enterpriseVm.isCeo, excludeCeo)
        },
        faceRequests = ceoFaceRequests,
        faceLogs = ceoFaceLogs,
        faceActionBusy = ceoFaceBusy,
        onApproveFace = { req, note -> faceVerifyVm.ceoApprove(req, actorName, note) },
        onRejectFace = { req, note -> faceVerifyVm.ceoRejectAndBlock(req, actorName, note) },
        onSuspendFaceAccount = { req, note -> faceVerifyVm.ceoSuspendSuspiciousAccount(req, actorName, note) },
        allUsers = masterUsers,
        selectedAdminUser = masterSelectedUser,
        searchingAdminUser = masterSearchingUser,
        allLiveRooms = masterLiveRooms,
        allWithdrawals = masterWithdrawals,
        allStaffRoles = masterStaffRoles,
        allCoinSellers = masterCoinSellers,
        allSupportTickets = masterSupportTickets,
        allSafetyReports = masterSafetyReports,
        masterBusyTag = masterBusyTag,
        masterOpStatus = masterOpStatus,
        onDismissMasterStatus = masterAdminVm::clearStatus,
        onSearchAdminUser = masterAdminVm::searchUser,
        onSelectAdminUser = masterAdminVm::selectUser,
        onSyncAllRegisteredIds = { masterAdminVm.syncAllRegisteredIds(enterpriseVm.isCeo) },
        onAdminAdjustUserCoins = { target, amount, dir, note ->
            masterAdminVm.adjustUserCoins(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, target, amount, dir, note)
        },
        onAdminUpdateUserAccount = { target, name, lalaId, vip, badge, status ->
            masterAdminVm.updateUserAccount(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, target, name, lalaId, vip, badge, status)
        },
        onAdminHireOrUpdateCoinSeller = { target, bal, iso, cname, flag, wa, banks, details, active ->
            masterAdminVm.hireOrUpdateCoinSeller(mainVm.uid, actorName, enterpriseVm.isCeo, target, bal, iso, cname, flag, wa, banks, details, active)
        },
        onAdminRemoveCoinSeller = { seller ->
            masterAdminVm.removeCoinSeller(mainVm.uid, actorName, enterpriseVm.isCeo, seller)
        },
        onAdminModerateLiveRoom = { room, status, banner, locked ->
            masterAdminVm.moderateLiveRoom(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, room, status, banner, locked)
        },
        onAdminBoostLiveRoom = { room, boosted, featured, mult ->
            masterAdminVm.boostLiveRoom(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, room, boosted, featured, mult)
        },
        onAdminUpdateWithdrawal = { req, status ->
            masterAdminVm.updateWithdrawalStatus(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, req, status)
        },
        onAdminSaveStaffRole = { target, roleType, active, limit, perms ->
            masterAdminVm.saveStaffRole(mainVm.uid, actorName, enterpriseVm.isCeo, myStaffRole, target, roleType, active, limit, perms)
        },
        onAdminReplyTicket = { ticket, reply ->
            masterAdminVm.replyToSupportTicket(ticket, actorProfile, reply)
        },
        onAdminResolveTicket = masterAdminVm::resolveSupportTicket,
        onAdminResolveReport = masterAdminVm::resolveSafetyReport,
        payrollConfig = payrollCfg,
        payrollAgents = ceoPayrollAgents,
        payrollOrders = ceoPayrollOrders,
        payrollBusy = payrollBusy,
        onAdminAssignPayrollAgent = { target, active, countries, flags ->
            payrollVm.ceoAssignAgent(mainVm.uid, target, active, countries, flags)
        },
        onAdminSavePayrollConfig = { updated ->
            payrollVm.ceoSaveConfig(mainVm.uid, updated)
        },
        onAdminResolvePayrollCredit = { order, note ->
            payrollVm.ceoResolveCreditPayroll(mainVm.uid, order, note)
        },
        onAdminResolvePayrollRefund = { order, note ->
            payrollVm.ceoResolveRefundHost(mainVm.uid, order, note)
        },
        onAdminReturnPayrollToPool = { order, note ->
            payrollVm.ceoReturnOrderToPool(order, note)
        },
        onNotify = mainVm::notify,
        onBack = onBack
    )
}

@Composable
private fun FruitRollerOverlayHost(
    profile: com.example.data.UserProfile?,
    onBack: () -> Unit,
    onOpenBuyCoins: () -> Unit
) {
    val fruitRollerVm: com.example.viewmodel.FruitRollerViewModel = viewModel()
    val safeProfile = profile ?: com.example.data.UserProfile()
    com.example.ui.game.FruitRollerScreen(
        viewModel = fruitRollerVm,
        userProfile = safeProfile,
        onBack = onBack,
        onOpenBuyCoins = onOpenBuyCoins
    )
}







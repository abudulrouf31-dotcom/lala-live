package com.example

import android.app.Application
import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.example.data.AdminPermission
import com.example.data.DefaultLegalPolicies
import com.example.data.LegalPolicyConfig
import com.example.data.LegalPolicyRepository
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.data.level.LevelConfig
import com.example.data.media.MediaUploadState
import com.example.live.LiveSessionForegroundService
import com.example.ui.auth.LoginScreen
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import com.example.ui.components.CosmeticsInventoryScreen
import com.example.ui.components.LalaLuxuryColors
import com.example.ui.components.LalaNavTabSpec
import com.example.ui.components.LalaRoyalBottomNavBar
import com.example.ui.components.LevelUpCelebrationOverlay
import com.example.ui.components.MediaUploadStatusBanner
import com.example.ui.components.MiniLivePlayerOverlay
import com.example.ui.agent.AgentDashboardScreen
import com.example.ui.enterprise.*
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

private enum class MainTab(val label: String, val icon: ImageVector) {
    EXPLORE("Live", Icons.Default.LiveTv),
    PARTY("Party", Icons.Default.Celebration),
    SQUARE("Moments", Icons.Default.Public),
    MESSAGE("Message", Icons.Default.ChatBubble),
    ME("Me", Icons.Default.Person)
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
    data object CeoControlRoom : OverlayRoute
    data object EnterpriseDashboard : OverlayRoute
    data class EnterpriseModule(val dest: EnterpriseDestination) : OverlayRoute
    data class InfoPage(val dest: ProfileDestination) : OverlayRoute
    data class SocialHub(val initialTab: Int = 0) : OverlayRoute
    data object MyAgency : OverlayRoute
    data class GiftCenter(val initialRecipient: PublicProfile? = null) : OverlayRoute
    data object CallHistory : OverlayRoute
    data object ProfileDetail : OverlayRoute
    data object EditProfileData : OverlayRoute
    data object LevelGallery : OverlayRoute
    data object CosmeticsCenter : OverlayRoute
    data object HostDiamondWallet : OverlayRoute
    data object FaceVerification : OverlayRoute
}

class MainActivity : ComponentActivity() {
    private var isLiveRoomOpenForPip: Boolean = false
    private val _restoreLiveRoomNonce = MutableStateFlow(0L)
    private val restoreLiveRoomNonce: StateFlow<Long> = _restoreLiveRoomNonce.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mandatory: Configure Firebase App Check BEFORE Firestore / ViewModels / Firebase calls
        configureAppCheck(this, intent)
        LalaApplication.ensureFirestorePersistenceConfigured(this)
        enableEdgeToEdge()
        handleRestoreIntent(intent)

        setContent {
            LalaLiveAppRoot(
                restoreLiveRoomNonce = restoreLiveRoomNonce,
                onLiveRoomOpenChanged = { open -> isLiveRoomOpenForPip = open }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleRestoreIntent(intent)
    }

    private fun handleRestoreIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(LiveSessionForegroundService.EXTRA_RESTORE_LIVE_ROOM, false) == true) {
            _restoreLiveRoomNonce.value = System.currentTimeMillis()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isLiveRoomOpenForPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
    onLiveRoomOpenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
                    // Guard against transient token refresh flickers before tearing down ViewModels
                    scope.launch {
                        kotlinx.coroutines.delay(650L)
                        if (runCatching { authInstance.currentUser }.getOrNull() == null) {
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
            val prefs by mainVm.preferences.collectAsStateWithLifecycle()
            val publishedVirtualItems by virtualStoreVm.storeItems.collectAsStateWithLifecycle()
            val allAdminVirtualItems by virtualStoreVm.allVirtualItems.collectAsStateWithLifecycle()
            val virtualItemsMap = remember(publishedVirtualItems, allAdminVirtualItems) {
                (publishedVirtualItems + allAdminVirtualItems).associateBy { it.itemId }
            }

            LalaLiveTheme(darkTheme = prefs.darkMode) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalVirtualItemsCatalog provides virtualItemsMap
                ) {
                    AuthenticatedLalaApp(
                        mainVm = mainVm,
                        enterpriseVm = enterpriseVm,
                        socialVm = socialVm,
                        agentVm = agentVm,
                        commissionVm = commissionVm,
                        virtualStoreVm = virtualStoreVm,
                        faceVerifyVm = faceVerifyVm,
                        restoreLiveRoomNonce = restoreLiveRoomNonce,
                        onLiveRoomOpenChanged = onLiveRoomOpenChanged,
                        onSignOut = {
                            explicitSignOut = true
                            mainVm.suspendSessionForBanOrSignOut(stopProfileListener = true)
                            enterpriseVm.stopAllListeners()
                            socialVm.stopAllListeners()
                            virtualStoreVm.bindSession(null, false)
                            AuthManager.signOut(credentialManager, scope) {
                                currentUser = null
                            }
                        }
                    )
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
    restoreLiveRoomNonce: StateFlow<Long>,
    onLiveRoomOpenChanged: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(MainTab.EXPLORE) }
    var overlayStack by remember { mutableStateOf<List<OverlayRoute>>(emptyList()) }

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
    val socialSnackbar by socialVm.snackbar.collectAsStateWithLifecycle()
    LaunchedEffect(socialSnackbar) {
        val msg = socialSnackbar ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        socialVm.clearSnackbar()
    }

    val profile by mainVm.userProfile.collectAsStateWithLifecycle()
    val vStoreItems by virtualStoreVm.storeItems.collectAsStateWithLifecycle()
    val vAllAdminItems by virtualStoreVm.allVirtualItems.collectAsStateWithLifecycle()
    val vMyCollection by virtualStoreVm.myCollection.collectAsStateWithLifecycle()
    val vAllAssignments by virtualStoreVm.allAssignments.collectAsStateWithLifecycle()
    val vUploadState by virtualStoreVm.uploadState.collectAsStateWithLifecycle()
    val vBusy by virtualStoreVm.busy.collectAsStateWithLifecycle()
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
        }
    }

    LaunchedEffect(mainVm.uid, enterpriseVm.isCeo, isAccountRestricted) {
        if (!isAccountRestricted) {
            virtualStoreVm.bindSession(mainVm.uid, enterpriseVm.isCeo)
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
    val coverUploadState by mainVm.coverUploadState.collectAsStateWithLifecycle()
    val socialMediaUploadState by socialVm.mediaUploadState.collectAsStateWithLifecycle()
    val bannerUploadState by enterpriseVm.bannerUploadState.collectAsStateWithLifecycle()
    val mediaMigrationProgress by enterpriseVm.migrationProgress.collectAsStateWithLifecycle()
    val prefs by mainVm.preferences.collectAsStateWithLifecycle()
    val publicRooms by mainVm.publicRooms.collectAsStateWithLifecycle()
    val myHostRooms by mainVm.myHostRooms.collectAsStateWithLifecycle()
    val liveEvents by mainVm.liveEvents.collectAsStateWithLifecycle()
    val squarePosts by mainVm.squarePosts.collectAsStateWithLifecycle()
    val activePostComments by mainVm.activePostComments.collectAsStateWithLifecycle()
    val conversations by mainVm.conversations.collectAsStateWithLifecycle()
    val activeDirectMessages by mainVm.activeDirectMessages.collectAsStateWithLifecycle()
    val notifications by mainVm.notifications.collectAsStateWithLifecycle()
    val officialAnnouncements by mainVm.officialAnnouncements.collectAsStateWithLifecycle()
    val walletTx by mainVm.walletTransactions.collectAsStateWithLifecycle()
    val inventory by mainVm.inventory.collectAsStateWithLifecycle()
    val watchHistory by mainVm.watchHistory.collectAsStateWithLifecycle()
    val blockedUsers by mainVm.blockedUsers.collectAsStateWithLifecycle()
    val myAgent by mainVm.myAgentProfile.collectAsStateWithLifecycle()
    val approvedAgents by mainVm.approvedAgents.collectAsStateWithLifecycle()
    val hostApps by mainVm.hostApplications.collectAsStateWithLifecycle()
    val supportDraft by mainVm.supportDraft.collectAsStateWithLifecycle()
    val myTickets by mainVm.mySupportTickets.collectAsStateWithLifecycle()
    val ceoTickets by mainVm.ceoSupportTickets.collectAsStateWithLifecycle()
    val activeTicketMsgs by mainVm.activeTicketMessages.collectAsStateWithLifecycle()
    val myWithdrawals by mainVm.myWithdrawals.collectAsStateWithLifecycle()
    val ceoWithdrawals by mainVm.ceoWithdrawals.collectAsStateWithLifecycle()
    val safetyReports by mainVm.safetyReports.collectAsStateWithLifecycle()
    val effectiveCoins by mainVm.effectiveCoins.collectAsStateWithLifecycle()
    val effectivePoints by mainVm.effectivePoints.collectAsStateWithLifecycle()
    val activeRoomMsgs by mainVm.activeRoomMessages.collectAsStateWithLifecycle()
    val activeRoomSeats by mainVm.activeRoomSeats.collectAsStateWithLifecycle()
    val lastEndedRoom by mainVm.lastEndedRoom.collectAsStateWithLifecycle()

    // Enterprise RBAC & Portal States
    val myStaffRole by enterpriseVm.myStaffRole.collectAsStateWithLifecycle()
    val myCoinSeller by enterpriseVm.myCoinSeller.collectAsStateWithLifecycle()
    val myHostRecord by enterpriseVm.myHostRecord.collectAsStateWithLifecycle()
    val appSettings by enterpriseVm.appSettings.collectAsStateWithLifecycle()
    val legalPolicies by enterpriseVm.legalPolicies.collectAsStateWithLifecycle()
    val policyPublishing by enterpriseVm.policyPublishing.collectAsStateWithLifecycle()
    val ceoOfficialAnnouncements by enterpriseVm.ceoOfficialAnnouncements.collectAsStateWithLifecycle()
    val announcementPublishing by enterpriseVm.announcementPublishing.collectAsStateWithLifecycle()
    val activeBanners by enterpriseVm.activeBanners.collectAsStateWithLifecycle()
    val officialCoinSellers by enterpriseVm.officialCoinSellers.collectAsStateWithLifecycle()
    val ceoKpis by enterpriseVm.ceoKpis.collectAsStateWithLifecycle()
    val selectedTimeframe by enterpriseVm.selectedTimeframe.collectAsStateWithLifecycle()
    val allUsers by enterpriseVm.allUsers.collectAsStateWithLifecycle()
    val allStaffRoles by enterpriseVm.allStaffRoles.collectAsStateWithLifecycle()
    val allCoinSellers by enterpriseVm.allCoinSellers.collectAsStateWithLifecycle()
    val coinRecharges by enterpriseVm.coinRecharges.collectAsStateWithLifecycle()
    val allAgencies by enterpriseVm.allAgencies.collectAsStateWithLifecycle()
    val bdAgencies by enterpriseVm.bdAgencies.collectAsStateWithLifecycle()
    val allHosts by enterpriseVm.allHosts.collectAsStateWithLifecycle()
    val allLiveRooms by enterpriseVm.allLiveRooms.collectAsStateWithLifecycle()
    val allBanners by enterpriseVm.allBanners.collectAsStateWithLifecycle()
    val rewardsPayouts by enterpriseVm.rewardsPayouts.collectAsStateWithLifecycle()
    val myRewards by enterpriseVm.myRewards.collectAsStateWithLifecycle()
    val allWithdrawals by enterpriseVm.allWithdrawals.collectAsStateWithLifecycle()
    val auditLogs by enterpriseVm.auditLogs.collectAsStateWithLifecycle()
    val adminAuditLogs by enterpriseVm.adminAuditLogs.collectAsStateWithLifecycle()
    val inspectedUserTx by enterpriseVm.inspectedUserTx.collectAsStateWithLifecycle()
    val lookupUser by enterpriseVm.lookupUser.collectAsStateWithLifecycle()
    val sellerInventoryLedger by enterpriseVm.sellerInventoryLedger.collectAsStateWithLifecycle()
    val allDiamondLedger by enterpriseVm.allDiamondLedger.collectAsStateWithLifecycle()
    val coinEconomyLedger by enterpriseVm.coinEconomyLedger.collectAsStateWithLifecycle()
    val badgeCatalog by enterpriseVm.badgeCatalog.collectAsStateWithLifecycle()
    val frameCatalog by enterpriseVm.frameCatalog.collectAsStateWithLifecycle()
    val globalSearchQuery by enterpriseVm.globalSearchQuery.collectAsStateWithLifecycle()
    val globalSearchResults by enterpriseVm.globalSearchResults.collectAsStateWithLifecycle()
    val selectedUser360 by enterpriseVm.selectedUser360.collectAsStateWithLifecycle()
    val user360Loading by enterpriseVm.user360Loading.collectAsStateWithLifecycle()
    val lastTransferReceipt by enterpriseVm.lastTransferReceipt.collectAsStateWithLifecycle()
    val badgeUploadState by enterpriseVm.badgeUploadState.collectAsStateWithLifecycle()
    val coinTxBusy by enterpriseVm.coinTxBusy.collectAsStateWithLifecycle()

    // Social Network, Calling, Gift Center & Agency Economy States
    val incomingRingingCall by socialVm.incomingRingingCall.collectAsStateWithLifecycle()
    val activeCall by socialVm.activeCall.collectAsStateWithLifecycle()
    val giftCatalog by socialVm.giftCatalog.collectAsStateWithLifecycle()
    val latestGiftEffect by socialVm.latestGiftEffect.collectAsStateWithLifecycle()
    val publicProfiles by socialVm.publicProfiles.collectAsStateWithLifecycle()
    val allFollows by socialVm.follows.collectAsStateWithLifecycle()
    val callSessions by socialVm.callSessions.collectAsStateWithLifecycle()
    val myDiamondLedger by socialVm.myDiamondLedger.collectAsStateWithLifecycle()

    // Phase 3: Minimized Live Session, Seat Invitations, Level 1–100 & Paid VIP 1–10 States
    val minimizedLiveSession by mainVm.minimizedLiveSession.collectAsStateWithLifecycle()
    val roomSeatInvitations by mainVm.roomSeatInvitations.collectAsStateWithLifecycle()
    val levelConfig by mainVm.levelConfig.collectAsStateWithLifecycle()
    val vipConfig by mainVm.vipConfig.collectAsStateWithLifecycle()
    val myVipMembership by mainVm.myVipMembership.collectAsStateWithLifecycle()
    val vipHistory by mainVm.vipHistory.collectAsStateWithLifecycle()
    val levelUpEvent by mainVm.levelUpEvent.collectAsStateWithLifecycle()
    val networkQuality by mainVm.networkQuality.collectAsStateWithLifecycle()
    val zegoState by mainVm.zegoState.collectAsStateWithLifecycle()
    val restoreNonce by restoreLiveRoomNonce.collectAsStateWithLifecycle()

    // Agent & Sub-Agency Management System States
    val myAgentWallet by agentVm.myAgentWallet.collectAsStateWithLifecycle()
    val mySubAgencies by agentVm.mySubAgencies.collectAsStateWithLifecycle()
    val myDirectHosts by agentVm.myDirectHosts.collectAsStateWithLifecycle()
    val myAgentLedger by agentVm.myCommissionLedger.collectAsStateWithLifecycle()
    val myAgentWithdrawals by agentVm.myAgentWithdrawals.collectAsStateWithLifecycle()
    val myAgencyRemovals by agentVm.myAgencyRemovalRequests.collectAsStateWithLifecycle()
    val myHostRemovals by agentVm.myHostRemovalRequests.collectAsStateWithLifecycle()
    val myAgencyTransfers by agentVm.myAgencyTransferRequests.collectAsStateWithLifecycle()
    val agentAnalytics by agentVm.analyticsSummary.collectAsStateWithLifecycle()
    val agentTimeframe by agentVm.selectedTimeframe.collectAsStateWithLifecycle()
    // V2 Agent Intelligence, Team, Notifications & Support States
    val agentRankConfig by agentVm.rankConfig.collectAsStateWithLifecycle()
    val myMonthlyTarget by agentVm.myMonthlyTarget.collectAsStateWithLifecycle()
    val myTeamMembers by agentVm.myTeamMembers.collectAsStateWithLifecycle()
    val mySmartNotifications by agentVm.mySmartNotifications.collectAsStateWithLifecycle()
    val mySupportTickets by agentVm.mySupportTickets.collectAsStateWithLifecycle()
    val activeSupportReplies by agentVm.activeTicketReplies.collectAsStateWithLifecycle()

    val followingUidSet = remember(allFollows, mainVm.uid) {
        allFollows.filter { it.followerUid == mainVm.uid }.map { it.targetUid }.toSet()
    }

    val topOverlay = overlayStack.lastOrNull()

    LaunchedEffect(topOverlay) {
        onLiveRoomOpenChanged(topOverlay is OverlayRoute.LiveRoomView)
    }

    LaunchedEffect(restoreNonce) {
        if (restoreNonce > 0L) {
            val restored = mainVm.restoreMinimizedLiveRoom()
            if (restored != null) {
                pushOverlay(OverlayRoute.LiveRoomView(restored))
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (topOverlay != null) {
            when (topOverlay) {
                is OverlayRoute.GoLive -> GoLiveSetupScreen(
                    initialPartyMode = topOverlay.startParty,
                    profile = profile,
                    dailyCoverUploadsUsed = mainVm.getDailyCoverUploadsUsed(),
                    onUploadCoverPhoto = { uri, onUploaded -> mainVm.uploadLiveCoverPhoto(uri, onUploaded) },
                    onScheduleEvent = mainVm::scheduleLiveEvent,
                    onBack = ::popOverlay,
                    onOpenRanking = { pushOverlay(OverlayRoute.Ranking) },
                    onLaunchConfigured = { cfg ->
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
                            roomTheme = cfg.roomTheme
                        ) { created ->
                            mainVm.setZegoVideoQualityPreset(created, cfg.streamQuality)
                            replaceTopOverlay(OverlayRoute.LiveRoomView(created))
                        }
                    }
                )
                is OverlayRoute.LiveRoomView -> {
                    val liveObj = publicRooms.firstOrNull { it.id == topOverlay.room.id }
                        ?: myHostRooms.firstOrNull { it.id == topOverlay.room.id }
                        ?: topOverlay.room
                    LiveRoomScreen(
                        currentUid = mainVm.uid,
                        room = liveObj,
                        messages = activeRoomMsgs,
                        seats = activeRoomSeats,
                        effectiveCoins = effectiveCoins,
                        otherLiveRooms = publicRooms.filter { it.id != liveObj.id && it.status == "live" },
                        giftCatalog = giftCatalog,
                        latestGiftEffect = latestGiftEffect,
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
                                socialVm.sendGift(me, liveObj.hostUid, liveObj.hostName, unifiedGift, qty, liveObj.id, appSettings, levelConfig.thresholds, sourceType = giftSourceType)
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
                                socialVm.sendGift(me, liveObj.hostUid, liveObj.hostName, gift, qty, liveObj.id, appSettings, levelConfig.thresholds, sourceType = giftSourceType)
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
                        friendsList = publicProfiles.filter { it.userId != mainVm.uid },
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
                            popOverlay()
                        },
                        onInviteFriend = { friend ->
                            mainVm.startConversation(
                                friend.displayName,
                                friend.lalaId,
                                "🎉 Join my Live Room \"${liveObj.title}\" on Lala Live!"
                            ) {}
                            mainVm.notify("Invitation sent to ${friend.displayName}")
                        },
                        onOpenFeatureRoute = { routeKey ->
                            when (routeKey) {
                                "ranking" -> pushOverlay(OverlayRoute.Ranking)
                                "reward" -> pushOverlay(OverlayRoute.Reward)
                                "store" -> pushOverlay(OverlayRoute.Store)
                                "vip" -> pushOverlay(OverlayRoute.Vip)
                                "gift_center" -> pushOverlay(OverlayRoute.GiftCenter())
                                "bag" -> pushOverlay(OverlayRoute.Bag)
                                "medals" -> pushOverlay(OverlayRoute.MedalWall)
                                "coins_trading" -> pushOverlay(OverlayRoute.CoinsTrading)
                                "streamer_center" -> pushOverlay(OverlayRoute.StreamerCenter)
                                "messages" -> {
                                    overlayStack = emptyList()
                                    currentTab = MainTab.MESSAGE
                                }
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
                        onReportRoom = { mainVm.submitSafetyReport("room", liveObj.id, "Inappropriate Live Room", liveObj.title) },
                        onEndOrLeave = { durationSecs ->
                            if (liveObj.hostUid == mainVm.uid) {
                                mainVm.endLiveRoom(liveObj, durationSecs) {
                                    replaceTopOverlay(OverlayRoute.LiveSummary)
                                }
                            } else {
                                mainVm.closeLiveMusicPlayer()
                                mainVm.leaveRoomDetails()
                                popOverlay()
                            }
                        }
                    )
                }
                OverlayRoute.LiveSummary -> LiveSummaryScreen(
                    room = lastEndedRoom,
                    onOpenStreamerCenter = { replaceTopOverlay(OverlayRoute.StreamerCenter) },
                    onScheduleEvent = mainVm::scheduleLiveEvent,
                    onDone = { overlayStack = emptyList() }
                )
                OverlayRoute.StreamerCenter -> StreamerCenterScreen(
                    myHostRooms = myHostRooms,
                    liveEvents = liveEvents,
                    onBack = ::popOverlay,
                    onGoLive = { pushOverlay(OverlayRoute.GoLive(startParty = false)) },
                    onScheduleEvent = mainVm::scheduleLiveEvent
                )
                OverlayRoute.Ranking -> RankingScreen(rooms = publicRooms, onBack = ::popOverlay)
                OverlayRoute.Reward -> RewardCenterScreen(
                    transactions = walletTx,
                    onClaimMission = mainVm::claimMissionReward,
                    onBack = ::popOverlay
                )
                OverlayRoute.Store -> DynamicVirtualStoreScreen(
                    profile = profile,
                    storeItems = vStoreItems,
                    myCollection = vMyCollection,
                    busy = vBusy,
                    onPurchaseItem = { itemId, optionId ->
                        profile?.let { buyer -> virtualStoreVm.purchaseItem(buyer, itemId, optionId) }
                    },
                    onOpenMyCollection = { pushOverlay(OverlayRoute.Bag) },
                    onBack = ::popOverlay
                )
                OverlayRoute.Invite -> InviteBonusScreen(
                    profile = profile,
                    onCopied = mainVm::notify,
                    onBack = ::popOverlay
                )
                OverlayRoute.MedalWall -> MedalWallScreen(
                    myHostRoomsCount = myHostRooms.size,
                    myPostsCount = squarePosts.count { it.authorUid == mainVm.uid },
                    hasAgent = myAgent != null,
                    onBack = ::popOverlay
                )
                is OverlayRoute.Wallet -> WalletScreen(
                    initialTab = topOverlay.initialTab,
                    effectiveCoins = effectiveCoins,
                    effectivePoints = effectivePoints,
                    pendingDiamonds = profile?.pendingWithdrawalDiamonds ?: 0L,
                    myLalaId = profile?.lalaId.orEmpty(),
                    isCeoOrCoinAdmin = enterpriseVm.isCeo || enterpriseVm.hasPerm(AdminPermission.COIN_MANAGEMENT),
                    isCoinSeller = myCoinSeller?.active == true,
                    officialCoinSellers = officialCoinSellers,
                    lookupUser = lookupUser,
                    transactions = walletTx,
                    withdrawals = myWithdrawals,
                    onLookupUserById = enterpriseVm::searchTargetUser,
                    onTopUpOrTransferCoins = { target, amount, note ->
                        val me = profile
                        when {
                            enterpriseVm.isCeo || enterpriseVm.hasPerm(AdminPermission.COIN_MANAGEMENT) -> {
                                enterpriseVm.adjustUserCoins(
                                    target = target,
                                    amountCoins = amount,
                                    direction = "add",
                                    packageLabel = "Wallet Direct ID Top-Up",
                                    note = note.ifBlank { "Direct coin credit onto ID ${target.lalaId}" },
                                    asCoinSeller = false
                                )
                            }
                            myCoinSeller?.active == true -> {
                                enterpriseVm.adjustUserCoins(
                                    target = target,
                                    amountCoins = amount,
                                    direction = "add",
                                    packageLabel = "Coin Seller ID Recharge",
                                    note = note.ifBlank { "Seller recharge onto ID ${target.lalaId}" },
                                    asCoinSeller = true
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
                    onBack = ::popOverlay
                )
                OverlayRoute.Vip -> VipMembershipCenterScreen(
                    profile = profile,
                    vipConfig = vipConfig,
                    membership = myVipMembership,
                    vipHistory = vipHistory,
                    onPurchaseOrRenew = mainVm::purchaseOrRenewVip,
                    onBack = ::popOverlay
                )
                OverlayRoute.LevelGallery -> LevelGalleryScreen(
                    profile = profile,
                    levelConfig = levelConfig,
                    myHostRecord = myHostRecord,
                    myAgentProfile = myAgent,
                    onBack = ::popOverlay
                )
                OverlayRoute.Bag -> MyCollectionScreen(
                    profile = profile,
                    myCollection = vMyCollection,
                    busy = vBusy,
                    onToggleEquip = virtualStoreVm::toggleEquipItem,
                    onOpenStore = { pushOverlay(OverlayRoute.Store) },
                    onBack = ::popOverlay
                )
                OverlayRoute.WatchHistory -> WatchHistoryScreen(
                    history = watchHistory,
                    onDeleteItem = mainVm::clearWatchHistoryItem,
                    onBack = ::popOverlay
                )
                OverlayRoute.Settings -> SettingsScreen(
                    profile = profile,
                    preferences = prefs,
                    blockedUsers = blockedUsers,
                    legalConsentSaving = legalConsentSaving,
                    onAcceptLegalConsent = mainVm::recordLegalConsent,
                    onDarkModeChange = mainVm::setDarkMode,
                    onLanguageChange = mainVm::setLanguage,
                    onWatchHistoryToggle = mainVm::setWatchHistoryEnabled,
                    onNotificationsToggle = mainVm::setMessageNotifications,
                    onAutoPlayToggle = mainVm::setAutoPlayVideo,
                    onUnblockUser = mainVm::unblockUser,
                    onSignOut = onSignOut,
                    onBack = ::popOverlay,
                    legalPolicy = legalPolicies,
                    onOpenHelpAndSupport = { pushOverlay(OverlayRoute.HelpAndSupport) },
                    openSupportTicketsCount = myTickets.count { it.status != "solved" }
                )
                is OverlayRoute.AgentCenter -> {
                    val commState by commissionVm.uiState.collectAsStateWithLifecycle()
                    LaunchedEffect(mainVm.uid, mainVm.isCeo) {
                        commissionVm.startObserving(isAdminOrCeo = mainVm.isCeo, agencyUid = mainVm.uid)
                    }
                    AgentDashboardScreen(
                        initialSection = topOverlay.section,
                        currentUid = mainVm.uid,
                        isCeo = mainVm.isCeo,
                        agentProfile = myAgent,
                        agentWallet = myAgentWallet,
                        subAgencies = mySubAgencies,
                        allApprovedAgents = allAgencies.ifEmpty { approvedAgents },
                        publicProfiles = publicProfiles,
                        managedHosts = myDirectHosts,
                        hostApplications = hostApps,
                        commissionLedger = myAgentLedger,
                        agentWithdrawals = myAgentWithdrawals,
                        agencyRemovals = myAgencyRemovals,
                        hostRemovals = myHostRemovals,
                        agencyTransfers = myAgencyTransfers,
                        analytics = agentAnalytics,
                        selectedTimeframe = agentTimeframe,
                        onSelectTimeframe = agentVm::selectTimeframe,
                        onApplyAsAgent = mainVm::applyAsAgent,
                        onCreateSubAgency = { ownerUid, ownerName, ownerLalaId, agName, country, childRate ->
                            myAgent?.let { parent ->
                                agentVm.agentCreateSubAgency(
                                    parentAgent = parent,
                                    ownerUid = ownerUid,
                                    ownerName = ownerName,
                                    ownerLalaId = ownerLalaId,
                                    agencyName = agName,
                                    country = country,
                                    childCommissionRate = childRate,
                                    existingAgencies = allAgencies.ifEmpty { approvedAgents }
                                )
                            }
                        },
                        onToggleSubAgency = { child, enabled ->
                            myAgent?.let { parent -> agentVm.agentToggleSubAgencyEnabled(parent, child, enabled) }
                        },
                        onRequestAgencyTransfer = { child, toUid, toName, reason ->
                            myAgent?.let { parent ->
                                agentVm.agentRequestAgencyTransfer(
                                    parentAgent = parent,
                                    childAgency = child,
                                    toAgentUid = toUid,
                                    toAgentName = toName,
                                    reason = reason,
                                    allAgencies = allAgencies.ifEmpty { approvedAgents }
                                )
                            }
                        },
                        onRequestAgencyRemovalToCeo = { child, reason ->
                            myAgent?.let { parent -> agentVm.agentSubmitAgencyRemovalToCeo(parent, child, reason) }
                        },
                        onAgentReviewAgencyRemoval = agentVm::agentReviewAgencyRemoval,
                        onAgentReviewHostRemoval = agentVm::agentReviewHostRemoval,
                        onSubmitHostTransfer = { host, targetAgency, reason ->
                            agentVm.agentSubmitHostTransfer(host, targetAgency, myAgent?.agencyName ?: "Agent", reason)
                        },
                        onAddHost = mainVm::addHostToAgency,
                        onUpdateHostApp = { app, status -> mainVm.updateHostApplication(app.id, status) },
                        onSubmitAgentWithdrawal = { amount, method, hint ->
                            myAgent?.let { ag -> agentVm.agentSubmitWithdrawal(ag, amount, method, hint) }
                        },
                        onOpenCoinsTrading = { pushOverlay(OverlayRoute.CoinsTrading) },
                        onOpenAgentRanking = { pushOverlay(OverlayRoute.AgentRanking) },
                        onOpenHelpCenter = { pushOverlay(OverlayRoute.HelpCenter) },
                        onOpenRewards = { pushOverlay(OverlayRoute.Reward) },
                        onOpenCeoAgentPanel = {
                            if (mainVm.isCeo) pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.AGENT_MANAGEMENT))
                        },
                        onNotify = mainVm::notify,
                        onBack = ::popOverlay,
                        rankConfig = agentRankConfig,
                        monthlyTarget = myMonthlyTarget,
                        teamMembers = myTeamMembers,
                        smartNotifications = mySmartNotifications,
                        supportTickets = mySupportTickets,
                        activeTicketReplies = activeSupportReplies,
                        onMarkNotificationRead = agentVm::markNotificationRead,
                        onMarkAllNotificationsRead = { agentVm.markAllNotificationsRead(mySmartNotifications) },
                        onSelectSupportTicket = agentVm::selectSupportTicketForReplies,
                        onCreateSupportTicket = { category, txRef, subject, description, screenshotUrl ->
                            myAgent?.let { ag ->
                                agentVm.createSupportTicket(ag, category, txRef, subject, description, screenshotUrl)
                            }
                        },
                        onReplySupportTicket = { ticket, text ->
                            agentVm.replyToSupportTicket(ticket, myAgent?.agencyName ?: "Agent", text, internalOnly = false)
                        },
                        commissionUiState = commState,
                        onDirectSendCoins = { receiverUid, receiverName, coins ->
                            profile?.let { senderProf ->
                                commissionVm.sendDirectCoins(senderProf, receiverUid, receiverName, coins)
                            }
                        }
                    )
                }
                OverlayRoute.AgentRanking -> AgentRankingScreen(agents = approvedAgents, onBack = ::popOverlay)
                OverlayRoute.CoinsTrading -> CoinsTradingScreen(
                    effectiveCoins = effectiveCoins,
                    effectivePoints = effectivePoints,
                    transactions = walletTx,
                    onExchange = mainVm::requestCoinExchange,
                    onBack = ::popOverlay
                )
                OverlayRoute.HelpCenter -> HelpCenterFlowScreen(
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
                OverlayRoute.HelpAndSupport -> HelpAndSupportScreen(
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
                OverlayRoute.ProfileDetail -> UserProfileDetailScreen(
                    profile = profile,
                    prefs = prefs,
                    agentProfile = myAgent,
                    myPosts = squarePosts.filter { it.authorUid == mainVm.uid },
                    onCopyMessage = mainVm::notify,
                    onToggleOnline = { online -> socialVm.updateProfilePrivacyAndPresence(null, online) },
                    onAddPhotoToWall = { uri -> mainVm.uploadPhotoWallImage(uri) },
                    onOpenEditData = { pushOverlay(OverlayRoute.EditProfileData) },
                    onOpenGiftCenter = { pushOverlay(OverlayRoute.GiftCenter()) },
                    onOpenRanking = { pushOverlay(OverlayRoute.Ranking) },
                    onOpenSocialTab = { tabIdx -> pushOverlay(OverlayRoute.SocialHub(initialTab = tabIdx)) },
                    onOpenAuthentication = { pushOverlay(OverlayRoute.FaceVerification) },
                    onOpenMyAgency = { pushOverlay(OverlayRoute.MyAgency) },
                    onOpenMedalWall = { pushOverlay(OverlayRoute.MedalWall) },
                    onBack = ::popOverlay
                )
                OverlayRoute.EditProfileData -> ProfileEditDataScreen(
                    profile = profile,
                    prefs = prefs,
                    onUpdateProfile = mainVm::updateProfile,
                    onUploadAvatar = { uri -> socialVm.uploadProfileAvatar(uri, profile?.avatarUri) },
                    onUploadCover = { uri -> socialVm.uploadProfileCover(uri, profile?.coverUri) },
                    onSaveDob = mainVm::setProfileDob,
                    onSaveInterestTags = mainVm::setProfileInterestTags,
                    onSavePhotoWall = mainVm::setProfilePhotoWall,
                    onUploadPhotoWallSlot = { uri, slotIdx -> mainVm.uploadPhotoWallImage(uri, slotIdx) },
                    onOpenSettings = { pushOverlay(OverlayRoute.Settings) },
                    onCopyMessage = mainVm::notify,
                    onBack = ::popOverlay
                )
                OverlayRoute.CeoControlRoom -> CeoLuxuryTheme {
                    CeoControlRoomScreen(
                        tickets = ceoTickets,
                        activeTicketMessages = activeTicketMsgs,
                        withdrawals = ceoWithdrawals,
                        agents = approvedAgents,
                        reports = safetyReports,
                        onOpenTicketChat = mainVm::openTicketChat,
                        onSendTicketReply = mainVm::sendTicketReply,
                        onResolveTicket = { id -> mainVm.resolveOrRateTicket(id, "solved") },
                        onReviewWithdrawal = mainVm::ceoApproveWithdrawal,
                        onReviewAgent = { agUid, st -> mainVm.ceoReviewAgent(agUid, st) },
                        onResolveReport = mainVm::ceoResolveReport,
                        onBack = ::popOverlay
                    )
                }
                OverlayRoute.EnterpriseDashboard -> CEOSuperAdminDashboard(
                    isCeo = enterpriseVm.isCeo,
                    myStaffRole = myStaffRole,
                    kpis = ceoKpis,
                    selectedTimeframe = selectedTimeframe,
                    onSelectTimeframe = enterpriseVm::selectTimeframe,
                    onOpenDestination = { dest ->
                        if (dest == EnterpriseDestination.SUPPORT_DESK) {
                            pushOverlay(OverlayRoute.CeoControlRoom)
                        } else {
                            pushOverlay(OverlayRoute.EnterpriseModule(dest))
                        }
                    },
                    onBack = ::popOverlay
                )
                OverlayRoute.HostDiamondWallet -> HostDiamondWalletScreen(
                    profile = profile,
                    diamondLedger = myDiamondLedger,
                    withdrawals = myWithdrawals,
                    minWithdrawalDiamonds = appSettings.minWithdrawalPoints.coerceAtLeast(100).toLong(),
                    onRequestWithdrawal = { amount, method, hint ->
                        mainVm.submitWithdrawal(amount, method, hint, appSettings.minWithdrawalPoints.coerceAtLeast(100).toLong())
                    },
                    onBack = ::popOverlay
                )
                is OverlayRoute.EnterpriseModule -> if (topOverlay.dest == EnterpriseDestination.HOST_PORTAL) {
                    HostPortalScreen(
                        hostRecord = myHostRecord,
                        myRewards = myRewards,
                        hostRemovalRequests = myHostRemovals,
                        onRequestHostRemoval = agentVm::hostRequestRemoval,
                        onGoLive = { pushOverlay(OverlayRoute.GoLive(startParty = false)) },
                        onOpenDiamondWallet = { pushOverlay(OverlayRoute.HostDiamondWallet) },
                        onBack = ::popOverlay
                    )
                } else CeoLuxuryTheme {
                    when (topOverlay.dest) {
                        EnterpriseDestination.GLOBAL_USER_SEARCH -> CeoGlobalUserSearchScreen(
                            query = globalSearchQuery,
                            results = globalSearchResults,
                            selected360 = selectedUser360,
                            isLoading360 = user360Loading,
                            onQueryChange = enterpriseVm::updateGlobalSearchQuery,
                            onDirectLookup = enterpriseVm::inspectUser360ByQuery,
                            onInspectUser = enterpriseVm::inspectUser360,
                            onClear360 = enterpriseVm::clearUser360,
                            onQuickAddUserCoins = { u, amt, note ->
                                enterpriseVm.adjustUserCoins(u, amt, "add", "CEO Unlimited Credit", note, asCoinSeller = false)
                            },
                            onQuickAddSellerStock = { seller, amt, reason ->
                                enterpriseVm.adjustSellerInventory(seller, amt, "add", reason)
                            },
                            onJumpManageCoins = { pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.USERS)) },
                            onJumpCoinSeller = { pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.COIN_SELLERS_ADMIN)) },
                            onJumpBadges = { pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.BADGE_FRAME_MANAGEMENT)) },
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.COIN_SELLER_INVENTORY -> CeoCoinSellerInventoryScreen(
                            sellers = allCoinSellers,
                            ledger = sellerInventoryLedger,
                            onAdjustInventory = enterpriseVm::adjustSellerInventory,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.BADGE_FRAME_MANAGEMENT -> CeoBadgeAndFrameManagementScreen(
                            isCeo = enterpriseVm.isCeo,
                            users = allUsers,
                            badgeCatalog = badgeCatalog,
                            frameCatalog = frameCatalog,
                            uploadState = badgeUploadState,
                            onMutateBadgeOrFrame = enterpriseVm::mutateUserBadgeOrFrame,
                            onSetCoinSellerBadgeOverride = enterpriseVm::setCoinSellerBadgeOverride,
                            onCreateCustomBadge = enterpriseVm::saveCustomBadge,
                            onCreateCustomFrame = enterpriseVm::saveCustomFrame,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.TRANSACTION_HISTORY -> CeoTransactionHistoryScreen(
                            economyLedger = coinEconomyLedger,
                            recharges = coinRecharges,
                            diamondLedger = allDiamondLedger,
                            sellerInventoryLedger = sellerInventoryLedger,
                            withdrawals = allWithdrawals,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.USERS -> EnterpriseUserManagementScreen(
                            users = allUsers,
                            sellers = allCoinSellers,
                            agencies = allAgencies,
                            canEditUsers = enterpriseVm.hasPerm(AdminPermission.USER_MANAGEMENT) || enterpriseVm.hasPerm(AdminPermission.MODERATION),
                            canAdjustCoins = enterpriseVm.hasPerm(AdminPermission.COIN_MANAGEMENT),
                            isCeo = enterpriseVm.isCeo,
                            coinAdjustLimit = myStaffRole?.coinAdjustLimit ?: 0L,
                            inspectedWalletTx = inspectedUserTx,
                            onInspectWallet = enterpriseVm::inspectUserWallet,
                            onUpdateUser = enterpriseVm::updateUserProfileAdmin,
                            onAdjustCoins = { u, amt, dir, pkg, note ->
                                enterpriseVm.adjustUserCoins(u, amt, dir, pkg, note, asCoinSeller = false)
                            },
                            onAdjustAgencyCoins = enterpriseVm::adjustAgencyOwnerCoins,
                            onAdjustSellerStock = enterpriseVm::adjustSellerInventory,
                            onOpenAssignItems = { pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.ASSIGN_ITEMS_BY_ID)) },
                            onOpenTransactionHistory = { pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.TRANSACTION_HISTORY)) },
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.COIN_SELLERS_ADMIN -> EnterpriseCoinSellerManagementScreen(
                            sellers = allCoinSellers,
                            users = allUsers,
                            onAppointOrUpdate = { target, bal, daily, maxTx, comm, active ->
                                enterpriseVm.appointCoinSeller(target, bal, daily, maxTx, comm, active)
                            },
                            onAdjustSellerStock = enterpriseVm::adjustSellerInventory,
                            onRemoveSeller = enterpriseVm::removeCoinSeller,
                            onOpenInventory = { pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.COIN_SELLER_INVENTORY)) },
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.COIN_SELLER_PORTAL -> CoinSellerPortalScreen(
                            seller = myCoinSeller,
                            officialSellers = officialCoinSellers,
                            lookupUser = lookupUser,
                            recharges = coinRecharges,
                            lastTransferReceipt = lastTransferReceipt,
                            onDismissReceipt = enterpriseVm::clearLastTransferReceipt,
                            onLookupUser = enterpriseVm::searchTargetUser,
                            onRechargeUser = { u, amt, pkg, note ->
                                enterpriseVm.adjustUserCoins(u, amt, "add", pkg, note, asCoinSeller = true)
                            },
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.AGENCIES_ADMIN -> EnterpriseAgencyManagementScreen(
                            agencies = allAgencies,
                            users = allUsers,
                            staffRoles = allStaffRoles,
                            onSaveAgency = enterpriseVm::saveAgency,
                            onTransferOwnership = enterpriseVm::transferAgencyOwner,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.HOSTS_ADMIN -> EnterpriseHostManagementScreen(
                            hosts = allHosts,
                            users = allUsers,
                            agencies = allAgencies,
                            onSaveHost = enterpriseVm::saveHostRecord,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.HOST_PORTAL -> Unit
                        EnterpriseDestination.BD_PORTAL -> BdPortalScreen(
                            isCeo = enterpriseVm.isCeo,
                            bdAgencies = bdAgencies,
                            allAgencies = allAgencies,
                            myRewards = myRewards,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.LIVE_ROOMS_ADMIN -> EnterpriseLiveRoomsScreen(
                            rooms = allLiveRooms.ifEmpty { publicRooms },
                            canModerateRooms = enterpriseVm.hasPerm(AdminPermission.LIVE_ROOM_MANAGEMENT),
                            canBoostRooms = enterpriseVm.hasPerm(AdminPermission.LIVE_BOOST),
                            onModerateRoom = enterpriseVm::moderateRoom,
                            onBoostRoom = enterpriseVm::boostRoom,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.BANNERS_AND_BOOST -> EnterpriseBannersScreen(
                            banners = allBanners,
                            uploadState = bannerUploadState,
                            onDismissUploadState = enterpriseVm::clearBannerUploadState,
                            onCreateBanner = { title, sub, placement, target, start, end, mediaType, mediaUrl, autoPlay, promoCat, pickedUri, desc, placements, priority, published, audience, thumbUrl ->
                                enterpriseVm.createBanner(
                                    title = title,
                                    subtitle = sub,
                                    placement = placement,
                                    actionTarget = target,
                                    startDate = start,
                                    endDate = end,
                                    mediaType = mediaType,
                                    mediaUrl = mediaUrl,
                                    autoPlay = autoPlay,
                                    promoCategory = promoCat,
                                    pickedImageUri = pickedUri,
                                    description = desc,
                                    placements = placements,
                                    priority = priority,
                                    published = published,
                                    targetAudience = audience,
                                    thumbnailUrl = thumbUrl
                                )
                            },
                            onUpdateBanner = { banner, title, sub, desc, placement, placements, target, start, end, mediaType, mediaUrl, thumbUrl, autoPlay, priority, published, active, audience, pickedUri ->
                                enterpriseVm.updateBanner(
                                    banner = banner,
                                    title = title,
                                    subtitle = sub,
                                    description = desc,
                                    placement = placement,
                                    placements = placements,
                                    actionTarget = target,
                                    startDate = start,
                                    endDate = end,
                                    mediaType = mediaType,
                                    mediaUrl = mediaUrl,
                                    thumbnailUrl = thumbUrl,
                                    autoPlay = autoPlay,
                                    priority = priority,
                                    published = published,
                                    active = active,
                                    targetAudience = audience,
                                    pickedMediaUri = pickedUri
                                )
                            },
                            onToggleBanner = enterpriseVm::toggleBanner,
                            onTogglePublished = enterpriseVm::setBannerPublished,
                            onReorderPriority = enterpriseVm::reorderBannerPriority,
                            onDeleteBanner = enterpriseVm::deleteBanner,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.ADMINS_AND_PERMISSIONS -> EnterpriseAdminPermissionsScreen(
                            isCeo = enterpriseVm.isCeo,
                            currentUid = enterpriseVm.uid,
                            staffRoles = allStaffRoles,
                            users = allUsers,
                            onSaveStaffRole = enterpriseVm::saveStaffPermissions,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.REWARDS_AND_FINANCE -> EnterpriseRewardsAndFinanceScreen(
                            rewards = rewardsPayouts,
                            withdrawals = allWithdrawals,
                            recharges = coinRecharges,
                            users = allUsers,
                            canManageRewards = enterpriseVm.hasPerm(AdminPermission.REWARDS_MANAGEMENT),
                            canManageWithdrawals = enterpriseVm.hasPerm(AdminPermission.WITHDRAWAL_MANAGEMENT),
                            onCreateReward = enterpriseVm::createReward,
                            onUpdateRewardStatus = enterpriseVm::setRewardStatus,
                            onUpdateWithdrawalStatus = enterpriseVm::setWithdrawalStatus,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.APP_SETTINGS -> EnterpriseAppSettingsScreen(
                            settings = appSettings,
                            onSave = enterpriseVm::saveGlobalAppSettings,
                            onBack = ::popOverlay,
                            legalPolicy = legalPolicies,
                            onSaveLegalPolicy = { cfg -> enterpriseVm.saveLegalPolicies(cfg) },
                            onOpenPolicyManagement = {
                                pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.POLICY_MANAGEMENT))
                            },
                            migrationProgress = mediaMigrationProgress,
                            onStartMediaMigration = { resume -> enterpriseVm.startCloudMediaMigration(resume) },
                            onResetMediaMigration = enterpriseVm::resetMediaMigrationCheckpoint
                        )
                        EnterpriseDestination.POLICY_MANAGEMENT -> CeoPolicyManagementScreen(
                            isCeo = enterpriseVm.isCeo,
                            legalPolicy = legalPolicies,
                            policyAuditLogs = auditLogs.filter { it.actionType == "legal_policy_update" },
                            isPublishing = policyPublishing,
                            onPublishPolicy = enterpriseVm::saveLegalPolicies,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.OFFICIAL_ANNOUNCEMENTS -> CeoAnnouncementsScreen(
                            isCeo = enterpriseVm.isCeo,
                            announcements = ceoOfficialAnnouncements,
                            isPublishing = announcementPublishing,
                            onPublish = enterpriseVm::publishOfficialAnnouncement,
                            onDelete = enterpriseVm::deleteOfficialAnnouncement,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.AUDIT_LOGS -> EnterpriseAuditLogsScreen(
                            logs = auditLogs,
                            adminAuditLogs = adminAuditLogs,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.GIFT_AND_ECONOMY -> CeoGiftAndEconomyScreen(
                            isCeo = enterpriseVm.isCeo,
                            appSettings = appSettings,
                            socialVm = socialVm,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.SUPPORT_DESK -> CeoControlRoomScreen(
                            tickets = ceoTickets,
                            activeTicketMessages = activeTicketMsgs,
                            withdrawals = ceoWithdrawals,
                            agents = approvedAgents,
                            reports = safetyReports,
                            onOpenTicketChat = mainVm::openTicketChat,
                            onSendTicketReply = mainVm::sendTicketReply,
                            onResolveTicket = { id -> mainVm.resolveOrRateTicket(id, "solved") },
                            onReviewWithdrawal = mainVm::ceoApproveWithdrawal,
                            onReviewAgent = { agUid, st -> mainVm.ceoReviewAgent(agUid, st) },
                            onResolveReport = mainVm::ceoResolveReport,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.SEAT_MONITORING -> CeoSeatMonitoringScreen(
                            vm = enterpriseVm,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.LEVEL_MANAGEMENT -> CeoLevelManagerScreen(
                            vm = enterpriseVm,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.VIP_MANAGEMENT -> CeoVipManagerScreen(
                            vm = enterpriseVm,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.AGENT_MANAGEMENT -> CeoAgentManagementScreen(
                            isCeo = enterpriseVm.isCeo,
                            allUsers = allUsers,
                            allAgencies = allAgencies,
                            allHosts = allHosts,
                            agentVm = agentVm,
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.COMMISSION_CONTROL -> com.example.ui.enterprise.CeoCommissionControlScreen(
                            viewModel = commissionVm,
                            isCeo = enterpriseVm.isCeo,
                            adminName = profile?.displayName ?: "CEO",
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.FRAME_CREATOR,
                        EnterpriseDestination.ENTRY_ANIMATION_MANAGER,
                        EnterpriseDestination.VIRTUAL_ITEMS_LIBRARY,
                        EnterpriseDestination.VIRTUAL_STORE_ADMIN,
                        EnterpriseDestination.PRICE_DURATION_SETTINGS -> com.example.ui.enterprise.CeoVirtualItemCreatorScreen(
                            isCeo = enterpriseVm.isCeo,
                            actorName = profile?.displayName ?: "CEO",
                            allItems = vAllAdminItems,
                            uploadState = vUploadState,
                            busy = vBusy,
                            initialTab = when (topOverlay.dest) {
                                EnterpriseDestination.VIRTUAL_ITEMS_LIBRARY -> 1
                                EnterpriseDestination.VIRTUAL_STORE_ADMIN,
                                EnterpriseDestination.PRICE_DURATION_SETTINGS -> 2
                                else -> 0
                            },
                            initialType = if (topOverlay.dest == EnterpriseDestination.ENTRY_ANIMATION_MANAGER) {
                                com.example.data.virtualstore.VirtualItemType.ENTRY_ANIMATION
                            } else {
                                com.example.data.virtualstore.VirtualItemType.PROFILE_FRAME
                            },
                            onCreateItem = { name, desc, type, cat, uri, directUrl, pos, scale, ox, oy, animMs, visMs, entryPos, textEff, showId, showNick, sound, roles, rooms, opts, feat, lim, newArr, pop, pub ->
                                virtualStoreVm.createVirtualItem(
                                    actorName = profile?.displayName ?: "CEO",
                                    name = name,
                                    description = desc,
                                    type = type,
                                    category = cat,
                                    pickedUri = uri,
                                    directAssetUrl = directUrl,
                                    displayPositions = pos,
                                    scale = scale,
                                    offsetX = ox,
                                    offsetY = oy,
                                    animationDurationMs = animMs,
                                    visibilityDurationMs = visMs,
                                    entryPosition = entryPos,
                                    textEffect = textEff,
                                    showUserId = showId,
                                    showNickname = showNick,
                                    soundEnabled = sound,
                                    applicableRoles = roles,
                                    applicableRoomTypes = rooms,
                                    durationOptions = opts,
                                    featured = feat,
                                    limitedEdition = lim,
                                    newArrival = newArr,
                                    popular = pop,
                                    published = pub
                                )
                            },
                            onUpdateItem = { existing, newName, newDesc, newCat, newScale, newOpts, feat, lim, pop, pub, arch, replUri ->
                                virtualStoreVm.updateVirtualItem(
                                    actorName = profile?.displayName ?: "CEO",
                                    existing = existing,
                                    newName = newName,
                                    newDescription = newDesc,
                                    newCategory = newCat,
                                    newScale = newScale,
                                    newDurationOptions = newOpts,
                                    newFeatured = feat,
                                    newLimitedEdition = lim,
                                    newPopular = pop,
                                    newPublished = pub,
                                    newArchived = arch,
                                    replacementImageUri = replUri
                                )
                            },
                            onOpenAssignToUser = {
                                pushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.ASSIGN_ITEMS_BY_ID))
                            },
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.ASSIGN_ITEMS_BY_ID -> com.example.ui.enterprise.CeoAssignVirtualItemScreen(
                            isCeo = enterpriseVm.isCeo,
                            users = allUsers,
                            virtualItems = vAllAdminItems,
                            allAssignments = vAllAssignments,
                            busy = vBusy,
                            onAssignItem = { target, item, label, days, isPaid, coins, autoEquip ->
                                virtualStoreVm.assignItemToUser(
                                    actorName = profile?.displayName ?: "CEO",
                                    targetUser = target,
                                    item = item,
                                    durationLabel = label,
                                    durationDays = days,
                                    isPaidAssignment = isPaid,
                                    chargeCoins = coins,
                                    autoEquip = autoEquip
                                )
                            },
                            onExtendAssignment = { asn, addDays ->
                                virtualStoreVm.extendAssignment(profile?.displayName ?: "CEO", asn, addDays)
                            },
                            onRevokeAssignment = { asn, reason ->
                                virtualStoreVm.revokeAssignment(profile?.displayName ?: "CEO", asn, reason)
                            },
                            onReplaceAssignment = { asn, repl ->
                                virtualStoreVm.replaceAssignment(profile?.displayName ?: "CEO", asn, repl)
                            },
                            onBack = ::popOverlay
                        )
                        EnterpriseDestination.FACE_VERIFICATION_ADMIN -> {
                            LaunchedEffect(Unit) { faceVerifyVm.startCeoObservers() }
                            val allFaceRequests by faceVerifyVm.ceoAllRequests.collectAsStateWithLifecycle()
                            val allFaceLogs by faceVerifyVm.ceoLogs.collectAsStateWithLifecycle()
                            val faceCeoBusy by faceVerifyVm.ceoActionBusy.collectAsStateWithLifecycle()
                            val faceCeoBanner by faceVerifyVm.bannerMessage.collectAsStateWithLifecycle()
                            CeoFaceVerificationAdminScreen(
                                isCeo = enterpriseVm.isCeo,
                                requests = allFaceRequests,
                                logs = allFaceLogs,
                                busy = faceCeoBusy,
                                bannerMessage = faceCeoBanner,
                                onDismissBanner = faceVerifyVm::clearBannerMessage,
                                onApprove = { req, note ->
                                    faceVerifyVm.ceoApprove(req, profile?.displayName ?: "CEO", note)
                                },
                                onRejectAndBlock = { req, note ->
                                    faceVerifyVm.ceoRejectAndBlock(req, profile?.displayName ?: "CEO", note)
                                },
                                onSuspendAccount = { req, reason ->
                                    faceVerifyVm.ceoSuspendSuspiciousAccount(req, profile?.displayName ?: "CEO", reason)
                                },
                                onBack = ::popOverlay
                            )
                        }
                    }
                }
                OverlayRoute.FaceVerification -> {
                    val faceUiState by faceVerifyVm.uiState.collectAsStateWithLifecycle()
                    val myFaceRequests by faceVerifyVm.myRequests.collectAsStateWithLifecycle()
                    FaceVerificationScreen(
                        profile = profile,
                        uiState = faceUiState,
                        myRequests = myFaceRequests,
                        onSubmitVerification = faceVerifyVm::submitLiveVerification,
                        onSubmitDuplicateAppeal = faceVerifyVm::submitDuplicateAppealToCeo,
                        onResetUiState = faceVerifyVm::resetUiState,
                        onBack = ::popOverlay
                    )
                }
                is OverlayRoute.SocialHub -> {
                    val me = profile
                    if (me != null) {
                        SocialNetworkHubScreen(
                            myProfile = me,
                            socialVm = socialVm,
                            initialTab = topOverlay.initialTab,
                            onBack = ::popOverlay,
                            onOpenChatWithUser = { target ->
                                mainVm.startConversation(target.displayName, target.lalaId, "Hi ${target.displayName}!") { convId ->
                                    mainVm.openConversation(convId)
                                }
                                overlayStack = emptyList()
                                currentTab = MainTab.MESSAGE
                            },
                            onStartAudioCall = { target ->
                                if (appSettings.callsEnabled) socialVm.initiateCall(me, target.userId, target.displayName, "audio")
                                else mainVm.notify("Calling is currently paused by CEO")
                            },
                            onStartVideoCall = { target ->
                                if (appSettings.callsEnabled) socialVm.initiateCall(me, target.userId, target.displayName, "video")
                                else mainVm.notify("Calling is currently paused by CEO")
                            },
                            onSendGiftToUser = { target -> pushOverlay(OverlayRoute.GiftCenter(initialRecipient = target)) },
                            onBlockUser = { target -> mainVm.blockUser(target.userId, target.displayName, target.lalaId) },
                            onReportUser = { target -> mainVm.submitSafetyReport("user", target.userId, "Reported from Social Network", target.displayName) }
                        )
                    } else {
                        popOverlay()
                    }
                }
                OverlayRoute.MyAgency -> {
                    val me = profile
                    if (me != null) {
                        MyAgencyHubScreen(
                            myProfile = me,
                            myOwnAgency = myAgent,
                            appSettings = appSettings,
                            socialVm = socialVm,
                            agencyRemovalRequests = myAgencyRemovals,
                            onRequestAgencyRemoval = agentVm::agencyOwnerRequestRemoval,
                            onBack = ::popOverlay,
                            onOpenFullAgentCenter = { pushOverlay(OverlayRoute.AgentCenter("Make Money")) }
                        )
                    } else {
                        popOverlay()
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
                        popOverlay()
                    }
                }
                OverlayRoute.CallHistory -> CallHistoryScreen(
                    myUid = mainVm.uid,
                    calls = callSessions,
                    onBack = ::popOverlay,
                    onCallback = { peerUid, peerName, callType ->
                        val me = profile
                        if (me != null && appSettings.callsEnabled) {
                            socialVm.initiateCall(me, peerUid, peerName, callType)
                        } else {
                            mainVm.notify("Calling is unavailable right now")
                        }
                    }
                )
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
                        popOverlay()
                    }
                }
            }
        } else {
            // Compute unread count badge for Message tab (Official Announcements + Security Center + Unread Chats)
            val totalMessageUnread = remember(officialAnnouncements, prefs.readAnnouncementIds, notifications, conversations, mainVm.uid) {
                val annUnread = officialAnnouncements.count { it.id !in prefs.readAnnouncementIds }
                val secUnread = notifications.count { it.category == "account_security" && !it.read }
                val chatUnread = conversations.count {
                    it.lastSenderUid != null && it.lastSenderUid != mainVm.uid && !it.lastReadBy.contains(mainVm.uid)
                }
                annUnread + secUnread + chatUnread
            }

            // Adaptive Main Shell: NavigationRail on wide/tablet screens, NavigationBar on phones
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 720.dp
                if (useRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = Color(0xFF340886),
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        if (tab == MainTab.MESSAGE && totalMessageUnread > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = Color(0xFFFF2B56), contentColor = Color.White) {
                                                        Text(if (totalMessageUnread > 99) "99+" else "$totalMessageUnread", fontSize = 9.sp)
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(21.dp))
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(21.dp))
                                        }
                                    },
                                    label = { Text(tab.label, fontSize = 10.sp) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = LalaLuxuryColors.GoldBright,
                                        selectedTextColor = LalaLuxuryColors.GoldBright,
                                        unselectedIconColor = Color.White.copy(alpha = 0.72f),
                                        unselectedTextColor = Color.White.copy(alpha = 0.72f),
                                        indicatorColor = Color(0xFF6B14EC)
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
                                    levelConfig = levelConfig,
                                    giftCatalog = giftCatalog,
                                    onSelectTab = { currentTab = it },
                                    onPushOverlay = ::pushOverlay
                                )
                            }
                        }
                    }
                } else {
                    val navSpecs = remember(totalMessageUnread) {
                        MainTab.entries.map { tab ->
                            LalaNavTabSpec(
                                key = tab.name.lowercase(),
                                label = tab.label,
                                icon = tab.icon,
                                badgeCount = if (tab == MainTab.MESSAGE) totalMessageUnread else 0,
                                isCenterFeatured = tab == MainTab.SQUARE
                            )
                        }
                    }
                    Scaffold(
                        containerColor = LalaLuxuryColors.LavenderCanvas,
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
                        val allDiscoverableRooms = remember(publicRooms, myHostRooms, minimizedLiveSession) {
                            val combined = linkedMapOf<String, LiveRoom>()
                            // Active host rooms & minimized room first so host's live broadcast appears instantaneously behind tabs
                            minimizedLiveSession?.room?.takeIf { it.status == "live" }?.let { combined[it.id] = it }
                            myHostRooms.filter { it.status == "live" }.forEach { r ->
                                val prev = combined[r.id]
                                if (prev == null || r.lastHeartbeatMillis >= prev.lastHeartbeatMillis) {
                                    combined[r.id] = r
                                }
                            }
                            publicRooms.forEach { r ->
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
                                    levelConfig = levelConfig,
                                    giftCatalog = giftCatalog,
                                    onSelectTab = { currentTab = it },
                                    onPushOverlay = ::pushOverlay
                                )
                            }
                        }
                    }
                }
            }
        }

        // Global Full-Screen Active Audio/Video Call Stage
        activeCall?.let { call ->
            ActiveCallScreen(
                call = call,
                myUid = mainVm.uid,
                onEndCall = socialVm::endActiveCall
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

        // Global Cloud Storage Upload Progress & Status Banner (covers Avatar, Cover, Photo Wall, Moments, Chat, Banners, Announcements)
        val activeUploadState = when {
            socialMediaUploadState !is MediaUploadState.Idle -> socialMediaUploadState
            coverUploadState !is MediaUploadState.Idle -> coverUploadState
            bannerUploadState !is MediaUploadState.Idle -> bannerUploadState
            else -> MediaUploadState.Idle
        }
        LaunchedEffect(activeUploadState) {
            if (activeUploadState is MediaUploadState.Success) {
                kotlinx.coroutines.delay(2400)
                socialVm.clearMediaUploadState()
                mainVm.clearCoverUploadState()
                enterpriseVm.clearBannerUploadState()
            }
        }
        if (activeUploadState !is MediaUploadState.Idle) {
            MediaUploadStatusBanner(
                state = activeUploadState,
                onDismiss = {
                    socialVm.clearMediaUploadState()
                    mainVm.clearCoverUploadState()
                    enterpriseVm.clearBannerUploadState()
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .widthIn(max = 520.dp)
            )
        }

        // Phase 3: Persistent In-App Floating Mini Live Player (keeps broadcast & seat alive while browsing)
        minimizedLiveSession?.takeIf { topOverlay !is OverlayRoute.LiveRoomView }?.let { mini ->
            val liveObj = publicRooms.firstOrNull { it.id == mini.room.id }
                ?: myHostRooms.firstOrNull { it.id == mini.room.id }
                ?: mini.room
            MiniLivePlayerOverlay(
                session = mini,
                liveRoom = liveObj,
                onToggleMute = mainVm::toggleMinimizedMic,
                onRestore = {
                    val restored = mainVm.restoreMinimizedLiveRoom()
                    if (restored != null) {
                        pushOverlay(OverlayRoute.LiveRoomView(restored))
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

        // Global Snackbar Host above all screens
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 80.dp)
        )
    }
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
    levelConfig: LevelConfig,
    giftCatalog: List<com.example.data.GiftCenterItem>,
    onSelectTab: (MainTab) -> Unit,
    onPushOverlay: (OverlayRoute) -> Unit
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
        }
        onSelectTab(MainTab.MESSAGE)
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
            com.example.data.banner.BannerClickDestination.AgencyCenter -> onPushOverlay(OverlayRoute.MyAgency)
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

    when (currentTab) {
        MainTab.EXPLORE -> ExploreScreen(
            currentUid = mainVm.uid,
            rooms = publicRooms,
            appSettings = appSettings,
            promoBanners = activeBanners,
            publicProfiles = publicProfiles,
            posts = squarePosts,
            followingUids = followingUids,
            onBannerClick = handleGlobalBannerClick,
            onBannerImpression = enterpriseVm::trackBannerImpression,
            bannerAudienceContext = bannerAudienceContext,
            onToggleFollow = toggleFollowAction,
            onStartChatWithProfile = startChatAction,
            onOpenRoom = { room ->
                if (mainVm.uid in room.kickedUids && room.hostUid != mainVm.uid) {
                    mainVm.notify("You were kicked out of this live room by the host.")
                } else {
                    mainVm.enterLiveRoom(room)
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
            rooms = publicRooms,
            preferences = prefs,
            promoBanners = activeBanners,
            publicProfiles = publicProfiles,
            posts = squarePosts,
            followingUids = followingUids,
            onBannerClick = handleGlobalBannerClick,
            onBannerImpression = enterpriseVm::trackBannerImpression,
            bannerAudienceContext = bannerAudienceContext,
            onToggleFollow = toggleFollowAction,
            onStartChatWithProfile = startChatAction,
            onSaveFilters = mainVm::savePartyFilters,
            onOpenRoom = { room ->
                if (mainVm.uid in room.kickedUids && room.hostUid != mainVm.uid) {
                    mainVm.notify("You were kicked out of this live room by the host.")
                } else {
                    mainVm.enterLiveRoom(room)
                    onPushOverlay(OverlayRoute.LiveRoomView(room))
                }
            },
            onOpenRanking = { onPushOverlay(OverlayRoute.Ranking) },
            onOpenInvite = { onPushOverlay(OverlayRoute.Invite) },
            onHoldParty = { onPushOverlay(OverlayRoute.GoLive(startParty = true)) }
        )

        MainTab.SQUARE -> SquareScreen(
            currentUid = mainVm.uid,
            posts = squarePosts,
            activeComments = activePostComments,
            followingUids = followingUids,
            publicProfiles = publicProfiles,
            promoBanners = activeBanners,
            rooms = publicRooms,
            giftCatalog = giftCatalog,
            effectiveCoins = effectiveCoins,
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
                    socialVm.sendGift(me, post.authorUid, post.authorName, gift, qty, null, appSettings, levelConfig.thresholds, sourceType = "moment_gift")
                    mainVm.recordPostGiftOnPost(post, qty, gift.coinCost * qty)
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
                if (mainVm.uid in room.kickedUids && room.hostUid != mainVm.uid) {
                    mainVm.notify("You were kicked out of this live room by the host.")
                } else {
                    mainVm.enterLiveRoom(room)
                    onPushOverlay(OverlayRoute.LiveRoomView(room))
                }
            },
            onOpenRanking = { onPushOverlay(OverlayRoute.Ranking) }
        )

        MainTab.MESSAGE -> MessageScreen(
            currentUid = mainVm.uid,
            notifications = notifications,
            officialAnnouncements = officialAnnouncements,
            readAnnouncementIds = prefs.readAnnouncementIds,
            allPublicProfiles = publicProfiles,
            conversations = conversations,
            activeMessages = activeDirectMessages,
            messageNotificationsEnabled = prefs.messageNotifications,
            onMarkNotificationRead = mainVm::markNotificationRead,
            onMarkAnnouncementsRead = mainVm::markAnnouncementsRead,
            onMarkAllUnreadRead = mainVm::markAllUnreadAsRead,
            onEmptyMessageList = mainVm::emptyMessageList,
            onDeleteConversations = mainVm::deleteConversations,
            onToggleMessageNotifications = mainVm::setMessageNotifications,
            onStartChatWithProfile = mainVm::startDirectChatWithProfile,
            onCreateGroupChat = mainVm::createGroupChat,
            onOpenConversation = mainVm::openConversation,
            onSendDirectMessage = { conv, text -> mainVm.sendDirectMessage(conv, text) },
            onSendRichMessage = { conv, text, type, uri ->
                socialVm.sendRichMessage(
                    convId = conv.id,
                    participantUids = conv.participantUids,
                    senderName = profile?.displayName ?: "Creator",
                    text = text,
                    msgType = type,
                    pickedMediaUri = uri
                )
            },
            onDeleteMessage = socialVm::deleteMessage,
            onTypingChanged = socialVm::setTyping,
            onMarkRead = { conv -> socialVm.markRead(conv.id, conv.participantUids) },
            onStartAudioCall = { peerUid, peerName ->
                val me = profile
                if (me != null && appSettings.callsEnabled) socialVm.initiateCall(me, peerUid, peerName, "audio")
                else mainVm.notify("Audio calling is currently unavailable")
            },
            onStartVideoCall = { peerUid, peerName ->
                val me = profile
                if (me != null && appSettings.callsEnabled) socialVm.initiateCall(me, peerUid, peerName, "video")
                else mainVm.notify("Video calling is currently unavailable")
            },
            onBlockUser = mainVm::blockUser,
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
            onOpenHelpCenter = { onPushOverlay(OverlayRoute.HelpCenter) }
        )

        MainTab.ME -> ProfileScreen(
            profile = profile,
            prefs = prefs,
            effectiveCoins = effectiveCoins,
            effectivePoints = effectivePoints,
            agentProfile = myAgent,
            activeBanners = activeBanners,
            legalPolicy = enterpriseVm.legalPolicies.collectAsStateWithLifecycle().value,
            isCeo = mainVm.isCeo,
            myStaffRole = myStaffRole,
            myCoinSeller = myCoinSeller,
            myHostRecord = myHostRecord,
            levelConfig = levelConfig,
            onCopyMessage = mainVm::notify,
            onUpdateProfile = mainVm::updateProfile,
            onUploadAvatar = { uri -> socialVm.uploadProfileAvatar(uri, profile?.avatarUri) },
            onUploadCover = { uri -> socialVm.uploadProfileCover(uri, profile?.coverUri) },
            onUpdatePrivacyAndOnline = socialVm::updateProfilePrivacyAndPresence,
            onOpenSocialTab = { tabIdx -> onPushOverlay(OverlayRoute.SocialHub(initialTab = tabIdx)) },
            onOpenProfileDetail = { onPushOverlay(OverlayRoute.ProfileDetail) },
            onOpenEditData = { onPushOverlay(OverlayRoute.EditProfileData) },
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
                    ProfileDestination.CEO_CONTROL_ROOM -> if (mainVm.isCeo) onPushOverlay(OverlayRoute.CeoControlRoom)
                    ProfileDestination.ENTERPRISE_DASHBOARD -> onPushOverlay(OverlayRoute.EnterpriseDashboard)
                    ProfileDestination.COIN_SELLER_PORTAL -> onPushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.COIN_SELLER_PORTAL))
                    ProfileDestination.BD_PORTAL -> onPushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.BD_PORTAL))
                    ProfileDestination.HOST_PORTAL -> onPushOverlay(OverlayRoute.EnterpriseModule(EnterpriseDestination.HOST_PORTAL))
                    ProfileDestination.SOCIAL_HUB -> onPushOverlay(OverlayRoute.SocialHub(initialTab = 0))
                    ProfileDestination.MY_AGENCY -> onPushOverlay(OverlayRoute.MyAgency)
                    ProfileDestination.GIFT_CENTER -> onPushOverlay(OverlayRoute.GiftCenter())
                    ProfileDestination.CALL_HISTORY -> onPushOverlay(OverlayRoute.CallHistory)
                    ProfileDestination.COSMETICS_CENTER -> onPushOverlay(OverlayRoute.CosmeticsCenter)
                    ProfileDestination.AUTHENTICATION -> onPushOverlay(OverlayRoute.FaceVerification)
                    else -> onPushOverlay(OverlayRoute.InfoPage(dest))
                }
            }
        )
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

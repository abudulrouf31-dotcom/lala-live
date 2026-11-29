package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.*
import com.example.ui.components.LegalPolicyReaderScreen
import com.example.ui.components.LegalPolicySection
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LalaLiveTheme
import com.example.ui.theme.LocalLalaBrand

private enum class PolicyEditorTab(val label: String, val icon: ImageVector) {
    TERMS("Terms", Icons.Default.Gavel),
    PRIVACY("Privacy", Icons.Default.PrivacyTip),
    METADATA("Meta & Audit", Icons.Default.VerifiedUser)
}

/**
 * Dedicated CEO Super Admin Policy Management Studio.
 * Allows real-time authoring, Google Play compliance verification, live user-view preview,
 * and instant Firestore publishing (`/legalPolicies/current`) propagating immediately to
 * Login/Registration, User Agreement dialogs, and Settings screens across all devices.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoPolicyManagementScreen(
    isCeo: Boolean,
    legalPolicy: LegalPolicyConfig,
    policyAuditLogs: List<AuditLog>,
    isPublishing: Boolean,
    onPublishPolicy: (LegalPolicyConfig, (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var activeTab by remember { mutableStateOf(PolicyEditorTab.TERMS) }
    var previewSection by remember { mutableStateOf<LegalPolicySection?>(null) }
    var showPublishConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var localBannerMessage by remember { mutableStateOf<String?>(null) }

    // Draft fields synced with live Firestore snapshot when a new server version arrives
    var policyVersion by remember(legalPolicy.policyVersion, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.policyVersion)
    }
    var lastUpdatedLabel by remember(legalPolicy.lastUpdatedLabel, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.lastUpdatedLabel)
    }
    var companyName by remember(legalPolicy.companyName, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.companyName)
    }
    var contactEmail by remember(legalPolicy.contactEmail, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.contactEmail)
    }
    var termsTitle by remember(legalPolicy.termsTitle, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.termsTitle)
    }
    var termsBody by remember(legalPolicy.termsBody, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.termsBody)
    }
    var privacyTitle by remember(legalPolicy.privacyTitle, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.privacyTitle)
    }
    var privacyBody by remember(legalPolicy.privacyBody, legalPolicy.updatedAt) {
        mutableStateOf(legalPolicy.privacyBody)
    }

    val draftPolicy = remember(
        policyVersion,
        lastUpdatedLabel,
        companyName,
        contactEmail,
        termsTitle,
        termsBody,
        privacyTitle,
        privacyBody
    ) {
        legalPolicy.copy(
            policyVersion = policyVersion,
            lastUpdatedLabel = lastUpdatedLabel,
            companyName = companyName,
            contactEmail = contactEmail,
            termsTitle = termsTitle,
            termsBody = termsBody,
            privacyTitle = privacyTitle,
            privacyBody = privacyBody
        )
    }

    val hasUnsavedChanges by remember(draftPolicy, legalPolicy) {
        derivedStateOf {
            draftPolicy.policyVersion != legalPolicy.policyVersion ||
                draftPolicy.lastUpdatedLabel != legalPolicy.lastUpdatedLabel ||
                draftPolicy.companyName != legalPolicy.companyName ||
                draftPolicy.contactEmail != legalPolicy.contactEmail ||
                draftPolicy.termsTitle != legalPolicy.termsTitle ||
                draftPolicy.termsBody != legalPolicy.termsBody ||
                draftPolicy.privacyTitle != legalPolicy.privacyTitle ||
                draftPolicy.privacyBody != legalPolicy.privacyBody
        }
    }

    val isDraftValid by remember(termsTitle, termsBody, privacyTitle, privacyBody, contactEmail) {
        derivedStateOf {
            termsTitle.isNotBlank() &&
                termsBody.trim().length >= 30 &&
                privacyTitle.isNotBlank() &&
                privacyBody.trim().length >= 30 &&
                contactEmail.contains("@")
        }
    }

    // Exact user-facing full-screen preview
    if (previewSection != null) {
        LegalPolicyReaderScreen(
            section = previewSection ?: LegalPolicySection.TERMS_OF_SERVICE,
            policy = draftPolicy,
            onBack = { previewSection = null }
        )
        return
    }

    LalaLiveTheme(darkTheme = true) {
        val brand = LocalLalaBrand.current
        val colors = MaterialTheme.colorScheme

        val pulseTransition = rememberInfiniteTransition(label = "policy_sync_pulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300),
                repeatMode = RepeatMode.Reverse
            ),
            label = "policy_sync_pulse_alpha"
        )

        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.background.copy(alpha = 0.96f),
                        titleContentColor = colors.onBackground
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("ceo_policy_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.ceo_nav_back)
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.ceo_policy_mgmt_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${legalPolicy.policyVersion} • Instant Firestore Sync",
                                style = MaterialTheme.typography.labelSmall,
                                color = brand.emerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                previewSection = if (activeTab == PolicyEditorTab.PRIVACY) {
                                    LegalPolicySection.PRIVACY_POLICY
                                } else {
                                    LegalPolicySection.TERMS_OF_SERVICE
                                }
                            },
                            modifier = Modifier.testTag("ceo_policy_preview_icon_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.ceo_policy_preview_action),
                                tint = brand.gold
                            )
                        }
                    }
                )
            },
            bottomBar = {
                Surface(
                    color = colors.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (hasUnsavedChanges) {
                                    policyVersion = legalPolicy.policyVersion
                                    lastUpdatedLabel = legalPolicy.lastUpdatedLabel
                                    companyName = legalPolicy.companyName
                                    contactEmail = legalPolicy.contactEmail
                                    termsTitle = legalPolicy.termsTitle
                                    termsBody = legalPolicy.termsBody
                                    privacyTitle = legalPolicy.privacyTitle
                                    privacyBody = legalPolicy.privacyBody
                                    localBannerMessage = "Reverted unsaved draft back to live Firestore policy."
                                } else {
                                    showResetConfirm = true
                                }
                            },
                            enabled = !isPublishing,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ceo_policy_discard_or_reset_btn")
                        ) {
                            Icon(
                                imageVector = if (hasUnsavedChanges) Icons.Default.Undo else Icons.Default.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (hasUnsavedChanges) "Discard" else "Defaults")
                        }

                        Button(
                            onClick = { showPublishConfirm = true },
                            enabled = isCeo && isDraftValid && !isPublishing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ceo_policy_publish_live_btn")
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Publishing…")
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (hasUnsavedChanges) "Publish Live Update" else "Re-Publish Live",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 880.dp)
                        .testTag("ceo_policy_management_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Live Firestore Real-Time Propagation Banner
                    item {
                        PolicySyncHeroCard(
                            legalPolicy = legalPolicy,
                            hasUnsavedChanges = hasUnsavedChanges,
                            pulseAlpha = pulseAlpha
                        )
                    }

                    // Optional transient feedback banner
                    if (localBannerMessage != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = brand.emerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, brand.emerald.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = brand.emerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = localBannerMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurface
                                        )
                                    }
                                    IconButton(
                                        onClick = { localBannerMessage = null },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Segmented Tab Bar: Terms | Privacy | Meta & Audit
                    item {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ceo_policy_tab_bar")
                        ) {
                            PolicyEditorTab.entries.forEachIndexed { idx, tab ->
                                SegmentedButton(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = PolicyEditorTab.entries.size
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("ceo_policy_tab_${tab.name.lowercase()}")
                                ) {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 3. Active Tab Content
                    item {
                        AnimatedContent(
                            targetState = activeTab,
                            label = "ceo_policy_editor_tab_content"
                        ) { tab ->
                            when (tab) {
                                PolicyEditorTab.TERMS -> {
                                    PolicyDocumentEditorCard(
                                        sectionTitle = "Terms of Service Document",
                                        subtitle = "Displayed on Login, Registration, User Agreement dialog, and Settings.",
                                        titleLabel = "Document Header Title",
                                        bodyLabel = "Terms of Service Body Text",
                                        titleValue = termsTitle,
                                        onTitleChange = { termsTitle = it },
                                        bodyValue = termsBody,
                                        onBodyChange = { termsBody = it },
                                        titleTestTag = "ceo_policy_terms_title_input",
                                        bodyTestTag = "ceo_policy_terms_body_input",
                                        quickSnippets = listOf(
                                            "+ 18+ Clause" to "\n\n• 18+ Eligibility: Users must be at least 18 years old to register or broadcast on Lala Live.",
                                            "+ Virtual Coins" to "\n\n• Virtual Economy: In-app Coins and Gifts are virtual entertainment items with no external cash value.",
                                            "+ UGC Safety" to "\n\n• Zero-Tolerance UGC Safety: CSAM, explicit nudity, harassment, and scams result in immediate permanent bans.",
                                            "+ Legal Contact" to "\n\n• Official Legal Contact: $contactEmail ($companyName)."
                                        ),
                                        onPreview = { previewSection = LegalPolicySection.TERMS_OF_SERVICE }
                                    )
                                }

                                PolicyEditorTab.PRIVACY -> {
                                    PolicyDocumentEditorCard(
                                        sectionTitle = "Privacy Policy Document",
                                        subtitle = "Google Play Data Safety & Privacy Protection Summary synced live.",
                                        titleLabel = "Privacy Header Title",
                                        bodyLabel = "Privacy Policy Body Text",
                                        titleValue = privacyTitle,
                                        onTitleChange = { privacyTitle = it },
                                        bodyValue = privacyBody,
                                        onBodyChange = { privacyBody = it },
                                        titleTestTag = "ceo_policy_privacy_title_input",
                                        bodyTestTag = "ceo_policy_privacy_body_input",
                                        quickSnippets = listOf(
                                            "+ 60-Day Deletion" to "\n\n• Account Deletion: Verified deletion requests are completed permanently within 60 days.",
                                            "+ Photo Picker" to "\n\n• Zero-Permission Media: Profile and feed uploads use the Android Photo Picker without broad storage access.",
                                            "+ 18+ Privacy" to "\n\n• Minors Policy: Lala Live does not knowingly collect data from anyone under 18 years old.",
                                            "+ DPO Contact" to "\n\n• Data Protection Officer ($companyName): $contactEmail"
                                        ),
                                        onPreview = { previewSection = LegalPolicySection.PRIVACY_POLICY }
                                    )
                                }

                                PolicyEditorTab.METADATA -> {
                                    PolicyMetadataAndAuditSection(
                                        policyVersion = policyVersion,
                                        onPolicyVersionChange = { policyVersion = it },
                                        onBumpVersion = { policyVersion = incrementPolicyVersion(policyVersion) },
                                        lastUpdatedLabel = lastUpdatedLabel,
                                        onLastUpdatedChange = { lastUpdatedLabel = it },
                                        companyName = companyName,
                                        onCompanyNameChange = { companyName = it },
                                        contactEmail = contactEmail,
                                        onContactEmailChange = { contactEmail = it },
                                        draftPolicy = draftPolicy,
                                        policyAuditLogs = policyAuditLogs,
                                        onPreviewTerms = { previewSection = LegalPolicySection.TERMS_OF_SERVICE },
                                        onPreviewPrivacy = { previewSection = LegalPolicySection.PRIVACY_POLICY }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showPublishConfirm) {
            AlertDialog(
                onDismissRequest = { showPublishConfirm = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = colors.primary
                    )
                },
                title = { Text("Publish Policies Live?") },
                text = {
                    Text(
                        "Publishing v${draftPolicy.policyVersion} (${draftPolicy.lastUpdatedLabel}) will immediately propagate your updated Terms of Service and Privacy Policy via Firestore to all Login, Registration, User Agreement, and Settings screens."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showPublishConfirm = false
                            onPublishPolicy(draftPolicy) { result ->
                                result
                                    .onSuccess {
                                        localBannerMessage = "Published v${draftPolicy.policyVersion} live to Firestore! Registration & Settings updated."
                                    }
                                    .onFailure { err ->
                                        localBannerMessage = err.localizedMessage ?: "Failed to publish legal policies."
                                    }
                            }
                        },
                        modifier = Modifier.testTag("ceo_policy_confirm_publish_btn")
                    ) {
                        Text("Publish Now")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPublishConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showResetConfirm) {
            AlertDialog(
                onDismissRequest = { showResetConfirm = false },
                title = { Text("Restore Play Store Defaults?") },
                text = {
                    Text("This replaces your draft Terms of Service and Privacy Policy with the default Google Play–compliant Lala Live templates. Nothing goes live until you tap Publish.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showResetConfirm = false
                            val defaults = DefaultLegalPolicies.create(
                                companyName = companyName.ifBlank { OFFICIAL_COMPANY_NAME },
                                contactEmail = contactEmail.ifBlank { OFFICIAL_CEO_CONTACT_EMAIL }
                            )
                            policyVersion = defaults.policyVersion
                            lastUpdatedLabel = defaults.lastUpdatedLabel
                            termsTitle = defaults.termsTitle
                            termsBody = defaults.termsBody
                            privacyTitle = defaults.privacyTitle
                            privacyBody = defaults.privacyBody
                            localBannerMessage = "Loaded default Play Store templates into draft. Tap Publish Live Update to push."
                        }
                    ) {
                        Text("Load Defaults")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun PolicySyncHeroCard(
    legalPolicy: LegalPolicyConfig,
    hasUnsavedChanges: Boolean,
    pulseAlpha: Float
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    val syncedTime = legalPolicy.updatedAt?.let { formatTimestamp(it) } ?: "Active default + live listener"

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            brand.heroGradientStart.copy(alpha = 0.22f),
                            colors.surface.copy(alpha = 0.55f)
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(brand.emerald.copy(alpha = pulseAlpha))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "REAL-TIME FIRESTORE SYNC",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = brand.emerald,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (hasUnsavedChanges) brand.amber.copy(alpha = 0.18f) else brand.emerald.copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.dp,
                        if (hasUnsavedChanges) brand.amber.copy(alpha = 0.5f) else brand.emerald.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = if (hasUnsavedChanges) "UNSAVED DRAFT" else "LIVE & SYNCED",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasUnsavedChanges) brand.amber else brand.emerald,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Live Legal Policy Distribution",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )

            Text(
                text = "Current Live Version: v${legalPolicy.policyVersion} • Last Synced: $syncedTime",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val targets = listOf(
                    "Login & Registration" to Icons.Default.Login,
                    "User Agreement Popup" to Icons.Default.Description,
                    "Settings Legal Reader" to Icons.Default.Settings
                )
                items(targets) { (label, icon) ->
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = brand.cyan,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            disabledContainerColor = colors.surface.copy(alpha = 0.85f),
                            disabledLabelColor = colors.onSurface
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PolicyDocumentEditorCard(
    sectionTitle: String,
    subtitle: String,
    titleLabel: String,
    bodyLabel: String,
    titleValue: String,
    onTitleChange: (String) -> Unit,
    bodyValue: String,
    onBodyChange: (String) -> Unit,
    titleTestTag: String,
    bodyTestTag: String,
    quickSnippets: List<Pair<String, String>>,
    onPreview: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val brand = LocalLalaBrand.current
    val wordCount = remember(bodyValue) {
        bodyValue.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = onPreview,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Preview")
                }
            }

            OutlinedTextField(
                value = titleValue,
                onValueChange = { if (it.length <= 120) onTitleChange(it) },
                label = { Text(titleLabel) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(titleTestTag)
            )

            // Quick-insert Play Store clause chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick-Insert Compliance Clauses",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickSnippets) { (label, snippet) ->
                        SuggestionChip(
                            onClick = {
                                if (bodyValue.length + snippet.length <= 25000) {
                                    onBodyChange(bodyValue.trimEnd() + snippet)
                                }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = bodyValue,
                onValueChange = { if (it.length <= 25000) onBodyChange(it) },
                label = { Text(bodyLabel) },
                minLines = 12,
                maxLines = 22,
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (bodyValue.trim().length < 30) "Minimum 30 characters required" else "$wordCount words • Double line break starts new section",
                            color = if (bodyValue.trim().length < 30) colors.error else colors.onSurfaceVariant
                        )
                        Text(
                            text = "${bodyValue.length} / 25,000",
                            color = if (bodyValue.length > 23500) brand.amber else colors.onSurfaceVariant
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(bodyTestTag)
            )
        }
    }
}

@Composable
private fun PolicyMetadataAndAuditSection(
    policyVersion: String,
    onPolicyVersionChange: (String) -> Unit,
    onBumpVersion: () -> Unit,
    lastUpdatedLabel: String,
    onLastUpdatedChange: (String) -> Unit,
    companyName: String,
    onCompanyNameChange: (String) -> Unit,
    contactEmail: String,
    onContactEmailChange: (String) -> Unit,
    draftPolicy: LegalPolicyConfig,
    policyAuditLogs: List<AuditLog>,
    onPreviewTerms: () -> Unit,
    onPreviewPrivacy: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val brand = LocalLalaBrand.current

    val combinedText = remember(draftPolicy.termsBody, draftPolicy.privacyBody) {
        "${draftPolicy.termsBody}\n${draftPolicy.privacyBody}"
    }
    val complianceChecks = remember(combinedText, draftPolicy.contactEmail) {
        listOf(
            "18+ Age Eligibility Requirement" to combinedText.contains("18+", ignoreCase = true),
            "Official Support / DPO Contact Email" to (draftPolicy.contactEmail.contains("@") && combinedText.contains(draftPolicy.contactEmail, ignoreCase = true)),
            "Account Deletion & Data Retention Clause" to (combinedText.contains("delete", ignoreCase = true) && combinedText.contains("60", ignoreCase = true)),
            "UGC Moderation & Safety Rules" to (combinedText.contains("harassment", ignoreCase = true) || combinedText.contains("zero-tolerance", ignoreCase = true)),
            "Virtual Coins / Gifts Terms Disclosed" to (combinedText.contains("coin", ignoreCase = true) && combinedText.contains("gift", ignoreCase = true))
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Metadata editor card
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Version & Data Controller Metadata",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = policyVersion,
                        onValueChange = { if (it.length <= 40) onPolicyVersionChange(it) },
                        label = { Text("Policy Version") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ceo_policy_version_input")
                    )
                    FilledTonalButton(
                        onClick = onBumpVersion,
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("ceo_policy_bump_version_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bump")
                    }
                }

                OutlinedTextField(
                    value = lastUpdatedLabel,
                    onValueChange = { if (it.length <= 60) onLastUpdatedChange(it) },
                    label = { Text("Last Updated Label (shown to users)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ceo_policy_updated_label_input")
                )

                OutlinedTextField(
                    value = companyName,
                    onValueChange = { if (it.length <= 100) onCompanyNameChange(it) },
                    label = { Text("Operator / Data Controller Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ceo_policy_company_input")
                )

                OutlinedTextField(
                    value = contactEmail,
                    onValueChange = { if (it.length <= 120) onContactEmailChange(it) },
                    label = { Text("Official CEO & DPO Contact Email") },
                    singleLine = true,
                    isError = !contactEmail.contains("@"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ceo_policy_contact_email_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPreviewTerms,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Preview Terms")
                    }
                    OutlinedButton(
                        onClick = onPreviewPrivacy,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Preview Privacy")
                    }
                }
            }
        }

        // Play Store Compliance Checklist Card
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val passedCount = complianceChecks.count { it.second }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Google Play Policy Readiness",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$passedCount/${complianceChecks.size} Passed",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (passedCount == complianceChecks.size) brand.emerald else brand.amber
                    )
                }
                complianceChecks.forEach { (label, passed) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = if (passed) brand.emerald else brand.amber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurface
                        )
                    }
                }
            }
        }

        // Publish History Audit Log Card
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Policy Publish History (${policyAuditLogs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (policyAuditLogs.isEmpty()) {
                    Text(
                        text = "No policy updates published yet. Every live publish is recorded immutably in Firestore audit logs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    policyAuditLogs.take(8).forEach { log ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surface.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = log.actorName.ifBlank { "CEO" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = brand.gold
                                    )
                                    Text(
                                        text = log.createdAt?.let { formatTimestamp(it) } ?: "Just now",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun incrementPolicyVersion(current: String): String {
    val trimmed = current.trim().ifBlank { CURRENT_POLICY_VERSION }
    val regex = Regex("^(.*?-v)(\\d+)$")
    val match = regex.matchEntire(trimmed)
    return if (match != null) {
        val prefix = match.groupValues[1]
        val next = (match.groupValues[2].toIntOrNull() ?: 1) + 1
        "$prefix$next"
    } else {
        "$trimmed-v2"
    }
}

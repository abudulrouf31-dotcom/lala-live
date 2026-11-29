package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CURRENT_POLICY_VERSION
import com.example.data.DefaultLegalPolicies
import com.example.data.LegalPolicyConfig

enum class LegalPolicySection(
    val title: String,
    val shortLabel: String,
    val icon: ImageVector,
    val testTagName: String
) {
    USER_AGREEMENT(
        title = "User Agreement & 18+ Eligibility",
        shortLabel = "User Agreement",
        icon = Icons.Default.Description,
        testTagName = "agreement_user_link"
    ),
    TERMS_OF_SERVICE(
        title = "Lala Live Terms of Service",
        shortLabel = "Terms of Service",
        icon = Icons.Default.Gavel,
        testTagName = "agreement_tos_link"
    ),
    PRIVACY_POLICY(
        title = "Privacy Protection Summary",
        shortLabel = "Privacy Policy",
        icon = Icons.Default.PrivacyTip,
        testTagName = "agreement_privacy_link"
    )
}

/**
 * Clean, compact Poppo-style white User Agreement dialog for Lala Live.
 * Tapping "Lala Live Terms Of Service" or "Privacy Policy" opens the full-screen
 * white LegalPolicyReaderScreen when [onOpenFullPolicy] is supplied, or expands
 * an inline preview backed by the live CEO-managed [legalPolicy].
 */
@Composable
fun LegalAgreementDialog(
    onCancel: () -> Unit,
    onAccept: () -> Unit,
    policyVersion: String = CURRENT_POLICY_VERSION,
    initialSection: LegalPolicySection = LegalPolicySection.USER_AGREEMENT,
    initialAgeConfirmed: Boolean = true,
    lastAcceptedAtLabel: String? = null,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create(),
    onOpenFullPolicy: ((LegalPolicySection) -> Unit)? = null
) {
    var expandedSection by remember(initialSection) {
        mutableStateOf(
            if (initialSection == LegalPolicySection.USER_AGREEMENT || onOpenFullPolicy != null) {
                null
            } else {
                initialSection
            }
        )
    }

    val linkIndigo = Color(0xFF5A67F2)
    val titleInk = Color(0xFF17171F)
    val bodyInk = Color(0xFF282832)
    val cancelInk = Color(0xFF686D7A)
    val dividerColor = Color(0xFFECEEF5)

    Dialog(
        onDismissRequest = { if (!isSubmitting) onCancel() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .widthIn(max = 336.dp)
                .testTag("legal_agreement_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "User Agreement",
                        color = titleInk,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "You need to read and agree before registering and logging in",
                        color = bodyInk,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Lala Live Terms Of Service",
                            color = linkIndigo,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    if (onOpenFullPolicy != null) {
                                        onOpenFullPolicy(LegalPolicySection.TERMS_OF_SERVICE)
                                    } else {
                                        expandedSection =
                                            if (expandedSection == LegalPolicySection.TERMS_OF_SERVICE) null
                                            else LegalPolicySection.TERMS_OF_SERVICE
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("agreement_tos_link")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "and ",
                                color = bodyInk,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Privacy Policy",
                                color = linkIndigo,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (onOpenFullPolicy != null) {
                                            onOpenFullPolicy(LegalPolicySection.PRIVACY_POLICY)
                                        } else {
                                            expandedSection =
                                                if (expandedSection == LegalPolicySection.PRIVACY_POLICY) null
                                                else LegalPolicySection.PRIVACY_POLICY
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("agreement_privacy_link")
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = expandedSection != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val section = expandedSection ?: LegalPolicySection.TERMS_OF_SERVICE
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF5F6FB),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp)
                        ) {
                            AnimatedContent(
                                targetState = section,
                                label = "compact_policy_reader"
                            ) { active ->
                                val title = if (active == LegalPolicySection.PRIVACY_POLICY) {
                                    legalPolicy.privacyTitle
                                } else {
                                    legalPolicy.termsTitle
                                }
                                val body = if (active == LegalPolicySection.PRIVACY_POLICY) {
                                    legalPolicy.privacyBody
                                } else {
                                    legalPolicy.termsBody
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = title,
                                            color = linkIndigo,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "v${legalPolicy.policyVersion.ifBlank { policyVersion }}",
                                            color = cancelInk,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Text(
                                        text = body,
                                        color = Color(0xFF3A3D4A),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }

                    if (lastAcceptedAtLabel != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFEAF8F1)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = "Consent saved",
                                    tint = Color(0xFF159A5B),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Agreed • $lastAcceptedAtLabel",
                                    color = Color(0xFF156942),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = errorMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFFFEEF1))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Error",
                                tint = Color(0xFFD62849),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                color = Color(0xFF9E1832),
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 0.8.dp, color = dividerColor)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = !isSubmitting, onClick = onCancel)
                            .testTag("agreement_cancel_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cancel",
                            color = if (isSubmitting) cancelInk.copy(alpha = 0.5f) else cancelInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .fillMaxHeight()
                            .background(dividerColor)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = !isSubmitting, onClick = onAccept)
                            .testTag("agreement_accept_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = linkIndigo
                            )
                        } else {
                            Text(
                                text = "Accept",
                                color = linkIndigo,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

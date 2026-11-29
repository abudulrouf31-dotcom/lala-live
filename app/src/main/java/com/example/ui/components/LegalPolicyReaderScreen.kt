package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LegalPolicyConfig

/**
 * Full-screen crisp white Poppo-style Legal Policy Reader for Lala Live.
 * Dynamically renders live CEO-published Terms of Service or Privacy Protection Summary
 * from Firestore `/legalPolicies/current` with structured headings, clean editorial spacing,
 * and tappable contact email links.
 */
@Composable
fun LegalPolicyReaderScreen(
    section: LegalPolicySection,
    policy: LegalPolicyConfig,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val isPrivacy = section == LegalPolicySection.PRIVACY_POLICY
    val headerTitle = if (isPrivacy) {
        policy.privacyTitle.ifBlank { "Privacy Protection Summary" }
    } else {
        policy.termsTitle.ifBlank { "Lala Live Terms of Service" }
    }
    val documentBody = if (isPrivacy) policy.privacyBody else policy.termsBody

    val blocks = remember(documentBody) {
        documentBody
            .replace("\r\n", "\n")
            .split("\n\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("legal_policy_reader_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Crisp white Poppo-style top navigation header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color.White)
                    .padding(horizontal = 8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(48.dp)
                        .testTag("legal_reader_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = Color(0xFF1A1A22),
                        modifier = Modifier.size(30.dp)
                    )
                }

                Text(
                    text = headerTitle,
                    color = Color(0xFF22222A),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 52.dp)
                )
            }

            HorizontalDivider(thickness = 0.6.dp, color = Color(0xFFF0F1F5))

            // Scrollable clean editorial policy document
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // "Latest updated: November, 2026" line matching reference screenshots
                Text(
                    text = "Latest updated: ${policy.lastUpdatedLabel}  •  v${policy.policyVersion}",
                    color = Color(0xFF22222A),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                )

                blocks.forEach { block ->
                    val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    when {
                        // Major numbered section heading e.g. "1. Lala Live Privacy Protection Summary"
                        lines.size == 1 && Regex("^\\d+\\.\\s+.*").matches(lines.first()) -> {
                            Text(
                                text = lines.first(),
                                color = Color(0xFF1A1A22),
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 24.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        // Sub-section heading e.g. "1.1 What information do you need to provide..."
                        lines.size == 1 && Regex("^\\d+\\.\\d+\\s+.*").matches(lines.first()) -> {
                            Text(
                                text = lines.first(),
                                color = Color(0xFF1A1A22),
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 23.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                lines.forEach { line ->
                                    val containsEmail = policy.contactEmail.isNotBlank() &&
                                        line.contains(policy.contactEmail, ignoreCase = true)
                                    val isEmailLine = line.startsWith("E-mail:", ignoreCase = true) ||
                                        line.startsWith("Official Support", ignoreCase = true)

                                    if (containsEmail && isEmailLine) {
                                        val parts = line.split(policy.contactEmail, limit = 2)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val intent = Intent(
                                                        Intent.ACTION_SENDTO,
                                                        Uri.parse("mailto:${policy.contactEmail}")
                                                    )
                                                    runCatching { context.startActivity(intent) }
                                                }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = parts.firstOrNull().orEmpty(),
                                                color = Color(0xFF333642),
                                                fontSize = 15.5.sp,
                                                lineHeight = 24.sp
                                            )
                                            Text(
                                                text = policy.contactEmail,
                                                color = Color(0xFF3B74E6),
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                lineHeight = 24.sp
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = line,
                                            color = Color(0xFF333642),
                                            fontSize = 15.5.sp,
                                            lineHeight = 25.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

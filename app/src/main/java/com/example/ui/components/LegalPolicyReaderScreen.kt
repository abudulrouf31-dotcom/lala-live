package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LegalPolicyConfig
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush

/**
 * Full-screen cohesive Legal Policy Reader for Lala Live.
 * Adapts to the active Lala theme & Light/Dark mode while dynamically rendering
 * live CEO-published Terms of Service or Privacy Protection Summary from Firestore.
 */
@Composable
fun LegalPolicyReaderScreen(
    section: LegalPolicySection,
    policy: LegalPolicyConfig,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val brand = LocalLalaBrand.current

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
            .testTag("legal_policy_reader_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Cohesive themed top navigation header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(brand.cardSurface.copy(alpha = 0.94f))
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
                        tint = brand.inkPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Text(
                    text = headerTitle,
                    color = brand.inkPrimary,
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 52.dp)
                )
            }

            HorizontalDivider(thickness = 0.8.dp, color = brand.cardBorder)

            // Scrollable editorial policy document
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Official Policy Badge Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = brand.cardSurface,
                    border = BorderStroke(1.dp, brand.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(brand.accentPrimary, brand.accentSecondary)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPrivacy) Icons.Rounded.VerifiedUser else Icons.Rounded.Gavel,
                                contentDescription = headerTitle,
                                tint = Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headerTitle,
                                color = brand.inkPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Latest updated: ${policy.lastUpdatedLabel} • v${policy.policyVersion}",
                                color = brand.accentPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                blocks.forEach { block ->
                    val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    when {
                        lines.size == 1 && Regex("^\\d+\\.\\s+.*").matches(lines.first()) -> {
                            Text(
                                text = lines.first(),
                                color = brand.inkPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 24.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        lines.size == 1 && Regex("^\\d+\\.\\d+\\s+.*").matches(lines.first()) -> {
                            Text(
                                text = lines.first(),
                                color = brand.accentPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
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
                                                color = brand.inkSecondary,
                                                fontSize = 15.sp,
                                                lineHeight = 24.sp
                                            )
                                            Text(
                                                text = policy.contactEmail,
                                                color = brand.accentPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 24.sp
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = line,
                                            color = brand.inkSecondary,
                                            fontSize = 15.sp,
                                            lineHeight = 24.sp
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


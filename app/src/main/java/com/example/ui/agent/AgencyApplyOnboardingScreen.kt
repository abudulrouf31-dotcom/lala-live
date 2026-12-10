package com.example.ui.agent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentProfile
import com.example.data.agent.AgencyCenterEngine
import com.example.data.policy.PlatformPolicyConfig

/**
 * Sleek light-lavender Agency Onboarding & Application Status screen matching the new Agent Center
 * design language. Shown whenever the signed-in user is not yet an approved Agency Owner.
 */
@Composable
fun AgencyApplyOnboardingScreen(
    existingAgent: AgentProfile?,
    policy: PlatformPolicyConfig,
    onApplyAsAgent: (agencyName: String, country: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var agencyName by remember { mutableStateOf(existingAgent?.agencyName ?: "") }
    var country by remember { mutableStateOf(existingAgent?.country?.ifBlank { "Global" } ?: "Global") }
    val tiers = remember(policy) { AgencyCenterEngine.resolveAgencyCommissionLevels(policy) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AcCanvasBg)
            .navigationBarsPadding()
    ) {
        Surface(color = Color.White, shadowElevation = 0.5.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart).testTag("agent_apply_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AcInkDark, modifier = Modifier.size(21.dp))
                }
                Text(
                    text = "Agent Center",
                    color = AcInkDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
        HorizontalDivider(color = Color(0xFFEEEBF6), thickness = 0.6.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Luxury Lavender Hero Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF7B3DF5), Color(0xFF9C5BFF), Color(0xFFC084FC)))
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = AcRoyalGold, modifier = Modifier.size(24.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("LALA LIVE Official Agency", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                            Text(
                                "Recruit hosts & sub-agents, manage live earnings, and earn 4%–20% tiered commission on 70% host base.",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }

            // Status or Application Form
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(0.8.dp, Color(0xFFEEEAF7)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (existingAgent?.status) {
                            "pending" -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = AcCoinGold, modifier = Modifier.size(22.dp))
                                    Text("Application Under CEO Review", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                }
                                Text(
                                    "Your agency \"${existingAgent.agencyName}\" (${existingAgent.country}) is awaiting CEO approval. Once approved, your full Agent Center dashboard unlocks automatically.",
                                    color = AcInkMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 16.5.sp
                                )
                            }
                            "suspended" -> {
                                Text("Agency Account Suspended", color = AcPinkNoticeText, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                Text(
                                    "Your agency \"${existingAgent.agencyName}\" is currently suspended. Please contact LALA LIVE CEO support for review.",
                                    color = AcInkMuted,
                                    fontSize = 12.sp
                                )
                            }
                            else -> {
                                if (existingAgent?.status == "rejected") {
                                    Surface(shape = RoundedCornerShape(10.dp), color = AcPinkNoticeBg, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            "Previous application was declined. You may update your details and re-apply.",
                                            color = AcPinkNoticeText,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                Text("Register Your Agency", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                OutlinedTextField(
                                    value = agencyName,
                                    onValueChange = { if (it.length <= 60) agencyName = it },
                                    label = { Text("Agency Name", fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AcPurplePrimary,
                                        unfocusedBorderColor = Color(0xFFE3DDF2)
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("agent_apply_name_input")
                                )
                                OutlinedTextField(
                                    value = country,
                                    onValueChange = { if (it.length <= 40) country = it },
                                    label = { Text("Country / Region", fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AcPurplePrimary,
                                        unfocusedBorderColor = Color(0xFFE3DDF2)
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("agent_apply_country_input")
                                )
                                Button(
                                    onClick = { onApplyAsAgent(agencyName.trim(), country.trim()) },
                                    enabled = agencyName.trim().length >= 2,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("agent_apply_submit_button")
                                ) {
                                    Text("Submit Agency Application", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Unified L1–L5 Commission Tiers Table (70% Host Base)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(0.8.dp, Color(0xFFEEEAF7)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Official Agency Commission Tiers (L1–L5)", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text(
                            "Formula: Host receives 70% of gift value → Agency earns tier % of Host's 70% (capped at 20%).",
                            color = AcInkMuted,
                            fontSize = 11.sp
                        )
                        tiers.forEachIndexed { idx, tier ->
                            val sample = AgencyCenterEngine.calculateAgencyCommissionFromGift(
                                totalGiftCoins = 100_000L,
                                hostReceivePercent = 70,
                                agencyRatePercent = tier.commissionPercent.toInt()
                            ).agencyCommissionAmount
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF9F8FD),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(14.dp))
                                        Text("Level ${idx + 1} (${tier.levelCode})", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    Text(
                                        "${tier.commissionPercent.toInt()}% • ${acFmt(sample)}/100k",
                                        color = AcPurpleDeep,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

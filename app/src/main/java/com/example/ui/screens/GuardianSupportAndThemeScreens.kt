package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentProfile
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.example.ui.theme.LalaThemePreset
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.text.NumberFormat
import java.util.Locale

data class GuardianTierPlan(
    val id: String,
    val title: String,
    val badgeLabel: String,
    val costCoins: Long,
    val durationDays: Int,
    val gradient: List<Color>,
    val perks: List<String>
)

private val OfficialGuardianPlans = listOf(
    GuardianTierPlan(
        id = "silver",
        title = "Silver Guardian",
        badgeLabel = "SILVER",
        costCoins = 25_000L,
        durationDays = 30,
        gradient = listOf(Color(0xFF475569), Color(0xFF94A3B8)),
        perks = listOf(
            "Priority seat & audience list visibility",
            "Silver Guardian profile & room badge",
            "Special Silver room entry spotlight"
        )
    ),
    GuardianTierPlan(
        id = "gold",
        title = "Gold Guardian",
        badgeLabel = "GOLD",
        costCoins = 80_000L,
        durationDays = 30,
        gradient = listOf(Color(0xFFB45309), Color(0xFFF59E0B)),
        perks = listOf(
            "Exclusive Gold Guardian chat bubble & frame",
            "Anti-mute room protection + priority mic queue",
            "Unlocks Gold Privilege Gifts & spotlight entry"
        )
    ),
    GuardianTierPlan(
        id = "king",
        title = "Royal King Guardian",
        badgeLabel = "KING",
        costCoins = 250_000L,
        durationDays = 30,
        gradient = listOf(Color(0xFF6D28D9), Color(0xFFEC4899), Color(0xFFF59E0B)),
        perks = listOf(
            "Top-rank Royal King Crown in all Live Rooms",
            "Full-screen Golden Entrance Banner & vehicle effect",
            "All Gold perks + 50% creator support credit"
        )
    )
)

/**
 * Interactive Profile & App Theme Customizer Sheet accessible directly from Profile & Profile Detail.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileThemeCustomizerSheet(
    currentPresetKey: String,
    isDarkMode: Boolean,
    displayName: String,
    numericId: String,
    onSelectPreset: (String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val activePreset = remember(currentPresetKey) { LalaThemePreset.fromKey(currentPresetKey) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = brand.cardSurface,
        contentColor = brand.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .testTag("profile_theme_customizer_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Customize Profile & App Theme",
                        color = brand.inkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Choose an official LALA LIVE luxury palette",
                        color = brand.inkSecondary,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = brand.inkSecondary)
                }
            }

            // Live Profile Header Preview
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, activePreset.goldAccent.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                if (isDarkMode) {
                                    listOf(activePreset.heroStartDark, activePreset.heroMidDark, activePreset.heroEndDark)
                                } else {
                                    listOf(activePreset.heroStartLight, activePreset.heroMidLight, activePreset.heroEndLight)
                                }
                            )
                        )
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayName.take(1).uppercase().ifBlank { "L" },
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = displayName.ifBlank { "LALA Creator" },
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ID: $numericId • ${activePreset.label}",
                                color = activePreset.goldAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = if (isDarkMode) "Dark" else "Light",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Light / Dark Mode Switch Row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = brand.subtleSurface,
                border = BorderStroke(0.8.dp, brand.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (isDarkMode) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = brand.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Dark Luxury Mode", color = brand.inkPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            Text("Applies smoothly across all tabs & profiles", color = brand.inkSecondary, fontSize = 11.sp)
                        }
                    }
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = onToggleDarkMode,
                        modifier = Modifier.testTag("profile_theme_dark_switch")
                    )
                }
            }

            // Official Theme Presets Horizontal Cards
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(LalaThemePreset.entries, key = { it.key }) { preset ->
                    val selected = preset.key.equals(currentPresetKey, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = brand.subtleSurface,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) preset.goldAccent else brand.cardBorder
                        ),
                        modifier = Modifier
                            .width(134.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectPreset(preset.key) }
                            .testTag("profile_theme_preset_${preset.key}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(preset.heroStartDark, preset.primaryDark, preset.goldAccent)
                                        )
                                    ),
                                contentAlignment = Alignment.TopEnd
                            ) {
                                if (selected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White,
                                        modifier = Modifier.padding(6.dp).size(18.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = preset.primaryLight,
                                            modifier = Modifier.padding(2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = preset.label,
                                color = brand.inkPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = preset.subtitle,
                                color = brand.inkSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full functional Official Guardian Center (replaces Coming Soon modal).
 * Allows users to select a Creator and purchase Silver, Gold, or Royal King Guardian using real Coins.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardianCenterScreen(
    myProfile: UserProfile?,
    myCoins: Long,
    publicProfiles: List<PublicProfile>,
    onPurchaseGuardian: (tierId: String, tierTitle: String, costCoins: Long, targetHost: PublicProfile?) -> Unit,
    onOpenRecharge: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var selectedPlan by remember { mutableStateOf(OfficialGuardianPlans.first()) }
    var hostSearch by remember { mutableStateOf("") }
    var selectedHost by remember { mutableStateOf<PublicProfile?>(null) }
    val formattedCoins = remember(myCoins) { NumberFormat.getIntegerInstance(Locale.US).format(myCoins) }

    val hostCandidates = remember(publicProfiles, hostSearch, myProfile?.userId) {
        val q = hostSearch.trim().lowercase()
        publicProfiles
            .filter { it.userId != myProfile?.userId }
            .filter {
                q.isEmpty() ||
                    it.displayName.lowercase().contains(q) ||
                    it.lalaId.lowercase().contains(q)
            }
            .take(12)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
            .testTag("guardian_center_screen")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("guardian_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = brand.inkPrimary)
                        }
                    },
                    title = {
                        Text("Guardian Center", color = brand.inkPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    },
                    actions = {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = brand.goldContainer,
                            border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenRecharge)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = brand.gold, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(formattedCoins, color = brand.inkPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "guardian_hero") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(selectedPlan.gradient))
                                .padding(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(selectedPlan.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Text(
                                    text = "${NumberFormat.getIntegerInstance(Locale.US).format(selectedPlan.costCoins)} Coins / ${selectedPlan.durationDays} Days",
                                    color = Color(0xFFFEF08A),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                selectedPlan.perks.forEach { perk ->
                                    Text("• $perk", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                item(key = "guardian_tiers") {
                    Text("Select Guardian Tier", color = brand.inkPrimary, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OfficialGuardianPlans.forEach { plan ->
                            val isSel = plan.id == selectedPlan.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSel) brand.accentPillBg else brand.cardSurface,
                                border = BorderStroke(
                                    width = if (isSel) 1.8.dp else 0.9.dp,
                                    color = if (isSel) brand.accentPrimary else brand.cardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { selectedPlan = plan }
                                    .testTag("guardian_tier_${plan.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(plan.badgeLabel, color = brand.accentPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                    Spacer(Modifier.height(2.dp))
                                    Text("${plan.costCoins / 1000}K", color = brand.inkPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                    Text("30 Days", color = brand.inkSecondary, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                item(key = "guardian_target_host") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = brand.cardSurface,
                        border = BorderStroke(0.9.dp, brand.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Guard a Favorite Creator (Optional)", color = brand.inkPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            OutlinedTextField(
                                value = hostSearch,
                                onValueChange = { hostSearch = it },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                placeholder = { Text("Search host Name or ID...", fontSize = 12.5.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(hostCandidates, key = { it.userId }) { candidate ->
                                    val picked = selectedHost?.userId == candidate.userId
                                    FilterChip(
                                        selected = picked,
                                        onClick = { selectedHost = if (picked) null else candidate },
                                        label = {
                                            Text(
                                                "${candidate.displayName.take(12)} (${candidate.lalaId.takeLast(6)})",
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "guardian_activate_btn") {
                    val hasEnough = myCoins >= selectedPlan.costCoins
                    Button(
                        onClick = {
                            if (hasEnough) {
                                onPurchaseGuardian(selectedPlan.id, selectedPlan.title, selectedPlan.costCoins, selectedHost)
                            } else {
                                onOpenRecharge()
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasEnough) brand.accentPrimary else brand.gold
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("guardian_activate_button")
                    ) {
                        Icon(
                            if (hasEnough) Icons.Default.VerifiedUser else Icons.Default.AddCard,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (hasEnough) {
                                val targetTag = selectedHost?.let { " for ${it.displayName}" }.orEmpty()
                                "Activate ${selectedPlan.title}$targetTag"
                            } else {
                                "Insufficient Coins — Recharge Now"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full functional LALA LIVE Support Fund Portal (replaces Coming Soon modal).
 * Tracks real eligibility and submits Support Fund grant requests directly to the CEO Admin Panel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportFundScreen(
    myProfile: UserProfile?,
    myAgent: AgentProfile?,
    onSubmitGrantApplication: (grantTitle: String, reason: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var selectedGrant by remember { mutableStateOf("Rising Creator Growth Grant") }
    var proposalNote by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    val isAgency = myAgent?.status.equals("approved", ignoreCase = true) || myProfile?.agentActive == true
    val isHost = myProfile?.hostVerified == true || myProfile?.role.equals("host", ignoreCase = true)
    val level = maxOf(myProfile?.userLevel ?: 1, myProfile?.wealthLevel ?: 1)

    val grants = listOf(
        Triple("Rising Creator Growth Grant", "Up to 50,000 Bonus Gems", "For verified hosts with active daily live streaming sessions."),
        Triple("Agency Expansion Support Fund", "Up to 250,000 Coins Credit", "For approved agencies recruiting 5+ active verified hosts."),
        Triple("Festival & PK Spotlight Fund", "Featured Home Banner + 100K", "For top weekly broadcasters hosting official PK championships.")
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
            .testTag("support_fund_screen")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("support_fund_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = brand.inkPrimary)
                        }
                    },
                    title = {
                        Text("Creator Support Fund", color = brand.inkPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "sf_hero") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(listOf(brand.headerStart, brand.headerMid, brand.emerald)))
                                .padding(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("LALA LIVE Official Support Fund", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "Dedicated growth funding for verified Creators, Official Hosts, and Approved Agencies.",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text("Lv.$level", color = Color.White, fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.Star, null, tint = Color(0xFFFDE047), modifier = Modifier.size(14.dp)) }
                                    )
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(if (isAgency) "Approved Agency" else if (isHost) "Official Host" else "Creator", color = Color.White, fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.Verified, null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }

                items(grants, key = { it.first }) { (title, reward, desc) ->
                    val picked = selectedGrant == title
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (picked) brand.accentPillBg else brand.cardSurface,
                        border = BorderStroke(
                            width = if (picked) 1.6.dp else 0.9.dp,
                            color = if (picked) brand.accentPrimary else brand.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { selectedGrant = title }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(title, color = brand.inkPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Surface(shape = RoundedCornerShape(10.dp), color = brand.goldContainer) {
                                    Text(
                                        reward,
                                        color = brand.gold,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(desc, color = brand.inkSecondary, fontSize = 12.sp)
                        }
                    }
                }

                item(key = "sf_form") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = brand.cardSurface,
                        border = BorderStroke(0.9.dp, brand.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Application Details", color = brand.inkPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            OutlinedTextField(
                                value = proposalNote,
                                onValueChange = { proposalNote = it },
                                minLines = 3,
                                maxLines = 5,
                                shape = RoundedCornerShape(12.dp),
                                placeholder = { Text("Describe your streaming schedule, agency host count, or event plan...") },
                                modifier = Modifier.fillMaxWidth().testTag("support_fund_proposal_input")
                            )
                            Button(
                                onClick = {
                                    if (proposalNote.trim().length >= 8) {
                                        onSubmitGrantApplication(selectedGrant, proposalNote.trim())
                                        submitted = true
                                        proposalNote = ""
                                    }
                                },
                                enabled = proposalNote.trim().length >= 8,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("support_fund_submit_btn")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (submitted) "Application Sent to CEO Desk" else "Submit Support Fund Application", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

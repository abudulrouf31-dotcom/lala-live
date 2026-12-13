package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.LocalLalaBrand

private enum class HelpSupportSubScreen {
    HUB,
    FAQS,
    REPORT_PROBLEM,
    LIVE_CHAT_LOBBY,
    LIVE_CHAT_THREAD
}

/**
 * Dedicated Help & Support screen accessible directly from Settings.
 * Links users to:
 *  1. Searchable & categorized FAQs
 *  2. Report a Problem (with zero-permission Android Photo Picker & Firestore ticket/safety routing)
 *  3. Real-time Live Chat Support backed by Firestore support tickets & live messaging
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpAndSupportScreen(
    myTickets: List<SupportTicket>,
    activeTicketMessages: List<SupportMessage>,
    supportHours: String,
    legalPolicy: LegalPolicyConfig,
    onCreateTicket: (String, String, String, String?, (SupportTicket) -> Unit) -> Unit,
    onOpenTicketChat: (SupportTicket) -> Unit,
    onSendTicketReply: (SupportTicket, String, Boolean) -> Unit,
    onResolveOrRateTicket: (String, String, Int?, String?) -> Unit,
    onSubmitSafetyReport: (String, String, String, String?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme

    var subScreen by remember { mutableStateOf(HelpSupportSubScreen.HUB) }
    var activeTicket by remember { mutableStateOf<SupportTicket?>(null) }
    var expandedHubFaqId by remember { mutableStateOf<String?>(null) }
    var fullPolicySection by remember { mutableStateOf<LegalPolicySection?>(null) }

    val openTickets = remember(myTickets) {
        myTickets.filter { it.status != "solved" }
    }
    val unreadCount = remember(myTickets) {
        myTickets.count { it.unreadForUser }
    }

    if (fullPolicySection != null) {
        LegalPolicyReaderScreen(
            section = fullPolicySection ?: LegalPolicySection.TERMS_OF_SERVICE,
            policy = legalPolicy,
            onBack = { fullPolicySection = null }
        )
        return
    }

    BackHandler {
        when (subScreen) {
            HelpSupportSubScreen.HUB -> onBack()
            HelpSupportSubScreen.LIVE_CHAT_THREAD -> subScreen = HelpSupportSubScreen.LIVE_CHAT_LOBBY
            else -> subScreen = HelpSupportSubScreen.HUB
        }
    }

    when (subScreen) {
        HelpSupportSubScreen.HUB -> {
            val pulseTransition = rememberInfiniteTransition(label = "support_online_pulse")
            val onlineAlpha by pulseTransition.animateFloat(
                initialValue = 0.4f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "support_online_pulse_alpha"
            )

            Scaffold(
                topBar = {
                    LalaTopBar(
                        title = stringResource(R.string.help_support_title),
                        onBack = onBack
                    )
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
                            .widthIn(max = 720.dp)
                            .testTag("help_and_support_hub"),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. Live Support Hero Banner
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = colors.surfaceVariant.copy(alpha = 0.6f),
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
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(brand.emerald.copy(alpha = onlineAlpha))
                                        )
                                        Text(
                                            text = "SUPPORT ONLINE • ${supportHours.ifBlank { "24/7" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = brand.emerald
                                        )
                                    }
                                    Text(
                                        text = "How can we help you today?",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Browse instant answers, report an app or safety issue, or chat directly with Lala Live Support.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // 2. Three Primary Support Links: FAQs, Report a Problem, Live Chat Support
                        item {
                            Text(
                                text = "Support Options",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HelpActionLinkCard(
                                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                                    accent = brand.cyan,
                                    title = stringResource(R.string.help_support_faqs_title),
                                    subtitle = "Search answers for livestreaming, coins, agencies & account settings",
                                    badgeText = "${LalaCatalogs.faqs.size} Topics",
                                    testTag = "help_link_faqs",
                                    onClick = { subScreen = HelpSupportSubScreen.FAQS }
                                )

                                HelpActionLinkCard(
                                    icon = Icons.Default.BugReport,
                                    accent = brand.amber,
                                    title = stringResource(R.string.help_support_report_title),
                                    subtitle = "Report bugs, payment issues, audio/video glitches, or user safety concerns",
                                    badgeText = "Priority",
                                    testTag = "help_link_report_problem",
                                    onClick = { subScreen = HelpSupportSubScreen.REPORT_PROBLEM }
                                )

                                HelpActionLinkCard(
                                    icon = Icons.Default.SupportAgent,
                                    accent = brand.emerald,
                                    title = stringResource(R.string.help_support_live_chat_title),
                                    subtitle = if (openTickets.isNotEmpty()) {
                                        "${openTickets.size} active conversation(s) • Real-time support desk"
                                    } else {
                                        "Start a real-time chat with our 24/7 support specialists"
                                    },
                                    badgeText = when {
                                        unreadCount > 0 -> "$unreadCount New Reply"
                                        openTickets.isNotEmpty() -> "${openTickets.size} Active"
                                        else -> "Live"
                                    },
                                    testTag = "help_link_live_chat",
                                    onClick = { subScreen = HelpSupportSubScreen.LIVE_CHAT_LOBBY }
                                )
                            }
                        }

                        // 3. Active Support Conversations Quick Resume (if any)
                        if (openTickets.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Active Support Chats",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = { subScreen = HelpSupportSubScreen.LIVE_CHAT_LOBBY }) {
                                        Text("See All")
                                    }
                                }
                            }
                            items(openTickets.take(2), key = { it.id }) { ticket ->
                                LalaCard(
                                    onClick = {
                                        activeTicket = ticket
                                        onOpenTicketChat(ticket)
                                        subScreen = HelpSupportSubScreen.LIVE_CHAT_THREAD
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${ticket.ticketNumber} • ${ticket.issueDetail}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (ticket.unreadForUser) {
                                            Badge { Text("NEW") }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = ticket.lastMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 4. Quick Popular FAQs Preview
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Popular Questions",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = { subScreen = HelpSupportSubScreen.FAQS }) {
                                    Text("View All FAQs")
                                }
                            }
                        }

                        items(LalaCatalogs.faqs.take(3), key = { "hub_${it.id}" }) { faq ->
                            val expanded = expandedHubFaqId == faq.id
                            LalaCard(onClick = { expandedHubFaqId = if (expanded) null else faq.id }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = faq.question,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (expanded) "Collapse" else "Expand"
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Text(
                                        text = faq.answer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                            }
                        }

                        // 5. Direct Email & Legal Policies Footer Card
                        item {
                            val supportEmail = legalPolicy.contactEmail.ifBlank { OFFICIAL_CEO_CONTACT_EMAIL }
                            LalaCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Direct Contact & Legal",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Official Support Desk: $supportEmail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AssistChip(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$supportEmail"))
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Email Support") }
                                    )
                                    AssistChip(
                                        onClick = { fullPolicySection = LegalPolicySection.TERMS_OF_SERVICE },
                                        leadingIcon = {
                                            Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Terms of Service") }
                                    )
                                    AssistChip(
                                        onClick = { fullPolicySection = LegalPolicySection.PRIVACY_POLICY },
                                        leadingIcon = {
                                            Icon(Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Privacy Policy") }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HelpSupportSubScreen.FAQS -> {
            HelpFaqsSubScreen(
                onStartLiveChat = { subScreen = HelpSupportSubScreen.LIVE_CHAT_LOBBY },
                onBack = { subScreen = HelpSupportSubScreen.HUB }
            )
        }

        HelpSupportSubScreen.REPORT_PROBLEM -> {
            ReportProblemSubScreen(
                onSubmitReport = { issueType, description, targetId, isSafety ->
                    if (isSafety) {
                        onSubmitSafetyReport(
                            "user",
                            targetId?.takeIf { it.isNotBlank() } ?: "app_safety",
                            issueType,
                            description
                        )
                    }
                    onCreateTicket(
                        "Report Complaints",
                        issueType,
                        description,
                        targetId?.takeIf { it.isNotBlank() }
                    ) { created ->
                        activeTicket = created
                        onOpenTicketChat(created)
                        subScreen = HelpSupportSubScreen.LIVE_CHAT_THREAD
                    }
                },
                onBack = { subScreen = HelpSupportSubScreen.HUB }
            )
        }

        HelpSupportSubScreen.LIVE_CHAT_LOBBY -> {
            LiveChatSupportLobbySubScreen(
                tickets = myTickets,
                onOpenTicket = { ticket ->
                    activeTicket = ticket
                    onOpenTicketChat(ticket)
                    subScreen = HelpSupportSubScreen.LIVE_CHAT_THREAD
                },
                onStartNewLiveChat = { topic, firstMessage ->
                    onCreateTicket(
                        "Consult",
                        "Live Chat • $topic",
                        firstMessage,
                        null
                    ) { created ->
                        activeTicket = created
                        onOpenTicketChat(created)
                        subScreen = HelpSupportSubScreen.LIVE_CHAT_THREAD
                    }
                },
                onBack = { subScreen = HelpSupportSubScreen.HUB }
            )
        }

        HelpSupportSubScreen.LIVE_CHAT_THREAD -> {
            val currentTicket = myTickets.firstOrNull { it.id == activeTicket?.id } ?: activeTicket
            if (currentTicket == null) {
                subScreen = HelpSupportSubScreen.LIVE_CHAT_LOBBY
                return
            }
            TicketChatScreen(
                ticket = currentTicket,
                messages = activeTicketMessages,
                asCeo = false,
                onSendReply = { text -> onSendTicketReply(currentTicket, text, false) },
                onMarkSolvedAndRate = { stars, comment ->
                    onResolveOrRateTicket(currentTicket.id, "solved", stars, comment)
                },
                onBack = { subScreen = HelpSupportSubScreen.LIVE_CHAT_LOBBY }
            )
        }
    }
}

@Composable
private fun HelpActionLinkCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    badgeText: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    LalaCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HelpFaqsSubScreen(
    onStartLiveChat: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("FAQs") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var votes by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    val filteredFaqs = remember(selectedCategory, searchQuery) {
        LalaCatalogs.faqs.filter { faq ->
            (selectedCategory == "FAQs" || faq.category.equals(selectedCategory, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    faq.question.contains(searchQuery, ignoreCase = true) ||
                    faq.answer.contains(searchQuery, ignoreCase = true))
        }
    }

    Scaffold(
        topBar = { LalaTopBar(title = stringResource(R.string.help_support_faqs_title), onBack = onBack) }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("help_faqs_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search FAQs (coins, live, host, report)...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("help_faqs_search_input")
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LalaCatalogs.helpCategories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(if (cat == "FAQs") "All Topics" else cat) }
                            )
                        }
                    }
                }

                if (filteredFaqs.isEmpty()) {
                    item {
                        LalaEmptyState(
                            title = "No matching FAQs found",
                            subtitle = "Try another keyword or connect directly with Live Chat Support.",
                            actionLabel = "Open Live Chat Support",
                            onAction = onStartLiveChat
                        )
                    }
                } else {
                    items(filteredFaqs, key = { it.id }) { faq ->
                        val expanded = expandedId == faq.id
                        LalaCard(onClick = { expandedId = if (expanded) null else faq.id }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = faq.category.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(faq.question, style = MaterialTheme.typography.titleSmall)
                                }
                                Icon(
                                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand"
                                )
                            }
                            AnimatedVisibility(visible = expanded) {
                                Column(modifier = Modifier.padding(top = 10.dp)) {
                                    Text(
                                        text = faq.answer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Was this helpful?", style = MaterialTheme.typography.labelSmall)
                                        FilterChip(
                                            selected = votes[faq.id] == true,
                                            onClick = { votes = votes + (faq.id to true) },
                                            label = { Text("Yes") }
                                        )
                                        FilterChip(
                                            selected = votes[faq.id] == false,
                                            onClick = { votes = votes + (faq.id to false) },
                                            label = { Text("No") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Still need help?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Start a live support conversation with our team anytime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        LalaGradientButton(
                            text = "Chat with Live Support",
                            onClick = onStartLiveChat,
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "help_faqs_live_chat_btn"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportProblemSubScreen(
    onSubmitReport: (issueType: String, description: String, targetId: String?, isSafety: Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    val problemTypes = remember {
        listOf(
            "App Bug / Crash",
            "Coins & Recharge Issue",
            "Live Stream / Audio",
            "Account & Login",
            "User / Safety Report"
        )
    }

    var selectedType by remember { mutableStateOf(problemTypes.first()) }
    var targetId by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var screenshotUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        screenshotUri = uri
    }

    val isSafetyReport = selectedType == "User / Safety Report"
    val canSubmit = description.trim().length >= 8

    Scaffold(
        topBar = { LalaTopBar(title = stringResource(R.string.help_support_report_title), onBack = onBack) }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .imePadding()
                    .testTag("help_report_problem_form"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    LalaCard(
                        containerColor = brand.amber.copy(alpha = 0.14f),
                        borderColor = brand.amber.copy(alpha = 0.55f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = brand.amber)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Problem reports are prioritized and open a live tracking thread with the Support Desk immediately.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                item {
                    Text("1. What went wrong?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        problemTypes.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(type) }
                            )
                        }
                    }
                }

                if (isSafetyReport || selectedType == "Live Stream / Audio") {
                    item {
                        OutlinedTextField(
                            value = targetId,
                            onValueChange = { if (it.length <= 40) targetId = it },
                            label = { Text(if (isSafetyReport) "Reported User Lala ID (optional)" else "Room ID or Host Lala ID (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("report_problem_target_id_input")
                        )
                    }
                }

                item {
                    Text("2. Describe the problem", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = { if (it.length <= 250) description = it },
                        label = { Text("Include steps or details (${description.length}/250)") },
                        minLines = 4,
                        maxLines = 7,
                        supportingText = {
                            if (description.isNotEmpty() && !canSubmit) {
                                Text("Please enter at least 8 characters.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("report_problem_description_input")
                    )
                }

                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.height(48.dp).testTag("report_problem_attach_btn")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (screenshotUri == null) "Attach Screenshot" else "Change Screenshot")
                        }
                        if (screenshotUri != null) {
                            AsyncImage(
                                model = screenshotUri,
                                contentDescription = "Selected screenshot preview",
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            onSubmitReport(
                                selectedType,
                                description.trim(),
                                targetId.trim().takeIf { it.isNotBlank() },
                                isSafetyReport
                            )
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("report_problem_submit_btn")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Submit Problem Report", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveChatSupportLobbySubScreen(
    tickets: List<SupportTicket>,
    onOpenTicket: (SupportTicket) -> Unit,
    onStartNewLiveChat: (topic: String, message: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    val topics = remember { listOf("Account & Login", "Coins & Wallet", "Live Room Help", "Agency & Host", "General Question") }

    var selectedTopic by remember { mutableStateOf(topics.first()) }
    var message by remember { mutableStateOf("") }

    Scaffold(
        topBar = { LalaTopBar(title = stringResource(R.string.help_support_live_chat_title), onBack = onBack) }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .imePadding()
                    .testTag("help_live_chat_lobby"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Start a New Live Chat Card
                item {
                    LalaCard(
                        borderColor = brand.emerald.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.SupportAgent, contentDescription = null, tint = brand.emerald)
                            Text(
                                text = "Start a New Live Chat",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Messages sync in real time with Lala Live Support Specialists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            topics.forEach { topic ->
                                FilterChip(
                                    selected = selectedTopic == topic,
                                    onClick = { selectedTopic = topic },
                                    label = { Text(topic) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = message,
                            onValueChange = { if (it.length <= 250) message = it },
                            label = { Text("How can our support agent help? (${message.length}/250)") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth().testTag("live_chat_first_message_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        LalaGradientButton(
                            text = "Start Live Chat Now",
                            enabled = message.trim().isNotEmpty(),
                            onClick = {
                                val text = message.trim()
                                if (text.isNotEmpty()) {
                                    message = ""
                                    onStartNewLiveChat(selectedTopic, text)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "live_chat_start_btn"
                        )
                    }
                }

                // Existing Live Chat Conversations
                item {
                    Text(
                        text = "Your Conversations (${tickets.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (tickets.isEmpty()) {
                    item {
                        LalaCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No previous support chats yet. Choose a topic above and send a message to connect instantly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(tickets, key = { it.id }) { ticket ->
                        val isSolved = ticket.status == "solved"
                        LalaCard(
                            onClick = { onOpenTicket(ticket) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${ticket.ticketNumber} • ${ticket.issueDetail}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isSolved) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        brand.emerald.copy(alpha = 0.16f)
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            ticket.unreadForUser -> "NEW REPLY"
                                            isSolved -> "SOLVED"
                                            else -> "OPEN"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSolved) MaterialTheme.colorScheme.onSurfaceVariant else brand.emerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ticket.lastMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = formatTimestamp(ticket.updatedAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

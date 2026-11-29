package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.LocalLalaBrand

// --- HELP CENTER + CONTACT CUSTOMER SERVICE + MY FEEDBACK + LIVE TICKET CHAT ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpCenterFlowScreen(
    currentUid: String,
    draft: SupportDraft?,
    myTickets: List<SupportTicket>,
    activeTicketMessages: List<SupportMessage>,
    onSaveDraft: (String, String?, String, String?) -> Unit,
    onCreateTicket: (String, String, String, String?, (SupportTicket) -> Unit) -> Unit,
    onOpenTicketChat: (SupportTicket) -> Unit,
    onSendTicketReply: (SupportTicket, String, Boolean) -> Unit,
    onResolveOrRateTicket: (String, String, Int?, String?) -> Unit,
    onBack: () -> Unit
) {
    val brand = LocalLalaBrand.current
    var viewMode by remember { mutableStateOf("home") } // home, contact, feedback, chat
    var activeTicket by remember { mutableStateOf<SupportTicket?>(null) }

    // Home state
    var selectedCategory by remember { mutableStateOf("FAQs") }
    var searchQuery by remember { mutableStateOf("") }
    var expandedFaqId by remember { mutableStateOf<String?>(null) }
    var helpfulVotes by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    BackHandler {
        when (viewMode) {
            "chat" -> viewMode = "feedback"
            "contact", "feedback" -> viewMode = "home"
            else -> onBack()
        }
    }

    when (viewMode) {
        "home" -> {
            val filteredFaqs = remember(selectedCategory, searchQuery) {
                LalaCatalogs.faqs.filter { faq ->
                    (selectedCategory == "FAQs" || faq.category == selectedCategory) &&
                        (searchQuery.isBlank() || faq.question.contains(searchQuery, ignoreCase = true) || faq.answer.contains(searchQuery, ignoreCase = true))
                }
            }
            Scaffold(
                topBar = { LalaTopBar(title = "Help Center • 24h", onBack = onBack) },
                bottomBar = {
                    Surface(tonalElevation = 4.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewMode = "feedback" },
                                modifier = Modifier.weight(1f).testTag("help_my_feedback_button")
                            ) {
                                Text("My Feedback (${myTickets.size})")
                            }
                            LalaGradientButton(
                                text = "Message Feedback",
                                modifier = Modifier.weight(1f),
                                testTagName = "help_contact_service_button",
                                onClick = { viewMode = "contact" }
                            )
                        }
                    }
                }
            ) { padding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search FAQs, livestream, recharge, report...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                    // 2x3 Help Category Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LalaCatalogs.helpCategories.chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { cat ->
                                        val sel = selectedCategory == cat
                                        LalaCard(
                                            modifier = Modifier.weight(1f),
                                            onClick = { selectedCategory = cat },
                                            borderColor = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            contentPadding = PaddingValues(10.dp)
                                        ) {
                                            Text(cat, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Text("Frequently Asked Questions", style = MaterialTheme.typography.titleMedium) }
                    items(filteredFaqs, key = { it.id }) { faq ->
                        val expanded = expandedFaqId == faq.id
                        LalaCard(onClick = { expandedFaqId = if (expanded) null else faq.id }) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(faq.question, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                            }
                            AnimatedVisibility(visible = expanded) {
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    Text(faq.answer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Helpful?", style = MaterialTheme.typography.labelSmall)
                                        FilterChip(
                                            selected = helpfulVotes[faq.id] == true,
                                            onClick = { helpfulVotes = helpfulVotes + (faq.id to true) },
                                            label = { Text("Yes") }
                                        )
                                        FilterChip(
                                            selected = helpfulVotes[faq.id] == false,
                                            onClick = { helpfulVotes = helpfulVotes + (faq.id to false) },
                                            label = { Text("No") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        "contact" -> {
            var category by remember(draft) { mutableStateOf(draft?.category?.takeIf { it.isNotBlank() } ?: "Consult") }
            val detailOptions = LalaCatalogs.supportIssueDetailsByCategory[category] ?: listOf("General Inquiry")
            var issueDetail by remember(category, draft) {
                mutableStateOf(draft?.issueDetail?.takeIf { it in detailOptions } ?: detailOptions.first())
            }
            var description by remember(draft) { mutableStateOf(draft?.description ?: "") }
            var reportedId by remember(draft) { mutableStateOf(draft?.reportedUserId ?: "") }
            var attachmentUri by remember { mutableStateOf<Uri?>(null) }

            val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                attachmentUri = uri
            }

            Scaffold(
                topBar = {
                    LalaTopBar(
                        title = "Contact Customer Service",
                        onBack = { viewMode = "home" },
                        actions = {
                            TextButton(
                                onClick = { onSaveDraft(category, issueDetail, description, reportedId) },
                                modifier = Modifier.testTag("support_save_draft_button")
                            ) {
                                Text("Save Draft")
                            }
                        }
                    )
                }
            ) { padding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Orange Hint Banner
                    item {
                        LalaCard(containerColor = brand.amber.copy(alpha = 0.18f), borderColor = brand.amber) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = brand.amber)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Direct CEO Support Desk Routing: Tickets are reviewed promptly by Lala Live executive support.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    // 4 Categories
                    item {
                        Text("1. Select Category", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Consult", "Report Complaints", "Feedback", "Business Cooperation").forEach { cat ->
                                FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                            }
                        }
                    }
                    // Dynamic Issue Details
                    item {
                        Text("2. Issue Detail", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            detailOptions.forEach { opt ->
                                FilterChip(selected = issueDetail == opt, onClick = { issueDetail = opt }, label = { Text(opt) })
                            }
                        }
                    }
                    if (category == "Report Complaints") {
                        item {
                            OutlinedTextField(
                                value = reportedId,
                                onValueChange = { if (it.length <= 40) reportedId = it },
                                label = { Text("Reported User Lala ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    // Description with 250-char counter
                    item {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { if (it.length <= 250) description = it },
                            label = { Text("Describe your issue (${description.length}/250)") },
                            minLines = 4,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth().testTag("support_description_input")
                        )
                    }
                    // Photo Picker Evidence
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (attachmentUri == null) "Attach Screenshot" else "Change Screenshot")
                            }
                            if (attachmentUri != null) {
                                AsyncImage(
                                    model = attachmentUri,
                                    contentDescription = "Evidence preview",
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                    item {
                        LalaGradientButton(
                            text = "Submit Ticket to CEO Support Desk",
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "support_submit_ticket_button",
                            onClick = {
                                onCreateTicket(category, issueDetail, description, reportedId.takeIf { it.isNotBlank() }) { tkt ->
                                    activeTicket = tkt
                                    onOpenTicketChat(tkt)
                                    viewMode = "chat"
                                }
                            }
                        )
                    }
                }
            }
        }

        "feedback" -> {
            var statusTab by remember { mutableStateOf("pending") } // waiting_user, pending, solved
            val filtered = myTickets.filter { it.status == statusTab }
            Scaffold(
                topBar = { LalaTopBar(title = "My Feedback", onBack = { viewMode = "home" }) }
            ) { padding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                listOf(
                                    "waiting_user" to "Waiting for reply",
                                    "pending" to "Pending",
                                    "solved" to "Solved"
                                )
                            ) { (key, label) ->
                                FilterChip(selected = statusTab == key, onClick = { statusTab = key }, label = { Text(label) })
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            LalaEmptyState(
                                title = "No tickets in this tab",
                                subtitle = "Need assistance? Open Contact Customer Service to message the CEO Support Desk directly.",
                                actionLabel = "New Support Ticket",
                                onAction = { viewMode = "contact" }
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { ticket ->
                            LalaCard(onClick = {
                                activeTicket = ticket
                                onOpenTicketChat(ticket)
                                viewMode = "chat"
                            }) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${ticket.ticketNumber} • ${ticket.category}", style = MaterialTheme.typography.titleSmall)
                                    if (ticket.unreadForUser) Badge { Text("REPLY") }
                                }
                                Text(ticket.issueDetail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(ticket.lastMessage, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                Text(formatTimestamp(ticket.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        "chat" -> {
            val tkt = myTickets.firstOrNull { it.id == activeTicket?.id } ?: activeTicket
            if (tkt == null) {
                viewMode = "feedback"
                return
            }
            TicketChatScreen(
                ticket = tkt,
                messages = activeTicketMessages,
                asCeo = false,
                onSendReply = { text -> onSendTicketReply(tkt, text, false) },
                onMarkSolvedAndRate = { stars, comment -> onResolveOrRateTicket(tkt.id, "solved", stars, comment) },
                onBack = { viewMode = "feedback" }
            )
        }
    }
}

@Composable
fun TicketChatScreen(
    ticket: SupportTicket,
    messages: List<SupportMessage>,
    asCeo: Boolean,
    onSendReply: (String) -> Unit,
    onMarkSolvedAndRate: (Int?, String?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var input by remember { mutableStateOf("") }
    var showRatingDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "${ticket.ticketNumber} (${ticket.status})",
                onBack = onBack,
                actions = {
                    if (ticket.status != "solved") {
                        TextButton(onClick = {
                            if (asCeo) onMarkSolvedAndRate(null, null) else showRatingDialog = true
                        }) {
                            Text(if (asCeo) "Mark Solved" else "Solve & Rate")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            if (asCeo) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(LalaCatalogs.cannedCeoReplies) { quick ->
                        AssistChip(onClick = { input = quick }, label = { Text(quick.take(30) + "...") })
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isStaff = msg.senderType == "ceo_support"
                    val alignRight = (asCeo && isStaff) || (!asCeo && !isStaff)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (alignRight) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isStaff) brand.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = msg.senderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isStaff) brand.gold else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                Text(formatTimestamp(msg.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 1000) input = it },
                    placeholder = { Text(if (asCeo) "Reply as CEO Support Desk..." else "Write a follow-up...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = {
                    if (input.isNotBlank()) {
                        onSendReply(input)
                        input = ""
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send support reply")
                }
            }
        }
    }

    if (showRatingDialog) {
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRatingDialog = false },
            title = { Text("Rate Support Experience") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { stars = s }) {
                                Icon(
                                    imageVector = if (s <= stars) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "$s stars",
                                    tint = brand.gold
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Optional feedback") })
                }
            },
            dismissButton = { TextButton(onClick = { showRatingDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onMarkSolvedAndRate(stars, comment)
                    showRatingDialog = false
                }) { Text("Submit Rating") }
            }
        )
    }
}

// --- CEO ADMIN CONTROL ROOM (Strictly gated to abudulrouf31@gmail.com) ---

@Composable
fun CeoControlRoomScreen(
    tickets: List<SupportTicket>,
    activeTicketMessages: List<SupportMessage>,
    withdrawals: List<WithdrawalRequest>,
    agents: List<AgentProfile>,
    reports: List<SafetyReport>,
    onOpenTicketChat: (SupportTicket) -> Unit,
    onSendTicketReply: (SupportTicket, String, Boolean) -> Unit,
    onResolveTicket: (String) -> Unit,
    onReviewWithdrawal: (String, String) -> Unit,
    onReviewAgent: (String, String) -> Unit,
    onResolveReport: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val brand = LocalLalaBrand.current
    var selectedTab by remember { mutableStateOf("Tickets") }
    var activeChatTicket by remember { mutableStateOf<SupportTicket?>(null) }

    if (activeChatTicket != null) {
        val current = tickets.firstOrNull { it.id == activeChatTicket!!.id } ?: activeChatTicket!!
        TicketChatScreen(
            ticket = current,
            messages = activeTicketMessages,
            asCeo = true,
            onSendReply = { text -> onSendTicketReply(current, text, true) },
            onMarkSolvedAndRate = { _, _ -> onResolveTicket(current.id) },
            onBack = { activeChatTicket = null }
        )
        return
    }

    BackHandler(onBack = onBack)

    Scaffold(topBar = { LalaTopBar(title = "CEO Control Room", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live KPI Summary
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.65f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Executive Operations", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(8.dp))
                        VerifiedOfficialTag("CEO")
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        KpiMetric("Open Tickets", "${tickets.count { it.status != "solved" }}")
                        KpiMetric("Withdrawals", "${withdrawals.count { it.status == "pending" }}")
                        KpiMetric("Agencies", "${agents.size}")
                        KpiMetric("Reports", "${reports.count { it.status == "open" }}")
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Tickets", "Withdrawals", "Agencies", "Reports")) { tab ->
                        FilterChip(selected = selectedTab == tab, onClick = { selectedTab = tab }, label = { Text(tab) })
                    }
                }
            }

            when (selectedTab) {
                "Tickets" -> {
                    if (tickets.isEmpty()) {
                        item { LalaEmptyState(title = "Inbox Clear", subtitle = "All incoming Help Center tickets appear here in real time.") }
                    } else {
                        items(tickets, key = { it.id }) { t ->
                            LalaCard(onClick = {
                                activeChatTicket = t
                                onOpenTicketChat(t)
                            }) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${t.ticketNumber} • ${t.userName}", style = MaterialTheme.typography.titleSmall)
                                    Text(t.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = brand.gold)
                                }
                                Text("${t.category} → ${t.issueDetail}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(t.lastMessage, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                        }
                    }
                }
                "Withdrawals" -> {
                    if (withdrawals.isEmpty()) {
                        item { LalaCard { Text("No withdrawal requests yet.") } }
                    } else {
                        items(withdrawals, key = { it.id }) { wd ->
                            LalaCard {
                                Text("${wd.userName} • ${wd.amountPoints} pts (${wd.payoutMethod})", style = MaterialTheme.typography.titleSmall)
                                Text("Account: ${wd.accountHint} • Status: ${wd.status.uppercase()}", style = MaterialTheme.typography.bodySmall)
                                if (wd.status == "pending") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onReviewWithdrawal(wd.id, "approved") }) { Text("Approve") }
                                        OutlinedButton(onClick = { onReviewWithdrawal(wd.id, "rejected") }) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                }
                "Agencies" -> {
                    if (agents.isEmpty()) {
                        item { LalaCard { Text("No agency applications yet.") } }
                    } else {
                        items(agents, key = { it.id }) { ag ->
                            LalaCard {
                                Text("${ag.agencyName} (${ag.country}) • ${ag.status.uppercase()}", style = MaterialTheme.typography.titleSmall)
                                if (ag.status == "pending") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onReviewAgent(ag.agentUid, "approved") }) { Text("Approve") }
                                        OutlinedButton(onClick = { onReviewAgent(ag.agentUid, "rejected") }) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                }
                "Reports" -> {
                    if (reports.isEmpty()) {
                        item { LalaCard { Text("No open safety reports.") } }
                    } else {
                        items(reports, key = { it.id }) { rep ->
                            LalaCard {
                                Text("[${rep.targetType.uppercase()}] ${rep.reason} • ${rep.status.uppercase()}", style = MaterialTheme.typography.titleSmall)
                                Text("Target: ${rep.targetId}", style = MaterialTheme.typography.bodySmall)
                                if (rep.status == "open") {
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = { onResolveReport(rep.id, "resolved") }) { Text("Mark Resolved") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

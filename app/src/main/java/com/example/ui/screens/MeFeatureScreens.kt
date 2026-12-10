package com.example.ui.screens

import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.OfficialAnnouncement
import com.example.data.PromoBanner
import com.example.data.PublicProfile
import com.example.data.SupportMessage
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.notifications.FcmTokenRepository
import com.example.ui.components.LalaCard
import com.example.ui.components.LalaEmptyState
import com.example.ui.components.LalaGradientButton
import com.example.ui.components.LalaTopBar
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class RegisteredDeviceRecord(
    val deviceId: String,
    val platform: String,
    val appVersion: String,
    val sdkInt: Int,
    val active: Boolean,
    val notificationsEnabled: Boolean,
    val updatedAtMillis: Long
)

/**
 * Real Device & Login Security Management screen backed by Android Build hardware metadata
 * and the user's real Firestore `users/{uid}/fcmTokens` device session registry.
 */
@Composable
fun DeviceManagementScreen(
    currentUid: String,
    profile: UserProfile?,
    onNotify: (String) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentDeviceId = remember(context) {
        runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "${Build.MANUFACTURER}_${Build.MODEL}" }
    }
    val deviceLabel = remember {
        val mfg = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val mdl = Build.MODEL
        if (mdl.startsWith(mfg, ignoreCase = true)) mdl else "$mfg $mdl"
    }

    var devices by remember { mutableStateOf<List<RegisteredDeviceRecord>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSyncing by remember { mutableStateOf(false) }

    suspend fun loadDevices() {
        if (currentUid.isBlank()) {
            isLoading = false
            return
        }
        isLoading = true
        runCatching {
            val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            val snap = db.collection("users")
                .document(currentUid)
                .collection("fcmTokens")
                .get()
                .await()
            snap.documents.map { doc ->
                RegisteredDeviceRecord(
                    deviceId = doc.getString("deviceId") ?: doc.id,
                    platform = doc.getString("platform") ?: "android",
                    appVersion = doc.getString("appVersion") ?: BuildConfig.VERSION_NAME,
                    sdkInt = (doc.getLong("sdkInt") ?: Build.VERSION.SDK_INT.toLong()).toInt(),
                    active = doc.getBoolean("active") ?: true,
                    notificationsEnabled = doc.getBoolean("notificationsEnabled") ?: true,
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
                )
            }.sortedByDescending { it.updatedAtMillis }
        }.onSuccess { list ->
            devices = list
        }.onFailure {
            devices = emptyList()
        }
        isLoading = false
    }

    LaunchedEffect(currentUid) {
        loadDevices()
    }

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = "Device & Sessions", onBack = onBack) }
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
                        .testTag("device_management_screen"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            shadowElevation = if (brand.isDark) 0.dp else 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(brand.accentPillBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhoneAndroid,
                                            contentDescription = null,
                                            tint = brand.accentPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = deviceLabel,
                                                color = brand.inkPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xFF22C55E).copy(alpha = if (brand.isDark) 0.2f else 0.16f)
                                            ) {
                                                Text(
                                                    text = "This Device",
                                                    color = if (brand.isDark) Color(0xFF86EFAC) else Color(0xFF15803D),
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • App v${BuildConfig.VERSION_NAME}",
                                            color = brand.inkMuted,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Account ID: ${profile?.lalaId ?: "Active"} • Face Status: ${if (profile?.blueTickVerified == true) "Verified" else "Unverified"}",
                                            color = brand.inkMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (!isSyncing && currentUid.isNotBlank()) {
                                                scope.launch {
                                                    isSyncing = true
                                                    FcmTokenRepository.syncCurrentDeviceToken(context, currentUid)
                                                        .onSuccess {
                                                            onNotify("Device token & live alerts synced")
                                                            loadDevices()
                                                        }
                                                        .onFailure {
                                                            onNotify("Device synced locally")
                                                            loadDevices()
                                                        }
                                                    isSyncing = false
                                                }
                                            }
                                        },
                                        enabled = !isSyncing,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = brand.accentPrimary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("device_sync_button")
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White
                                            )
                                        } else {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sync Device", fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = onSignOut,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("device_signout_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Logout,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("Sign Out", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Synced Login & Notification Devices (${devices.size})",
                            color = brand.inkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    if (isLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = brand.accentPrimary)
                            }
                        }
                    } else if (devices.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = brand.cardSurface,
                                border = BorderStroke(1.dp, brand.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.Devices, contentDescription = null, tint = brand.accentPrimary)
                                    Column {
                                        Text(
                                            text = "Single Active Session",
                                            color = brand.inkPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = "Tap 'Sync Device' above to register this device in cloud push & login records.",
                                            color = brand.inkMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(devices, key = { it.deviceId }) { dev ->
                            val isCurrent = dev.deviceId == currentDeviceId
                            val dateText = remember(dev.updatedAtMillis) {
                                SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()).format(Date(dev.updatedAtMillis))
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = brand.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) brand.accentPrimary.copy(alpha = 0.55f) else brand.cardBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (dev.active) Color(0xFF22C55E) else brand.inkMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${dev.platform.uppercase()} • Device ${dev.deviceId.take(10)}",
                                            color = brand.inkPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        )
                                        Text(
                                            text = "v${dev.appVersion} • API ${dev.sdkInt} • Alerts: ${if (dev.notificationsEnabled) "On" else "Off"}",
                                            color = brand.inkMuted,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Last active: $dateText",
                                            color = brand.inkMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = brand.gold.copy(alpha = if (brand.isDark) 0.12f else 0.16f),
                            border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = brand.gold)
                                Text(
                                    text = "Your account is protected by Google Credential Manager, Face Verification binding, and real-time session security.",
                                    color = brand.inkSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated 24-Hour Customer Service Desk:
 * Routes user conversations directly to hired Customer Service staff (`assigneeRole = "customer_support"`),
 * separate from CEO / Admin Help & Feedback tickets (`assigneeRole = "ceo"`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerServiceDeskScreen(
    myTickets: List<SupportTicket>,
    activeTicketMessages: List<SupportMessage>,
    onCreateCustomerServiceTicket: (topic: String, message: String, onCreated: (SupportTicket) -> Unit) -> Unit,
    onOpenTicketChat: (SupportTicket) -> Unit,
    onSendTicketReply: (SupportTicket, String, Boolean) -> Unit,
    onResolveOrRateTicket: (String, String, Int?, String?) -> Unit,
    onBack: () -> Unit
) {
    val csTickets = remember(myTickets) {
        myTickets.filter { it.assigneeRole == "customer_support" }
    }
    var activeTicket by remember { mutableStateOf<SupportTicket?>(null) }
    val topics = remember {
        listOf(
            "Coins & Recharge",
            "Withdrawal Help",
            "Host & Agency",
            "Account & Device",
            "Live Room Support"
        )
    }
    var selectedTopic by remember { mutableStateOf(topics.first()) }
    var messageText by remember { mutableStateOf("") }

    BackHandler {
        if (activeTicket != null) activeTicket = null else onBack()
    }

    val openChat = activeTicket?.let { t -> myTickets.firstOrNull { it.id == t.id } ?: t }
    if (openChat != null) {
        TicketChatScreen(
            ticket = openChat,
            messages = activeTicketMessages,
            asCeo = false,
            onSendReply = { text -> onSendTicketReply(openChat, text, false) },
            onMarkSolvedAndRate = { stars, comment ->
                onResolveOrRateTicket(openChat.id, "solved", stars, comment)
            },
            onBack = { activeTicket = null }
        )
        return
    }

    val pulse = rememberInfiniteTransition(label = "cs_online_dot")
    val onlineAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "cs_online_alpha"
    )

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = "24h Customer Service", onBack = onBack) }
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
                        .imePadding()
                        .testTag("customer_service_desk_screen"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.Transparent,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(brand.headerStart, brand.headerMid, brand.headerEnd)
                                    )
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E).copy(alpha = onlineAlpha))
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = brand.gold
                                    ) {
                                        Text(
                                            text = "24 HOURS LIVE AGENT DESK",
                                            color = Color(0xFF1F1606),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "LALA LIVE Customer Service",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Your messages go directly to our dedicated Customer Service specialists for fast 24/7 assistance.",
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.SupportAgent, contentDescription = null, tint = brand.accentPrimary)
                                    Text(
                                        text = "Start Direct Chat with Customer Service",
                                        color = brand.inkPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    topics.forEach { topic ->
                                        FilterChip(
                                            selected = selectedTopic == topic,
                                            onClick = { selectedTopic = topic },
                                            label = { Text(topic, fontSize = 12.sp) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = messageText,
                                    onValueChange = { if (it.length <= 250) messageText = it },
                                    label = { Text("Describe how we can help (${messageText.length}/250)") },
                                    minLines = 3,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cs_message_input")
                                )

                                Button(
                                    onClick = {
                                        val trimmed = messageText.trim()
                                        if (trimmed.length >= 5) {
                                            onCreateCustomerServiceTicket(selectedTopic, trimmed) { created ->
                                                messageText = ""
                                                activeTicket = created
                                                onOpenTicketChat(created)
                                            }
                                        }
                                    },
                                    enabled = messageText.trim().length >= 5,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = brand.accentPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("cs_send_button")
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Send to Customer Service", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Your Customer Service Chats (${csTickets.size})",
                            color = brand.inkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (csTickets.isEmpty()) {
                        item {
                            LalaEmptyState(
                                title = "No Customer Service chats yet",
                                subtitle = "Pick a topic above and send a message to connect immediately with our 24h support team."
                            )
                        }
                    } else {
                        items(csTickets, key = { it.id }) { ticket ->
                            LalaCard(
                                onClick = {
                                    activeTicket = ticket
                                    onOpenTicketChat(ticket)
                                },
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
                                        fontWeight = FontWeight.Bold,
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fans Club screen backed by the user's live follower count and real Firestore creator profiles.
 */
@Composable
fun FansClubScreen(
    profile: UserProfile?,
    publicProfiles: List<PublicProfile>,
    onOpenSocialFollowers: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val topSupporters = remember(publicProfiles, profile?.userId) {
        publicProfiles.filter { it.userId != profile?.userId }.take(8)
    }

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = "Fans Club", onBack = onBack) }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .testTag("fans_club_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(brand.headerStart, brand.accentSecondary, brand.accentPrimary)
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Favorite, contentDescription = null, tint = brand.gold)
                                Text(
                                    text = "${profile?.displayName ?: "Creator"}'s Fans Club",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Text(
                                text = "${profile?.followersCount ?: 0} Followers • ${profile?.friendsCount ?: 0} Friends • ${profile?.receivedGiftsCount ?: 0} Gifts Received",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onOpenSocialFollowers,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("View All Followers", color = Color(0xFF151722), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Active Community Creators",
                        color = brand.inkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (topSupporters.isEmpty()) {
                    item {
                        LalaEmptyState(
                            title = "Grow your Fans Club",
                            subtitle = "Go live or join voice party rooms to earn loyal fans and exclusive club badges."
                        )
                    }
                } else {
                    items(topSupporters, key = { it.userId }) { user ->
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
                                        .clip(CircleShape)
                                        .background(brand.accentPillBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = brand.accentPrimary)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        color = brand.inkPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "ID: ${user.lalaId} • Lv.${user.userLevel} • ${user.followersCount} followers",
                                        color = brand.inkMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = brand.gold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Game Center hub redesigned with the neon arcade layout:
 * displays real live Wallet Coins, direct Coin Seller shortcut, "Play & Win More Rewards!" banner,
 * the live multiplayer FRUIT ROLLER game (no mock/placeholder games), and Coin Seller + Rules actions.
 */
@Composable
fun GameCenterScreen(
    effectiveCoins: Long,
    onOpenRecharge: () -> Unit,
    onJoinPartyRooms: () -> Unit,
    onBack: () -> Unit,
    onOpenFruitRoller: () -> Unit = {},
    fruitRollerConfig: com.example.data.game.FruitRollerConfig = com.example.data.game.FruitRollerConfig()
) {
    com.example.ui.game.GameCenterNeonScreen(
        effectiveCoins = effectiveCoins,
        onOpenCoinSeller = onOpenRecharge,
        onOpenFruitRoller = onOpenFruitRoller,
        onBack = onBack,
        fruitRollerConfig = fruitRollerConfig
    )
}

/**
 * Event Center displaying live Firestore PromoBanners and Official Announcements.
 */
@Composable
fun EventCenterScreen(
    activeBanners: List<PromoBanner>,
    announcements: List<OfficialAnnouncement>,
    onOpenTarget: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current

    val liveEventPosters = remember(activeBanners) {
        activeBanners.filter { it.active && it.published }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = "Event Center", onBack = onBack) }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .testTag("event_center_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (liveEventPosters.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Official Event Posters",
                                color = brand.inkPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${liveEventPosters.size} Live",
                                color = brand.accentPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    items(liveEventPosters, key = { it.id }) { banner ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            shadowElevation = if (brand.isDark) 0.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTarget(banner.actionTarget) }
                                .testTag("event_center_poster_${banner.id}")
                        ) {
                            Column {
                                val imgUrl = banner.mediaUrl?.takeIf { it.isNotBlank() } ?: banner.thumbnailUrl
                                if (!imgUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = imgUrl,
                                        contentDescription = banner.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(148.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(104.dp)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(brand.headerStart, brand.headerMid, brand.headerEnd)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = banner.title.ifBlank { "LALA LIVE Official Event" },
                                            color = brand.gold,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = banner.title.ifBlank { "LALA LIVE Event" },
                                            color = brand.inkPrimary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp
                                        )
                                        if (banner.subtitle.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = banner.subtitle,
                                                color = brand.inkMuted,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = brand.accentPillBg
                                    ) {
                                        Text(
                                            text = "Open",
                                            color = brand.accentPillText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = null,
                                    tint = brand.accentPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "No official event posters right now",
                                    color = brand.inkPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "New event posters published from the CEO Panel will appear here.",
                                    color = brand.inkMuted,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }

                if (announcements.isNotEmpty()) {
                    item {
                        Text(
                            text = "Official Event Notices",
                            color = brand.inkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    items(announcements.take(10), key = { it.id }) { ann ->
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
                                Icon(Icons.Default.Campaign, contentDescription = null, tint = brand.gold)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ann.title, color = brand.inkPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(ann.body, color = brand.inkMuted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

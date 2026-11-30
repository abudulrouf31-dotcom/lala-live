package com.example.ui.screens

import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AppNotification
import com.example.data.Conversation
import com.example.data.OfficialAnnouncement
import com.example.data.PublicProfile
import com.example.ui.components.LalaAsyncImage
import com.example.ui.components.LalaAvatarBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LalaLiveTheme
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val FeedCanvasBg = Color(0xFFF6F7FB)
private val InkPrimary = Color(0xFF161922)
private val InkSecondary = Color(0xFF7B8190)
private val InkMuted = Color(0xFF9EA4B3)
private val UnreadPinkBg = Color(0xFFFFEBF0)
private val UnreadPinkText = Color(0xFFF04E78)
private val DetailsLinkBlue = Color(0xFF5668DC)
private val SoftInputBg = Color(0xFFF3F5FA)

internal fun pureNumericUserId(raw: String?): String {
    val digits = raw.orEmpty().replace(Regex("[^0-9]"), "")
    return digits.ifBlank { raw.orEmpty().trim() }
}

internal fun formatClockTime(ts: com.google.firebase.Timestamp?): String {
    if (ts == null) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(ts.toDate())
}

@Composable
private fun CompactLightTopBar(
    title: String,
    backTag: String,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Surface(color = Color.White, shadowElevation = 0.5.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(backTag)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = InkPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp),
                    horizontalArrangement = Arrangement.End,
                    content = trailing
                )
            }
            HorizontalDivider(color = Color(0xFFF0F2F7), thickness = 0.8.dp)
        }
    }
}

@Composable
internal fun AnnouncementBannerArt(
    announcement: OfficialAnnouncement,
    modifier: Modifier = Modifier
) {
    val img = announcement.imageUrl?.trim().orEmpty()
    val decodedBitmap: ImageBitmap? by produceState<ImageBitmap?>(initialValue = null, key1 = img) {
        value = if (img.startsWith("data:image")) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val base64Part = img.substringAfter("base64,", "")
                    if (base64Part.isBlank()) null
                    else {
                        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                        com.example.core.SafeBitmapLoader
                            .decodeSoftwareBitmapFromBytes(bytes, maxEdgePx = 760)
                            ?.asImageBitmap()
                    }
                }.getOrNull()
            }
        } else null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(10.dp))
    ) {
        val bannerBitmap = decodedBitmap
        when {
            bannerBitmap != null -> {
                Image(
                    bitmap = bannerBitmap,
                    contentDescription = announcement.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            img.isNotBlank() -> {
                LalaAsyncImage(
                    model = img,
                    contentDescription = announcement.title,
                    contentScale = ContentScale.Crop,
                    allowRetryOnError = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            announcement.themeKey == "surprise_shop" -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF181520), Color(0xFF332613), Color(0xFF15131A))
                            )
                        )
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFFD166).copy(alpha = 0.2f),
                            border = BorderStroke(1.2.dp, Color(0xFFFFD166))
                        ) {
                            Icon(
                                Icons.Rounded.WorkspacePremium,
                                contentDescription = null,
                                tint = Color(0xFFFFD166),
                                modifier = Modifier.padding(8.dp).size(24.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = announcement.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Rare gifts, ready for you anytime",
                            color = Color(0xFFFFDF8E),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            announcement.themeKey == "vip_festival" -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF4A1D96), Color(0xFF7C3AED), Color(0xFFEC4899))
                            )
                        )
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFFDE047),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = announcement.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Lala Live Exclusive Official Event",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFFFF8A3D), Color(0xFFD62F24), Color(0xFF6B0F1A))
                            )
                        )
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = Color(0xFFFFE082), modifier = Modifier.size(18.dp))
                            Text(
                                text = "LALA LIVE OFFICIAL",
                                color = Color(0xFFFFF3C4),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Icon(Icons.Rounded.Celebration, contentDescription = null, tint = Color(0xFFFFE082), modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = announcement.title,
                            color = Color(0xFFFFF7D6),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OfficialAnnouncementFeedScreen(
    announcements: List<OfficialAnnouncement>,
    readAnnouncementIds: Set<String>,
    onMarkRead: (Set<String>) -> Unit,
    onActionTarget: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var detailAnnouncement by remember { mutableStateOf<OfficialAnnouncement?>(null) }

    val initiallyUnread = remember {
        announcements.filter { it.id !in readAnnouncementIds }.map { it.id }.toSet()
    }
    DisposableEffect(announcements) {
        onDispose {
            val allIds = announcements.map { it.id }.filter { it.isNotBlank() }.toSet()
            if (allIds.isNotEmpty()) onMarkRead(allIds)
        }
    }

    LalaLiveTheme(darkTheme = false) {
        Scaffold(
            containerColor = FeedCanvasBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                CompactLightTopBar(
                    title = "Official Announcement",
                    backTag = "official_ann_back",
                    onBack = onBack
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(announcements, key = { it.id }) { ann ->
                    val isUnread = ann.id in initiallyUnread && ann.id !in readAnnouncementIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 0.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("official_ann_card_${ann.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = ann.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = InkPrimary,
                                lineHeight = 19.sp
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = ann.dateLabel.ifBlank { formatTimestamp(ann.createdAt) },
                                    fontSize = 11.5.sp,
                                    color = InkMuted
                                )
                                if (isUnread) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = UnreadPinkBg
                                    ) {
                                        Text(
                                            text = "Unread",
                                            color = UnreadPinkText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            AnnouncementBannerArt(announcement = ann)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = ann.body,
                                fontSize = 12.8.sp,
                                color = Color(0xFF2B303C),
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = Color(0xFFF3F4F8), thickness = 0.8.dp)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onMarkRead(setOf(ann.id))
                                        val target = ann.actionTarget.orEmpty()
                                        if (target.isNotBlank() && target != "detail") {
                                            onActionTarget(target)
                                        } else {
                                            detailAnnouncement = ann
                                        }
                                    }
                                    .padding(vertical = 2.dp)
                                    .testTag("official_ann_details_${ann.id}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ann.actionLabel?.ifBlank { "Check for Details" } ?: "Check for Details",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = DetailsLinkBlue
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open details",
                                    tint = InkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        detailAnnouncement?.let { ann ->
            AlertDialog(
                onDismissRequest = { detailAnnouncement = null },
                containerColor = Color.White,
                title = { Text(ann.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(ann.dateLabel, fontSize = 11.5.sp, color = InkMuted)
                        AnnouncementBannerArt(announcement = ann)
                        Text(ann.body, fontSize = 13.sp, color = InkPrimary, lineHeight = 18.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { detailAnnouncement = null }) {
                        Text("Close", color = DetailsLinkBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            )
        }
    }
}

@Composable
fun AccountSecurityCenterScreen(
    securityNotifications: List<AppNotification>,
    onMarkNotificationRead: (String) -> Unit,
    onContactSupport: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val currentUser = remember { FirebaseAuth.getInstance().currentUser }
    val currentEmail = currentUser?.email?.takeIf { it.isNotBlank() } ?: "Verified Google Account"
    val currentDevice = remember {
        val m = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty().trim()
        if (model.startsWith(m, ignoreCase = true)) model else "$m $model".trim().ifBlank { "Android Device" }
    }
    val currentOs = remember { "Android ${Build.VERSION.RELEASE.orEmpty().ifBlank { "14" }}" }
    val nowFormatted = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()) }

    DisposableEffect(securityNotifications) {
        onDispose {
            securityNotifications.filter { !it.read }.forEach { onMarkNotificationRead(it.id) }
        }
    }

    LalaLiveTheme(darkTheme = false) {
        Scaffold(
            containerColor = FeedCanvasBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                CompactLightTopBar(
                    title = "Account Security Center",
                    backTag = "security_center_back",
                    onBack = onBack
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFA5C5C)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Current Active Device",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "$currentDevice • $currentOs",
                                        fontSize = 12.sp,
                                        color = InkSecondary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFE7F9EF)
                                ) {
                                    Text(
                                        text = "Active",
                                        color = Color(0xFF159A57),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = Color(0xFFF1F2F6))
                            SecurityKeyValueRow(label = "Signed-in Gmail", value = currentEmail)
                            SecurityKeyValueRow(label = "Device Model", value = "$currentDevice ($currentOs)")
                            SecurityKeyValueRow(label = "Session Checked", value = nowFormatted)
                        }
                    }
                }

                item {
                    Text(
                        text = "Recent Login Activity (${securityNotifications.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                if (securityNotifications.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFFFA5C5C), modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("Your account is protected", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                                Text(
                                    "Every login device, Gmail account, date, and time appears here automatically.",
                                    fontSize = 12.sp,
                                    color = InkSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(securityNotifications, key = { it.id }) { notif ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!notif.read) onMarkNotificationRead(notif.id) }
                                .testTag("security_notif_${notif.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = notif.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = InkPrimary
                                        )
                                        Surface(shape = RoundedCornerShape(7.dp), color = Color(0xFFECEEFF)) {
                                            Text(
                                                text = "Official",
                                                color = Color(0xFF6B75D6),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    if (!notif.read) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = UnreadPinkBg) {
                                            Text(
                                                text = "Unread",
                                                color = UnreadPinkText,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = formatTimestamp(notif.createdAt),
                                    fontSize = 11.sp,
                                    color = InkMuted
                                )
                                Text(
                                    text = notif.body,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF2B303C),
                                    lineHeight = 18.sp
                                )
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onContactSupport)
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Not you? Report to Support",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = DetailsLinkBlue
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = InkPrimary,
                                        modifier = Modifier.size(17.dp)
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

@Composable
private fun SecurityKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, color = InkSecondary)
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

@Composable
fun MessageUserSearchScreen(
    currentUid: String,
    allPublicProfiles: List<PublicProfile>,
    conversations: List<Conversation>,
    onStartChatWithUser: (PublicProfile) -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var query by remember { mutableStateOf("") }

    val cleanQuery = query.trim()
    val numericQuery = cleanQuery.replace(Regex("[^0-9]"), "")

    val matchedUsers = remember(allPublicProfiles, cleanQuery, numericQuery, currentUid) {
        allPublicProfiles
            .filter { it.userId != currentUid }
            .filter { user ->
                if (cleanQuery.isBlank()) true
                else {
                    val pureId = pureNumericUserId(user.lalaId)
                    user.displayName.contains(cleanQuery, ignoreCase = true) ||
                        user.lalaId.contains(cleanQuery, ignoreCase = true) ||
                        (numericQuery.isNotBlank() && pureId.contains(numericQuery))
                }
            }
            .sortedByDescending { it.online }
    }

    val matchedConversations = remember(conversations, cleanQuery, numericQuery) {
        if (cleanQuery.isBlank()) emptyList()
        else conversations.filter { conv ->
            conv.peerName.contains(cleanQuery, ignoreCase = true) ||
                conv.lastMessage.contains(cleanQuery, ignoreCase = true) ||
                (numericQuery.isNotBlank() && pureNumericUserId(conv.peerLalaId).contains(numericQuery))
        }
    }

    LalaLiveTheme(darkTheme = false) {
        Scaffold(
            containerColor = Color.White,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search User ID or Name...", fontSize = 13.sp, color = InkMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = InkSecondary, modifier = Modifier.size(17.dp))
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.5.sp, color = InkPrimary),
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SoftInputBg,
                            unfocusedContainerColor = SoftInputBg,
                            focusedBorderColor = DetailsLinkBlue,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = InkPrimary,
                            unfocusedTextColor = InkPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_user_search_input")
                    )
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("message_search_cancel")
                    ) {
                        Text("Cancel", color = InkPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (matchedConversations.isNotEmpty()) {
                    item {
                        Text("Chats", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary)
                    }
                    items(matchedConversations, key = { "conv_${it.id}" }) { conv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenConversation(conv) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LalaAvatarBadge(name = conv.peerName, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(conv.peerName, fontWeight = FontWeight.SemiBold, fontSize = 13.8.sp, color = InkPrimary)
                                Text(conv.lastMessage, fontSize = 12.sp, color = InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                item {
                    Text(
                        text = if (cleanQuery.isBlank()) "All Registered Users (${matchedUsers.size})"
                        else "Users Matching \"$cleanQuery\" (${matchedUsers.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkSecondary
                    )
                }

                if (matchedUsers.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FeedCanvasBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.PersonSearch, contentDescription = null, tint = InkMuted, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("No users found", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
                                Text(
                                    "Try entering a user's numeric Lala ID (e.g., 5751172) or display name.",
                                    fontSize = 12.sp,
                                    color = InkSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(matchedUsers, key = { it.userId }) { user ->
                        val pureId = pureNumericUserId(user.lalaId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(FeedCanvasBg.copy(alpha = 0.65f))
                                .clickable { onStartChatWithUser(user) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("search_user_row_$pureId"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box {
                                if (!user.avatarUri.isNullOrBlank()) {
                                    LalaAsyncImage(
                                        model = user.avatarUri,
                                        contentDescription = user.displayName,
                                        contentScale = ContentScale.Crop,
                                        allowRetryOnError = false,
                                        fallbackContent = {
                                            LalaAvatarBadge(name = user.displayName, size = 40.dp)
                                        },
                                        modifier = Modifier.size(40.dp).clip(CircleShape)
                                    )
                                } else {
                                    LalaAvatarBadge(name = user.displayName, size = 40.dp)
                                }
                                if (user.online) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    fontSize = 13.8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "ID $pureId • ${user.countryName}",
                                    fontSize = 11.5.sp,
                                    color = InkSecondary,
                                    maxLines = 1
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = DetailsLinkBlue,
                                modifier = Modifier.clickable { onStartChatWithUser(user) }
                            ) {
                                Text(
                                    text = "Message",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateGroupChatScreen(
    currentUid: String,
    allPublicProfiles: List<PublicProfile>,
    onCreateGroup: (String, List<PublicProfile>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var groupName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf<Set<String>>(emptySet()) }

    val availableUsers = remember(allPublicProfiles, searchQuery, currentUid) {
        val q = searchQuery.trim()
        val numQ = q.replace(Regex("[^0-9]"), "")
        allPublicProfiles
            .filter { it.userId != currentUid }
            .filter { u ->
                q.isBlank() || u.displayName.contains(q, ignoreCase = true) ||
                    (numQ.isNotBlank() && pureNumericUserId(u.lalaId).contains(numQ))
            }
    }
    val selectedMembers = remember(allPublicProfiles, selectedUids) {
        allPublicProfiles.filter { it.userId in selectedUids }
    }

    LalaLiveTheme(darkTheme = false) {
        Scaffold(
            containerColor = Color.White,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                CompactLightTopBar(
                    title = "Create Group",
                    backTag = "create_group_back",
                    onBack = onBack,
                    trailing = {
                        TextButton(
                            enabled = selectedMembers.isNotEmpty(),
                            onClick = { onCreateGroup(groupName, selectedMembers) },
                            modifier = Modifier.testTag("create_group_confirm")
                        ) {
                            Text(
                                text = "Create (${selectedMembers.size})",
                                fontSize = 13.sp,
                                color = if (selectedMembers.isNotEmpty()) DetailsLinkBlue else InkMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (it.length <= 50) groupName = it },
                    label = { Text("Group Name", fontSize = 12.5.sp) },
                    placeholder = { Text("e.g., Lala VIP Squad", fontSize = 13.sp, color = InkMuted) },
                    leadingIcon = { Icon(Icons.Outlined.Group, contentDescription = null, tint = DetailsLinkBlue, modifier = Modifier.size(19.dp)) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.5.sp, color = InkPrimary),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SoftInputBg,
                        unfocusedContainerColor = SoftInputBg,
                        focusedBorderColor = DetailsLinkBlue,
                        unfocusedBorderColor = Color(0xFFE6E9F2),
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("create_group_name_input")
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search users by ID or name...", fontSize = 13.sp, color = InkMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(19.dp)) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.5.sp, color = InkPrimary),
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SoftInputBg,
                        unfocusedContainerColor = SoftInputBg,
                        focusedBorderColor = DetailsLinkBlue,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedMembers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(selectedMembers, key = { it.userId }) { m ->
                            InputChip(
                                selected = true,
                                onClick = { selectedUids = selectedUids - m.userId },
                                label = { Text(m.displayName, fontSize = 12.sp, maxLines = 1) },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = Color(0xFFEDEFFF),
                                    selectedLabelColor = DetailsLinkBlue,
                                    selectedTrailingIconColor = DetailsLinkBlue
                                )
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    if (availableUsers.isEmpty()) {
                        item {
                            Text(
                                text = "No registered users found yet. Invite friends to sign in to Lala Live!",
                                fontSize = 12.5.sp,
                                color = InkSecondary,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(availableUsers, key = { it.userId }) { user ->
                            val checked = user.userId in selectedUids
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedUids = if (checked) selectedUids - user.userId else selectedUids + user.userId
                                    }
                                    .padding(vertical = 6.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedUids = if (it) selectedUids + user.userId else selectedUids - user.userId
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = DetailsLinkBlue,
                                        uncheckedColor = Color(0xFFB4B9C8),
                                        checkmarkColor = Color.White
                                    )
                                )
                                LalaAvatarBadge(name = user.displayName, size = 38.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = InkPrimary)
                                    Text("ID ${pureNumericUserId(user.lalaId)}", fontSize = 11.5.sp, color = InkSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageNotificationsSheet(
    notificationsEnabled: Boolean,
    unreadCount: Int,
    onToggleNotifications: (Boolean) -> Unit,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    LalaLiveTheme(darkTheme = false) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "New Message Notifications",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Receive Message Alerts", fontWeight = FontWeight.SemiBold, fontSize = 13.8.sp, color = InkPrimary)
                        Text(
                            "Get real-time alerts for direct chats, Official Announcements, and Account Security logins.",
                            fontSize = 11.8.sp,
                            color = InkSecondary
                        )
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = onToggleNotifications,
                        modifier = Modifier.testTag("toggle_new_msg_notifs")
                    )
                }
                if (unreadCount > 0) {
                    OutlinedButton(
                        onClick = {
                            onMarkAllRead()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Mark $unreadCount Unread as Read", color = DetailsLinkBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

package com.example.ui.enterprise

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.data.media.MigrationProgress
import com.example.ui.components.LalaAsyncImage
import com.example.ui.components.LalaCard
import com.example.ui.components.LegalPolicyReaderScreen
import com.example.ui.components.LegalPolicySection
import com.example.ui.components.VerifiedOfficialTag
import com.example.ui.theme.LocalLalaBrand

// --- 1. LIVE ROOM MANAGEMENT & LIVE BOOST ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseLiveRoomsScreen(
    rooms: List<LiveRoom>,
    canModerateRooms: Boolean,
    canBoostRooms: Boolean,
    onModerateRoom: (LiveRoom, String, String, Boolean) -> Unit,
    onBoostRoom: (LiveRoom, Boolean, Boolean, Int, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var search by remember { mutableStateOf("") }
    var selectedRoom by remember { mutableStateOf<LiveRoom?>(null) }

    val filtered = remember(rooms, search) {
        rooms.filter { r ->
            search.isBlank() ||
                r.title.contains(search, ignoreCase = true) ||
                r.hostName.contains(search, ignoreCase = true) ||
                r.hostLalaId.contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Live Room Control (${filtered.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("live_rooms_admin_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search room title, host name, or host ID") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(filtered, key = { it.id }) { room ->
                LalaCard(modifier = Modifier.fillMaxWidth(), onClick = { selectedRoom = room }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(room.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (room.boosted) VerifiedOfficialTag("BOOST x${room.boostMultiplier}")
                                if (room.featured) VerifiedOfficialTag("FEATURED")
                            }
                            Text("Host: ${room.hostName} (ID ${room.hostLalaId}) • Viewers: ${room.viewerCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!room.bannerText.isNullOrBlank()) {
                                Text("Banner: ${room.bannerText}", style = MaterialTheme.typography.labelSmall, color = brand.gold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when (room.status) {
                                "live" -> brand.emerald.copy(alpha = 0.18f)
                                "suspended" -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(room.status.uppercase(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }
    }

    selectedRoom?.let { room ->
        var status by remember(room.id) { mutableStateOf(room.status) }
        var bannerText by remember(room.id) { mutableStateOf(room.bannerText ?: "") }
        var locked by remember(room.id) { mutableStateOf(room.moderationLocked) }
        var boosted by remember(room.id) { mutableStateOf(room.boosted) }
        var featured by remember(room.id) { mutableStateOf(room.featured) }
        var multiplier by remember(room.id) { mutableStateOf(room.boostMultiplier.toString()) }

        AlertDialog(
            onDismissRequest = { selectedRoom = null },
            title = { Text("Control: ${room.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bannerText, onValueChange = { bannerText = it }, label = { Text("In-Room Promo Banner") }, singleLine = true)
                    if (canModerateRooms) {
                        Text("Broadcast Status", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("live", "ended", "suspended").forEach { st ->
                                FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.uppercase()) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Moderation Lock (Mute New Chat)")
                            Switch(checked = locked, onCheckedChange = { locked = it })
                        }
                        Button(
                            onClick = {
                                onModerateRoom(room, status, bannerText, locked)
                                selectedRoom = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Apply Room Moderation") }
                    }
                    if (canBoostRooms) {
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Boost Live Room")
                            Switch(checked = boosted, onCheckedChange = { boosted = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Feature on Explore Home")
                            Switch(checked = featured, onCheckedChange = { featured = it })
                        }
                        OutlinedTextField(
                            value = multiplier,
                            onValueChange = { multiplier = it.filter(Char::isDigit) },
                            label = { Text("Boost Multiplier (1–20)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        FilledTonalButton(
                            onClick = {
                                onBoostRoom(room, boosted, featured, multiplier.toIntOrNull() ?: 2, bannerText)
                                selectedRoom = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Live Boost") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedRoom = null }) { Text("Close") } }
        )
    }
}

// --- 2. BANNER CAMPAIGN MANAGEMENT ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseBannersScreen(
    banners: List<PromoBanner>,
    uploadState: com.example.data.media.MediaUploadState = com.example.data.media.MediaUploadState.Idle,
    onDismissUploadState: () -> Unit = {},
    onCreateBanner: (
        title: String,
        subtitle: String,
        placement: String,
        actionTarget: String,
        startDate: String,
        endDate: String,
        mediaType: String,
        mediaUrl: String?,
        autoPlay: Boolean,
        promoCategory: String,
        pickedImageUri: Uri?,
        description: String,
        placements: List<String>,
        priority: Int,
        published: Boolean,
        targetAudience: String,
        thumbnailUrl: String?
    ) -> Unit,
    onUpdateBanner: (
        banner: PromoBanner,
        title: String,
        subtitle: String,
        description: String,
        placement: String,
        placements: List<String>,
        actionTarget: String,
        startDate: String,
        endDate: String,
        mediaType: String,
        mediaUrl: String?,
        thumbnailUrl: String?,
        autoPlay: Boolean,
        priority: Int,
        published: Boolean,
        active: Boolean,
        targetAudience: String,
        pickedMediaUri: Uri?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onToggleBanner: (PromoBanner, Boolean) -> Unit,
    onTogglePublished: (PromoBanner, Boolean) -> Unit = { _, _ -> },
    onReorderPriority: (PromoBanner, Int) -> Unit = { _, _ -> },
    onDeleteBanner: (PromoBanner) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var showCreate by remember { mutableStateOf(false) }
    var editingBanner by remember { mutableStateOf<PromoBanner?>(null) }
    var pendingDeleteBanner by remember { mutableStateOf<PromoBanner?>(null) }

    val sortedBanners = remember(banners) {
        banners.sortedWith(
            compareByDescending<PromoBanner> { it.priority }
                .thenByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        )
    }
    val nowMs = remember(banners) { System.currentTimeMillis() }
    val liveCount = remember(sortedBanners, nowMs) {
        sortedBanners.count { com.example.data.banner.BannerDeliveryEngine.computeLifecycleStatus(it, nowMs) == "LIVE" }
    }
    val scheduledOrDraftCount = remember(sortedBanners, nowMs) {
        sortedBanners.count {
            val st = com.example.data.banner.BannerDeliveryEngine.computeLifecycleStatus(it, nowMs)
            st == "SCHEDULED" || st == "DRAFT"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Global Banner Studio (${sortedBanners.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("banners_admin_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showCreate = true },
                        modifier = Modifier.padding(end = 8.dp).testTag("create_banner_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Banner")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uploadState !is com.example.data.media.MediaUploadState.Idle) {
                item {
                    com.example.ui.components.MediaUploadStatusBanner(
                        state = uploadState,
                        onDismiss = onDismissUploadState
                    )
                }
            }

            // Summary KPI Row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("Live Now", "$liveCount", Color(0xFF16A34A)),
                        Triple("Draft / Sched", "$scheduledOrDraftCount", Color(0xFFD97706)),
                        Triple("Total", "${sortedBanners.size}", brand.gold)
                    ).forEach { (lbl, count, accent) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(count, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = accent)
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (sortedBanners.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No Global Banners Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Tap New Banner to upload an image or video banner. Banners set to 'All Screens (Global)' publish immediately to Home/Explore, Party, and Moments for all users.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(sortedBanners, key = { it.id }) { b ->
                val status = com.example.data.banner.BannerDeliveryEngine.computeLifecycleStatus(b, nowMs)
                val statusColor = when (status) {
                    "LIVE" -> Color(0xFF16A34A)
                    "SCHEDULED" -> Color(0xFF2563EB)
                    "DRAFT" -> Color(0xFF9333EA)
                    "EXPIRED" -> Color(0xFFDC2626)
                    else -> Color(0xFFD97706)
                }
                val placementSummary = remember(b.placement, b.placements) {
                    val keys = (listOf(b.placement) + b.placements).filter { it.isNotBlank() }.distinct()
                    if ("all" in keys) "All Screens (Global)"
                    else keys.joinToString(" • ") { k ->
                        EnterpriseCatalogs.bannerPlacements.firstOrNull { it.first == k }?.second ?: k
                    }
                }
                val audienceLabel = EnterpriseCatalogs.bannerAudiences.firstOrNull { it.first == b.targetAudience }?.second ?: "All Users"

                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Clean Banner Preview
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1B1230))
                        ) {
                            val previewUrl = if (b.mediaType == "video") b.thumbnailUrl else b.mediaUrl
                            if (!previewUrl.isNullOrBlank()) {
                                LalaAsyncImage(
                                    model = previewUrl,
                                    contentDescription = b.title,
                                    contentScale = ContentScale.Crop,
                                    allowRetryOnError = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier.align(Alignment.CenterStart).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(b.title.ifBlank { "Banner" }, color = Color.White, fontWeight = FontWeight.Bold)
                                    if (b.description.isNotBlank() || b.subtitle.isNotBlank()) {
                                        Text(
                                            b.description.ifBlank { b.subtitle },
                                            color = Color.White.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusColor,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                            ) {
                                Text(
                                    text = status,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                            ) {
                                Text(
                                    text = "${if (b.mediaType == "video") "VIDEO" else "IMAGE"} • P${b.priority}",
                                    color = Color(0xFFF5C451),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(b.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (b.description.isNotBlank() || b.subtitle.isNotBlank()) {
                                    Text(
                                        b.description.ifBlank { b.subtitle },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text("Screens: $placementSummary", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                Text("Audience: $audienceLabel • Target: ${b.actionTarget}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "Schedule: ${b.startDate.ifBlank { "Now" }} → ${b.endDate.ifBlank { "No Expiry" }} • Views: ${b.impressions} • Clicks: ${b.clicks}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = brand.gold,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Action Controls: Priority Up/Down, Publish/Draft, Active Switch, Edit, Delete
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onReorderPriority(b, +10) },
                                    modifier = Modifier.size(36.dp).testTag("banner_priority_up_${b.id}")
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Increase priority", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onReorderPriority(b, -10) },
                                    modifier = Modifier.size(36.dp).testTag("banner_priority_down_${b.id}")
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Decrease priority", modifier = Modifier.size(18.dp))
                                }
                                FilterChip(
                                    selected = b.published,
                                    onClick = { onTogglePublished(b, !b.published) },
                                    label = { Text(if (b.published) "Published" else "Draft", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Switch(checked = b.active, onCheckedChange = { onToggleBanner(b, it) })
                                IconButton(
                                    onClick = { editingBanner = b },
                                    modifier = Modifier.testTag("banner_edit_${b.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit banner")
                                }
                                IconButton(
                                    onClick = { pendingDeleteBanner = b },
                                    modifier = Modifier.testTag("banner_delete_${b.id}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete banner", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        BannerEditorDialog(
            initial = null,
            onDismiss = { showCreate = false },
            onSave = { form ->
                onCreateBanner(
                    form.title, form.subtitle, form.primaryPlacement, form.actionTarget,
                    form.startDate, form.endDate, form.mediaType, form.mediaUrl,
                    form.autoPlay, "banner", form.pickedMediaUri, form.description,
                    form.placements, form.priority, form.published, form.targetAudience,
                    form.thumbnailUrl
                )
                showCreate = false
            }
        )
    }

    editingBanner?.let { target ->
        BannerEditorDialog(
            initial = target,
            onDismiss = { editingBanner = null },
            onSave = { form ->
                onUpdateBanner(
                    target, form.title, form.subtitle, form.description, form.primaryPlacement,
                    form.placements, form.actionTarget, form.startDate, form.endDate,
                    form.mediaType, form.mediaUrl, form.thumbnailUrl, form.autoPlay,
                    form.priority, form.published, form.active, form.targetAudience,
                    form.pickedMediaUri
                )
                editingBanner = null
            }
        )
    }

    pendingDeleteBanner?.let { toDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteBanner = null },
            title = { Text("Delete Banner?") },
            text = { Text("Permanently remove '${toDelete.title}' from all user screens immediately?") },
            dismissButton = { TextButton(onClick = { pendingDeleteBanner = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteBanner(toDelete)
                        pendingDeleteBanner = null
                    },
                    modifier = Modifier.testTag("confirm_delete_banner_btn")
                ) { Text("Delete") }
            }
        )
    }
}

private data class BannerEditorFormState(
    val title: String,
    val subtitle: String,
    val description: String,
    val primaryPlacement: String,
    val placements: List<String>,
    val actionTarget: String,
    val startDate: String,
    val endDate: String,
    val mediaType: String,
    val mediaUrl: String?,
    val thumbnailUrl: String?,
    val autoPlay: Boolean,
    val priority: Int,
    val published: Boolean,
    val active: Boolean,
    val targetAudience: String,
    val pickedMediaUri: Uri?
)

@Composable
private fun BannerEditorDialog(
    initial: PromoBanner?,
    onDismiss: () -> Unit,
    onSave: (BannerEditorFormState) -> Unit
) {
    val isEdit = initial != null
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var description by remember { mutableStateOf(initial?.description?.ifBlank { initial.subtitle } ?: "") }
    val initialPlacements = remember(initial) {
        if (initial == null) setOf("all")
        else (listOf(initial.placement) + initial.placements).filter { it.isNotBlank() }.toSet().ifEmpty { setOf("all") }
    }
    var selectedPlacements by remember { mutableStateOf(initialPlacements) }
    var targetAudience by remember { mutableStateOf(initial?.targetAudience?.ifBlank { "all" } ?: "all") }
    var actionTarget by remember { mutableStateOf(initial?.actionTarget?.ifBlank { "ranking" } ?: "ranking") }
    var startDate by remember { mutableStateOf(initial?.startDate ?: "2026-01-01") }
    var endDate by remember { mutableStateOf(initial?.endDate ?: "2027-12-31") }
    var mediaType by remember { mutableStateOf(initial?.mediaType?.ifBlank { "image" } ?: "image") }
    var mediaUrl by remember { mutableStateOf(initial?.mediaUrl ?: "") }
    var thumbnailUrl by remember { mutableStateOf(initial?.thumbnailUrl ?: "") }
    var pickedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var priorityText by remember { mutableStateOf((initial?.priority ?: 80).toString()) }
    var published by remember { mutableStateOf(initial?.published ?: true) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var autoPlay by remember { mutableStateOf(initial?.autoPlay ?: true) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaType = "image"
        }
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaType = "video"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit Global Banner" else "Create & Publish Banner") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 490.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live User-Facing Preview Card
                item {
                    Text("Live Preview (How users will see it):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF231347))
                    ) {
                        val previewModel: Any? = when {
                            pickedMediaUri != null && mediaType == "image" -> pickedMediaUri
                            mediaType == "image" && mediaUrl.isNotBlank() -> mediaUrl
                            mediaType == "video" && thumbnailUrl.isNotBlank() -> thumbnailUrl
                            else -> null
                        }
                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = "Banner live preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                modifier = Modifier.align(Alignment.CenterStart).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    title.ifBlank { if (mediaType == "video") "Official Video Banner" else "Official Promo Banner" },
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (description.isNotBlank()) {
                                    Text(description, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                            }
                        }
                        if (mediaType == "video") {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                            ) {
                                Text("VIDEO", color = Color(0xFFF5C451), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }
                    }
                }

                // Image & Video Picker Row
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("pick_banner_poster_btn")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Upload Image", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("pick_banner_video_btn")
                        ) {
                            Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Upload Video", maxLines = 1)
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Banner Title (admin label / fallback title)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("banner_title_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description / Subtitle (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Placement Multi-Selection (Global "All Screens" default!)
                item {
                    Text("Display Placement:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EnterpriseCatalogs.bannerPlacements) { (key, label) ->
                            val isSelected = key in selectedPlacements
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedPlacements = if (key == "all") {
                                        setOf("all")
                                    } else {
                                        val withoutAll = selectedPlacements - "all"
                                        val next = if (isSelected) withoutAll - key else withoutAll + key
                                        next.ifEmpty { setOf("all") }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                // Target Audience Selector
                item {
                    Text("Target Audience:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EnterpriseCatalogs.bannerAudiences) { (key, label) ->
                            FilterChip(
                                selected = targetAudience == key,
                                onClick = { targetAudience = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                // Click Destination Quick Chips + Custom Link
                item {
                    Text("Click Destination:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EnterpriseCatalogs.bannerClickTargets) { (key, label) ->
                            FilterChip(
                                selected = actionTarget.equals(key, ignoreCase = true),
                                onClick = { actionTarget = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = actionTarget,
                        onValueChange = { actionTarget = it },
                        label = { Text("Destination Route or https:// URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    OutlinedTextField(
                        value = mediaUrl,
                        onValueChange = { mediaUrl = it },
                        label = { Text("Direct Image / Video URL (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (mediaType == "video") {
                    item {
                        OutlinedTextField(
                            value = thumbnailUrl,
                            onValueChange = { thumbnailUrl = it },
                            label = { Text("Video Poster Thumbnail URL (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Start (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("Expiry (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = priorityText,
                        onValueChange = { priorityText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Display Priority (0–1000, higher shows first)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Publish Immediately", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Switch(checked = published, onCheckedChange = { published = it })
                    }
                    if (isEdit) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Banner Active (Enabled)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Switch(checked = active, onCheckedChange = { active = it })
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            val hasMedia = pickedMediaUri != null || mediaUrl.trim().isNotBlank()
            Button(
                enabled = hasMedia || title.trim().isNotBlank(),
                modifier = Modifier.testTag("save_banner_confirm_btn"),
                onClick = {
                    val safeTitle = title.trim().ifBlank { if (hasMedia) "Official Banner" else "Announcement" }
                    val placementList = selectedPlacements.toList()
                    val primary = if ("all" in placementList) "all" else (placementList.firstOrNull() ?: "all")
                    val priority = priorityText.toIntOrNull()?.coerceIn(0, 1000) ?: 50
                    onSave(
                        BannerEditorFormState(
                            title = safeTitle,
                            subtitle = if (hasMedia) "" else description.trim(),
                            description = description.trim(),
                            primaryPlacement = primary,
                            placements = placementList,
                            actionTarget = actionTarget.trim().ifBlank { "ranking" },
                            startDate = startDate.trim(),
                            endDate = endDate.trim(),
                            mediaType = mediaType,
                            mediaUrl = mediaUrl.trim().ifBlank { null },
                            thumbnailUrl = thumbnailUrl.trim().ifBlank { null },
                            autoPlay = autoPlay,
                            priority = priority,
                            published = published,
                            active = active,
                            targetAudience = targetAudience,
                            pickedMediaUri = pickedMediaUri
                        )
                    )
                }
            ) { Text(if (isEdit) "Save Changes" else if (published) "Publish Live" else "Save Draft") }
        }
    )
}

// --- 3. ADMIN & 14-TOGGLE GRANULAR PERMISSION SYSTEM ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseAdminPermissionsScreen(
    isCeo: Boolean,
    currentUid: String,
    staffRoles: List<StaffRole>,
    users: List<UserProfile>,
    onSaveStaffRole: (UserProfile, StaffRoleType, Boolean, Long, Set<AdminPermission>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current

    var showCreate by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<StaffRole?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admins & 14 Permissions (${staffRoles.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_perms_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showCreate = true },
                        modifier = Modifier.padding(end = 8.dp).testTag("create_staff_btn")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Staff")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LalaCard(modifier = Modifier.fillMaxWidth(), containerColor = brand.goldContainer.copy(alpha = 0.35f)) {
                    Text("Zero-Trust Granular RBAC Matrix", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = brand.gold)
                    Text(
                        "Toggle any of the 14 permissions ON or OFF per administrator. Disabled features disappear from their portal AND are rejected server-side by Firestore rules.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            items(staffRoles, key = { it.userId }) { staff ->
                val roleType = StaffRoleType.fromCode(staff.role)
                LalaCard(modifier = Modifier.fillMaxWidth(), onClick = { editingStaff = staff }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(staff.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                VerifiedOfficialTag(roleType.displayName)
                            }
                            Text(
                                "ID: ${staff.lalaId ?: "—"} • ${staff.enabledCount()}/14 permissions enabled • Coin Limit: ${if (staff.coinAdjustLimit <= 0L) "Unlimited" else staff.coinAdjustLimit.toString()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (staff.active) brand.emerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(if (staff.active) "ACTIVE" else "PAUSED", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }
    }

    if (showCreate || editingStaff != null) {
        val editing = editingStaff
        var selectedUserUid by remember(editing) { mutableStateOf(editing?.userId ?: users.firstOrNull { it.userId != currentUid }?.userId ?: "") }
        var selectedRole by remember(editing) { mutableStateOf(if (editing != null) StaffRoleType.fromCode(editing.role) else StaffRoleType.GENERAL_MANAGER) }
        var active by remember(editing) { mutableStateOf(editing?.active ?: true) }
        var coinLimit by remember(editing) { mutableStateOf((editing?.coinAdjustLimit ?: selectedRole.defaultCoinLimit).toString()) }
        var enabledPerms by remember(editing) {
            mutableStateOf(
                if (editing != null) {
                    AdminPermission.entries.filter { editing.hasPermission(it) }.toSet()
                } else {
                    selectedRole.defaultPermissions
                }
            )
        }

        val assignableRoles = StaffRoleType.entries.filter { it != StaffRoleType.CEO }

        AlertDialog(
            onDismissRequest = {
                showCreate = false
                editingStaff = null
            },
            title = { Text(if (editing == null) "Assign Admin / Manager Role" else "Permissions: ${editing.displayName}") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing == null) {
                        item { Text("1. Select Registered User", style = MaterialTheme.typography.labelLarge) }
                        items(users.filter { it.userId != currentUid }.take(12), key = { it.userId }) { u ->
                            FilterChip(
                                selected = selectedUserUid == u.userId,
                                onClick = { selectedUserUid = u.userId },
                                label = { Text("${u.displayName} (ID ${u.lalaId})") }
                            )
                        }
                    }
                    item {
                        Text("2. Select Staff Role Preset", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                        assignableRoles.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { role ->
                                    FilterChip(
                                        selected = selectedRole == role,
                                        onClick = {
                                            selectedRole = role
                                            enabledPerms = role.defaultPermissions
                                            coinLimit = role.defaultCoinLimit.toString()
                                        },
                                        label = { Text(role.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Account Active")
                            Switch(checked = active, onCheckedChange = { active = it })
                        }
                        OutlinedTextField(
                            value = coinLimit,
                            onValueChange = { coinLimit = it.filter(Char::isDigit) },
                            label = { Text("Max Coin Adjust Limit (0 = Unlimited)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item { Text("3. Individual 14 Permission Toggles", style = MaterialTheme.typography.labelLarge, color = brand.gold) }
                    items(AdminPermission.entries, key = { it.firestoreKey }) { perm ->
                        val lockedForNonCeo = !isCeo && perm == AdminPermission.PERMISSION_MANAGEMENT
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(perm.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(perm.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = perm in enabledPerms,
                                enabled = !lockedForNonCeo,
                                onCheckedChange = { on ->
                                    enabledPerms = if (on) enabledPerms + perm else enabledPerms - perm
                                }
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreate = false
                    editingStaff = null
                }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    val target = users.firstOrNull { it.userId == selectedUserUid }
                    if (target != null) {
                        onSaveStaffRole(target, selectedRole, active, coinLimit.toLongOrNull() ?: 0L, enabledPerms)
                        showCreate = false
                        editingStaff = null
                    }
                }) { Text("Save Role") }
            }
        )
    }
}

// --- 4. REWARDS, SALARIES, WITHDRAWALS & FINANCIAL LEDGER ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseRewardsAndFinanceScreen(
    rewards: List<RewardPayout>,
    withdrawals: List<WithdrawalRequest>,
    recharges: List<CoinRecharge>,
    users: List<UserProfile>,
    canManageRewards: Boolean,
    canManageWithdrawals: Boolean,
    onCreateReward: (UserProfile, String, String, String, Int) -> Unit,
    onUpdateRewardStatus: (RewardPayout, String) -> Unit,
    onUpdateWithdrawalStatus: (WithdrawalRequest, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var showCreateReward by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Finance, Rewards & Salaries") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("finance_admin_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (canManageRewards && tabIndex == 0) {
                        FilledTonalButton(onClick = { showCreateReward = true }, modifier = Modifier.padding(end = 8.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reward")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp)) {
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Rewards (${rewards.size})") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Withdrawals (${withdrawals.size})") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Coin Ledger (${recharges.size})") })
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tabIndex) {
                    0 -> {
                        items(rewards, key = { it.id }) { rw ->
                            LalaCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${rw.title} • ${rw.recipientName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${rw.recipientRole.uppercase()} • ${rw.cycle.uppercase()} • ${rw.receiptRef ?: "No receipt yet"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("+${rw.amountCoins} Coins", style = MaterialTheme.typography.titleSmall, color = brand.gold, fontWeight = FontWeight.Bold)
                                        Text(rw.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = brand.emerald)
                                    }
                                }
                                if (canManageRewards && rw.status != "paid" && rw.status != "rejected") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (rw.status == "pending") {
                                            OutlinedButton(onClick = { onUpdateRewardStatus(rw, "approved") }, modifier = Modifier.weight(1f)) { Text("Approve") }
                                        }
                                        Button(onClick = { onUpdateRewardStatus(rw, "paid") }, modifier = Modifier.weight(1f)) { Text("Pay Coins") }
                                        TextButton(onClick = { onUpdateRewardStatus(rw, "rejected") }) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        items(withdrawals, key = { it.id }) { wd ->
                            LalaCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${wd.userName} • ${wd.amountPoints} pts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${wd.payoutMethod} (${wd.accountHint})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(wd.status.uppercase(), style = MaterialTheme.typography.labelMedium, color = brand.gold, fontWeight = FontWeight.Bold)
                                }
                                if (canManageWithdrawals && wd.status != "paid" && wd.status != "rejected") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (wd.status == "pending") {
                                            OutlinedButton(onClick = { onUpdateWithdrawalStatus(wd, "approved") }, modifier = Modifier.weight(1f)) { Text("Approve") }
                                        }
                                        Button(onClick = { onUpdateWithdrawalStatus(wd, "paid") }, modifier = Modifier.weight(1f)) { Text("Mark Paid") }
                                        TextButton(onClick = { onUpdateWithdrawalStatus(wd, "rejected") }) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        items(recharges, key = { it.id }) { rec ->
                            LalaCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${rec.targetName} (ID ${rec.targetLalaId})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("By ${rec.actorName} (${rec.actorRole}) • ${rec.receiptNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        "${if (rec.direction == "add") "+" else "-"}${rec.amountCoins}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (rec.direction == "add") brand.emerald else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateReward) {
        var recipientUid by remember { mutableStateOf(users.firstOrNull()?.userId ?: "") }
        var recipientRole by remember { mutableStateOf("host") }
        var cycle by remember { mutableStateOf("monthly") }
        var title by remember { mutableStateOf("Monthly Host Performance Salary") }
        var amountText by remember { mutableStateOf("5000") }

        AlertDialog(
            onDismissRequest = { showCreateReward = false },
            title = { Text("Schedule Reward / Salary") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyColumn(modifier = Modifier.heightIn(max = 100.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(users.take(15), key = { it.userId }) { u ->
                            FilterChip(selected = recipientUid == u.userId, onClick = { recipientUid = u.userId }, label = { Text("${u.displayName} (ID ${u.lalaId})") })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("host", "agency", "bd", "manager").forEach { r ->
                            FilterChip(selected = recipientRole == r, onClick = { recipientRole = r }, label = { Text(r.uppercase()) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("daily", "weekly", "monthly").forEach { c ->
                            FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c.uppercase()) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Reward / Salary Title") }, singleLine = true)
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter(Char::isDigit) }, label = { Text("Coins Amount") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            dismissButton = { TextButton(onClick = { showCreateReward = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val user = users.firstOrNull { it.userId == recipientUid }
                    val amt = amountText.toIntOrNull() ?: 0
                    if (user != null && amt > 0 && title.isNotBlank()) {
                        onCreateReward(user, recipientRole, cycle, title, amt)
                        showCreateReward = false
                    }
                }) { Text("Create") }
            }
        )
    }
}

// --- 5. APPLICATION GLOBAL SETTINGS (CEO-ONLY) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseAppSettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit,
    onBack: () -> Unit,
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create(),
    onSaveLegalPolicy: (LegalPolicyConfig) -> Unit = {},
    onOpenPolicyManagement: (() -> Unit)? = null,
    migrationProgress: MigrationProgress = MigrationProgress(),
    onStartMediaMigration: (resumeFromCheckpoint: Boolean) -> Unit = {},
    onResetMediaMigration: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    var appName by remember(settings) { mutableStateOf(settings.appName) }
    var announcement by remember(settings) { mutableStateOf(settings.announcementText) }
    var maintenance by remember(settings) { mutableStateOf(settings.maintenanceMode) }
    var regOpen by remember(settings) { mutableStateOf(settings.registrationOpen) }
    var twoFa by remember(settings) { mutableStateOf(settings.twoFactorEnforced) }
    var minWithdraw by remember(settings) { mutableStateOf(settings.minWithdrawalPoints.toString()) }
    var agencyComm by remember(settings) { mutableStateOf(settings.defaultAgencyCommission.toString()) }
    var hostComm by remember(settings) { mutableStateOf(settings.defaultHostCommission.toString()) }
    var receiverRewardPct by remember(settings) { mutableStateOf(settings.receiverRewardPercent.toString()) }
    var platformSharePct by remember(settings) { mutableStateOf(settings.platformSharePercent.toString()) }
    var pointToCoinRate by remember(settings) { mutableStateOf(settings.pointToCoinRate.toString()) }
    var separateRewardWallet by remember(settings) { mutableStateOf(settings.separateRewardWallet) }
    var allowMultiAgency by remember(settings) { mutableStateOf(settings.allowMultiAgency) }
    var callsEnabled by remember(settings) { mutableStateOf(settings.callsEnabled) }
    var partyRoomsEnabled by remember(settings) { mutableStateOf(settings.partyRoomsEnabled) }
    var coinPacks by remember(settings) { mutableStateOf(settings.coinPackagesSummary) }
    var vipConfig by remember(settings) { mutableStateOf(settings.vipConfigSummary) }
    var supportHours by remember(settings) { mutableStateOf(settings.supportHours) }
    var termsVersion by remember(settings) { mutableStateOf(settings.termsVersion) }

    // CEO Live Legal Policy Manager state (synced to /legalPolicies/current)
    var policyVersion by remember(legalPolicy) { mutableStateOf(legalPolicy.policyVersion) }
    var policyUpdatedLabel by remember(legalPolicy) { mutableStateOf(legalPolicy.lastUpdatedLabel) }
    var companyName by remember(legalPolicy) { mutableStateOf(legalPolicy.companyName) }
    var contactEmail by remember(legalPolicy) { mutableStateOf(legalPolicy.contactEmail) }
    var termsTitle by remember(legalPolicy) { mutableStateOf(legalPolicy.termsTitle) }
    var termsBody by remember(legalPolicy) { mutableStateOf(legalPolicy.termsBody) }
    var privacyTitle by remember(legalPolicy) { mutableStateOf(legalPolicy.privacyTitle) }
    var privacyBody by remember(legalPolicy) { mutableStateOf(legalPolicy.privacyBody) }
    var previewSection by remember { mutableStateOf<LegalPolicySection?>(null) }

    val draftPolicy = LegalPolicyConfig(
        policyVersion = policyVersion,
        lastUpdatedLabel = policyUpdatedLabel,
        companyName = companyName,
        contactEmail = contactEmail,
        termsTitle = termsTitle,
        termsBody = termsBody,
        privacyTitle = privacyTitle,
        privacyBody = privacyBody
    )

    if (previewSection != null) {
        LegalPolicyReaderScreen(
            section = previewSection ?: LegalPolicySection.PRIVACY_POLICY,
            policy = draftPolicy,
            onBack = { previewSection = null }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CEO Global App Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("app_settings_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("Platform Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = announcement, onValueChange = { announcement = it }, label = { Text("Global Explore Announcement Banner") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Maintenance Mode Banner")
                        Switch(checked = maintenance, onCheckedChange = { maintenance = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Open New Registrations")
                        Switch(checked = regOpen, onCheckedChange = { regOpen = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Enforce Staff 2FA Verification")
                        Switch(checked = twoFa, onCheckedChange = { twoFa = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Audio & Video Calling Enabled")
                        Switch(checked = callsEnabled, onCheckedChange = { callsEnabled = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Live Party Rooms Enabled")
                        Switch(checked = partyRoomsEnabled, onCheckedChange = { partyRoomsEnabled = it })
                    }
                }
            }
            item {
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Gift Distribution (70/30) & Agency Commission (4%)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = receiverRewardPct, onValueChange = { receiverRewardPct = it.filter(Char::isDigit) }, label = { Text("Receiver Share %") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = platformSharePct, onValueChange = { platformSharePct = it.filter(Char::isDigit) }, label = { Text("Platform Share %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = agencyComm, onValueChange = { agencyComm = it.filter(Char::isDigit) }, label = { Text("Default Agency %") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = pointToCoinRate, onValueChange = { pointToCoinRate = it.filter(Char::isDigit) }, label = { Text("Pts→Coin Rate %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Separate Receiver Reward Wallet")
                        Switch(checked = separateRewardWallet, onCheckedChange = { separateRewardWallet = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Multi-Agency Joining")
                        Switch(checked = allowMultiAgency, onCheckedChange = { allowMultiAgency = it })
                    }
                }
            }
            item {
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = minWithdraw, onValueChange = { minWithdraw = it.filter(Char::isDigit) }, label = { Text("Min Withdrawal (Pts)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = hostComm, onValueChange = { hostComm = it.filter(Char::isDigit) }, label = { Text("Default Host %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = coinPacks, onValueChange = { coinPacks = it }, label = { Text("Official Coin Packages Summary") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = vipConfig, onValueChange = { vipConfig = it }, label = { Text("VIP Tiers Configuration Summary") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = supportHours, onValueChange = { supportHours = it }, label = { Text("Support Hours") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = termsVersion, onValueChange = { termsVersion = it }, label = { Text("Terms Version") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val recPct = (receiverRewardPct.toIntOrNull() ?: 70).coerceIn(10, 95)
                        val platPct = (platformSharePct.toIntOrNull() ?: (100 - recPct)).coerceIn(5, 90)
                        onSave(
                            settings.copy(
                                appName = appName,
                                announcementText = announcement,
                                maintenanceMode = maintenance,
                                registrationOpen = regOpen,
                                twoFactorEnforced = twoFa,
                                minWithdrawalPoints = minWithdraw.toIntOrNull() ?: 10_000,
                                defaultAgencyCommission = (agencyComm.toIntOrNull() ?: 4).coerceIn(0, 50),
                                defaultHostCommission = hostComm.toIntOrNull() ?: 50,
                                receiverRewardPercent = recPct,
                                platformSharePercent = platPct,
                                pointToCoinRate = (pointToCoinRate.toIntOrNull() ?: 100).coerceIn(10, 200),
                                separateRewardWallet = separateRewardWallet,
                                allowMultiAgency = allowMultiAgency,
                                callsEnabled = callsEnabled,
                                partyRoomsEnabled = partyRoomsEnabled,
                                coinPackagesSummary = coinPacks,
                                vipConfigSummary = vipConfig,
                                supportHours = supportHours,
                                termsVersion = termsVersion
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_app_settings_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Global Settings")
                }
            }

            // LIVE CEO LEGAL POLICY MANAGER (Terms of Service & Privacy Policy synced to Login & Settings)
            item {
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Legal Policies (Terms & Privacy)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Changes published here update Login Screen, User Agreement & Settings live.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                val reset = DefaultLegalPolicies.create(
                                    companyName = companyName.ifBlank { OFFICIAL_COMPANY_NAME },
                                    contactEmail = contactEmail.ifBlank { OFFICIAL_CEO_CONTACT_EMAIL }
                                )
                                policyVersion = reset.policyVersion
                                policyUpdatedLabel = reset.lastUpdatedLabel
                                termsTitle = reset.termsTitle
                                termsBody = reset.termsBody
                                privacyTitle = reset.privacyTitle
                                privacyBody = reset.privacyBody
                            }
                        ) {
                            Text("Reset Defaults")
                        }
                    }

                    if (onOpenPolicyManagement != null) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onOpenPolicyManagement,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("open_full_policy_studio_btn")
                        ) {
                            Icon(Icons.Default.Policy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Open Full Policy Management Studio")
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = policyVersion,
                            onValueChange = { policyVersion = it },
                            label = { Text("Policy Version") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = policyUpdatedLabel,
                            onValueChange = { policyUpdatedLabel = it },
                            label = { Text("Last Updated") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("Data Controller / Company Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = contactEmail,
                        onValueChange = { contactEmail = it },
                        label = { Text("Official CEO & DPO Contact Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ceo_policy_email_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = termsTitle,
                        onValueChange = { termsTitle = it },
                        label = { Text("Terms of Service Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = termsBody,
                        onValueChange = { termsBody = it },
                        label = { Text("Lala Live Terms of Service Content") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth().testTag("ceo_terms_body_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = privacyTitle,
                        onValueChange = { privacyTitle = it },
                        label = { Text("Privacy Policy Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = privacyBody,
                        onValueChange = { privacyBody = it },
                        label = { Text("Lala Live Privacy Policy Content") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth().testTag("ceo_privacy_body_input")
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { previewSection = LegalPolicySection.TERMS_OF_SERVICE },
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Text("Preview Terms")
                        }
                        OutlinedButton(
                            onClick = { previewSection = LegalPolicySection.PRIVACY_POLICY },
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Text("Preview Privacy")
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = { onSaveLegalPolicy(draftPolicy) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_legal_policies_btn")
                    ) {
                        Icon(Icons.Default.Gavel, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Publish Live Terms & Privacy Policy")
                    }
                }
            }

            // PHASE 2: CEO FIREBASE CLOUD STORAGE MEDIA MIGRATION & DIAGNOSTICS
            item {
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = "Cloud Storage Migration",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Firebase Cloud Storage Media Migration",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Safely migrates legacy Base64 avatars, covers, banners, announcements & Moments to Cloud Storage. Original records are preserved until verified.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = migrationProgress.currentStep,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (migrationProgress.failedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )

                    if (migrationProgress.running) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (migrationProgress.totalScanned > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Scanned: ${migrationProgress.totalScanned} • Base64 Found: ${migrationProgress.base64Found} • Migrated: ${migrationProgress.migratedCount} • Cloud OK: ${migrationProgress.skippedAlreadyCloud} • Failed: ${migrationProgress.failedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    migrationProgress.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Last notice: $err",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (migrationProgress.recentLogs.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                migrationProgress.recentLogs.takeLast(5).forEach { logLine ->
                                    Text(
                                        text = logLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onStartMediaMigration(true) },
                            enabled = !migrationProgress.running,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ceo_start_media_migration_btn")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (migrationProgress.running) "Migrating..." else "Migrate / Resume")
                        }
                        OutlinedButton(
                            onClick = onResetMediaMigration,
                            enabled = !migrationProgress.running,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ceo_reset_media_migration_btn")
                        ) {
                            Text("Reset")
                        }
                    }
                }
            }
        }
    }
}

// --- 6. IMMUTABLE SECURITY & ACTIVITY AUDIT LOGS (admin_audit_logs) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseAuditLogsScreen(
    logs: List<AuditLog>,
    adminAuditLogs: List<AdminAuditLog> = emptyList(),
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    val timeFmt = remember { java.text.SimpleDateFormat("dd MMM yyyy • HH:mm:ss", java.util.Locale.US) }

    val unifiedLogs = remember(adminAuditLogs, logs) {
        if (adminAuditLogs.isNotEmpty()) {
            adminAuditLogs
        } else {
            logs.map { legacy ->
                AdminAuditLog(
                    id = legacy.id,
                    adminUid = legacy.actorUid,
                    adminName = legacy.actorName,
                    adminRole = legacy.actorRole,
                    actionType = legacy.actionType,
                    affectedUserId = legacy.targetId,
                    financialOperation = legacy.actionType.contains("coin", true) ||
                        legacy.actionType.contains("reward", true) ||
                        legacy.actionType.contains("withdrawal", true) ||
                        legacy.actionType.contains("inventory", true),
                    summary = legacy.summary,
                    timestamp = legacy.createdAt,
                    createdAtMillis = legacy.createdAt?.toDate()?.time ?: 0L
                )
            }
        }
    }

    val filtered = remember(unifiedLogs, filter, search) {
        val q = search.trim()
        unifiedLogs.filter { log ->
            val matchFilter = when (filter) {
                "financial" -> log.financialOperation
                "coin" -> log.actionType.contains("coin", ignoreCase = true) || log.actionType.contains("inventory", ignoreCase = true)
                "staff" -> log.actionType.contains("staff", ignoreCase = true) || log.actionType.contains("settings", ignoreCase = true) || log.actionType.contains("user", ignoreCase = true)
                "agency" -> log.actionType.contains("agency", ignoreCase = true) || log.actionType.contains("host", ignoreCase = true)
                "badge" -> log.actionType.contains("badge", ignoreCase = true) || log.actionType.contains("frame", ignoreCase = true)
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                log.actionType.contains(q, ignoreCase = true) ||
                log.adminUid.contains(q, ignoreCase = true) ||
                log.adminName.contains(q, ignoreCase = true) ||
                log.affectedUserId.contains(q, ignoreCase = true) ||
                log.summary.contains(q, ignoreCase = true) ||
                log.previousValue.contains(q, ignoreCase = true) ||
                log.newValue.contains(q, ignoreCase = true) ||
                (log.receiptRef?.contains(q, ignoreCase = true) == true)
            matchFilter && matchQuery
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Immutable Admin Audit Logs (${filtered.size})", fontWeight = FontWeight.ExtraBold)
                        Text(
                            "Collection: admin_audit_logs • Append-Only • Zero Tampering",
                            style = MaterialTheme.typography.labelSmall,
                            color = brand.gold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("audit_logs_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 800.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search by Admin UID, Affected User ID, Action, or Receipt...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_audit_search_field")
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val chips = listOf(
                        "all" to "All (${unifiedLogs.size})",
                        "financial" to "Financial (${unifiedLogs.count { it.financialOperation }})",
                        "coin" to "Coins/Stock",
                        "staff" to "Staff/Users",
                        "agency" to "Agency/Host",
                        "badge" to "Badges/Frames"
                    )
                    items(chips) { (k, lbl) ->
                        FilterChip(
                            selected = filter == k,
                            onClick = { filter = k },
                            label = { Text(lbl) },
                            modifier = Modifier.testTag("audit_filter_$k")
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No immutable admin_audit_logs entries match this filter yet. Every administrative and financial action is permanently recorded with admin UID, affected user ID, server timestamp, and before/after values.")
                    }
                }
            }
            items(filtered, key = { it.id }) { log ->
                val tsMillis = log.timestamp?.toDate()?.time ?: log.createdAtMillis
                val formattedTs = if (tsMillis > 0L) timeFmt.format(java.util.Date(tsMillis)) else "Pending server timestamp"
                LalaCard(modifier = Modifier.fillMaxWidth().testTag("admin_audit_card_${log.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = log.actionType.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = brand.gold,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (log.financialOperation) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = brand.gold.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, brand.gold)
                                ) {
                                    Text(
                                        text = "FINANCIAL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = brand.gold,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = formattedTs,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Admin: ${log.adminName} (${log.adminRole.uppercase()}) • UID: ${log.adminUid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (log.affectedUserId.isNotBlank()) {
                        Text(
                            text = "Affected User ID: ${log.affectedUserId}" +
                                (log.receiptRef?.takeIf { it.isNotBlank() }?.let { " • Receipt: $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = brand.gold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    if (log.previousValue.isNotBlank() || log.newValue.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.6.dp, brand.gold.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (log.previousValue.isNotBlank()) {
                                    Text(
                                        text = "Prev: ${log.previousValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (log.newValue.isNotBlank()) {
                                    Text(
                                        text = "New:  ${log.newValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = brand.emerald,
                                        fontWeight = FontWeight.Bold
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

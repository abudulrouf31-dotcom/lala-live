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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.OfficialAnnouncement
import com.example.ui.screens.AnnouncementBannerArt
import com.example.ui.theme.LalaLiveTheme
import com.example.ui.theme.LocalLalaBrand
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class TargetOption(val key: String, val label: String)
private data class ThemeOption(val key: String, val label: String)

private val AnnouncementTargets = listOf(
    TargetOption("gift_center", "Gift Center"),
    TargetOption("store", "Store"),
    TargetOption("vip", "VIP Plans"),
    TargetOption("reward", "Reward Center"),
    TargetOption("ranking", "Rankings"),
    TargetOption("help_center", "Help Center"),
    TargetOption("detail", "Announcement Detail")
)

private val AnnouncementThemes = listOf(
    ThemeOption("magic_feast", "Magic Feast Gold"),
    ThemeOption("surprise_shop", "Royal Crown Dark"),
    ThemeOption("vip_festival", "Neon Festival")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoAnnouncementsScreen(
    isCeo: Boolean,
    announcements: List<OfficialAnnouncement>,
    isPublishing: Boolean,
    onPublish: (
        title: String,
        body: String,
        dateLabel: String,
        imageUrl: String?,
        pickedImageUri: Uri?,
        actionLabel: String,
        actionTarget: String,
        themeKey: String,
        onPublished: () -> Unit
    ) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LalaLiveTheme(darkTheme = true) {
        val brand = LocalLalaBrand.current
        val colors = MaterialTheme.colorScheme

        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var dateLabel by remember {
            mutableStateOf(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()))
        }
        var imageUrl by remember { mutableStateOf("") }
        var pickedUri by remember { mutableStateOf<Uri?>(null) }
        var actionLabel by remember { mutableStateOf("Check for Details") }
        var selectedTarget by remember { mutableStateOf("gift_center") }
        var selectedTheme by remember { mutableStateOf("magic_feast") }

        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                pickedUri = uri
                imageUrl = ""
            }
        }

        Scaffold(
            containerColor = colors.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surface,
                        titleContentColor = colors.onSurface,
                        navigationIconContentColor = colors.onSurface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_ann_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text("Official Announcements", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Broadcast to all registered users' Message inboxes",
                                style = MaterialTheme.typography.labelSmall,
                                color = brand.gold
                            )
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!isCeo) {
                    item {
                        ElevatedCard(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceVariant)
                        ) {
                            Text(
                                "CEO Super Admin verification is required to publish Official Announcements.",
                                modifier = Modifier.padding(16.dp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // Compose & Publish Card
                    item {
                        ElevatedCard(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = colors.surface),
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
                                    Icon(Icons.Default.Campaign, contentDescription = null, tint = brand.gold)
                                    Text(
                                        "Compose Official Broadcast",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { if (it.length <= 120) title = it },
                                    label = { Text("Announcement Title") },
                                    placeholder = { Text("e.g., Magic Feast is Now Live!") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("ceo_ann_title_input")
                                )

                                OutlinedTextField(
                                    value = dateLabel,
                                    onValueChange = { if (it.length <= 40) dateLabel = it },
                                    label = { Text("Date & Time") },
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            dateLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                                        }) {
                                            Icon(Icons.Default.Schedule, contentDescription = "Set current time")
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("ceo_ann_date_input")
                                )

                                OutlinedTextField(
                                    value = body,
                                    onValueChange = { if (it.length <= 1500) body = it },
                                    label = { Text("Announcement Message") },
                                    placeholder = { Text("Write the full announcement shown to every user...") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth().testTag("ceo_ann_body_input")
                                )

                                // Banner Photo Picker (Zero-Permission Android Photo Picker) or URL
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            photoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier.weight(1f).testTag("ceo_ann_pick_photo")
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (pickedUri != null) "Change Picture" else "Pick Picture")
                                    }
                                    if (pickedUri != null) {
                                        TextButton(onClick = { pickedUri = null }) {
                                            Text("Remove", color = brand.rose)
                                        }
                                    }
                                }

                                if (pickedUri != null) {
                                    AsyncImage(
                                        model = pickedUri,
                                        contentDescription = "Selected banner",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = imageUrl,
                                        onValueChange = { imageUrl = it },
                                        label = { Text("Or Paste Image URL (optional)") },
                                        placeholder = { Text("https://...") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // Fallback Banner Theme selector when no image is picked
                                Text("Banner Card Style", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(AnnouncementThemes) { theme ->
                                        FilterChip(
                                            selected = selectedTheme == theme.key,
                                            onClick = { selectedTheme = theme.key },
                                            label = { Text(theme.label) }
                                        )
                                    }
                                }

                                // Action Link Destination
                                OutlinedTextField(
                                    value = actionLabel,
                                    onValueChange = { if (it.length <= 60) actionLabel = it },
                                    label = { Text("Button Text") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text("Destination on Tap", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(AnnouncementTargets) { target ->
                                        FilterChip(
                                            selected = selectedTarget == target.key,
                                            onClick = { selectedTarget = target.key },
                                            label = { Text(target.label) }
                                        )
                                    }
                                }

                                Button(
                                    enabled = !isPublishing && title.isNotBlank() && body.isNotBlank(),
                                    onClick = {
                                        onPublish(
                                            title,
                                            body,
                                            dateLabel,
                                            imageUrl.takeIf { it.isNotBlank() },
                                            pickedUri,
                                            actionLabel,
                                            selectedTarget,
                                            selectedTheme
                                        ) {
                                            title = ""
                                            body = ""
                                            imageUrl = ""
                                            pickedUri = null
                                            dateLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = brand.gold, contentColor = Color(0xFF14110A)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("ceo_ann_publish_btn")
                                ) {
                                    if (isPublishing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = Color(0xFF14110A)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Publishing...", fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Publish to All Users' Inboxes", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Live Published Announcements List
                    item {
                        Text(
                            text = "Live Published Announcements (${announcements.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = brand.gold
                        )
                    }

                    if (announcements.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No custom CEO announcements published yet. Publish your first announcement above to deliver it live to all registered users' Message inboxes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(announcements, key = { it.id }) { ann ->
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.elevatedCardColors(containerColor = colors.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ann.title, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                                            Text(ann.dateLabel, fontSize = 12.sp, color = colors.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { onDelete(ann.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete announcement", tint = brand.rose)
                                        }
                                    }
                                    AnnouncementBannerArt(announcement = ann)
                                    Text(ann.body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

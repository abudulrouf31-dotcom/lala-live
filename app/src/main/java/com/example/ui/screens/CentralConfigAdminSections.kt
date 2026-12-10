package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.example.data.AdminAuditLog
import com.example.data.GiftCenterItem
import com.example.data.OfficialAnnouncement
import com.example.data.PromoBanner
import com.example.data.SocialEconomyCatalogs
import com.example.data.config.CentralConfigDefaults
import com.example.data.config.CoinPackageConfig
import com.example.data.config.ConfigVersionEntry
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.VipConfig
import com.example.data.level.VipTierConfig
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemStatus
import com.example.data.virtualstore.VirtualItemType
import com.example.ui.components.VirtualAssetImage
import com.example.ui.components.resolveLalaImageModel
import kotlinx.coroutines.launch

@Composable
internal fun GiftsAdminSection(
    gifts: List<GiftCenterItem>,
    saving: Boolean,
    onSaveGift: (GiftCenterItem, GiftCenterItem?) -> Unit,
    onRemoveGift: (GiftCenterItem) -> Unit
) {
    val mergedForAdmin = remember(gifts) {
        val byId = SocialEconomyCatalogs.defaultGiftCatalog.associateBy { it.id }.toMutableMap()
        gifts.forEach { byId[it.id] = it }
        byId.values.sortedWith(compareBy<GiftCenterItem> { it.deleted }.thenBy { it.displayOrder }.thenBy { it.effectiveCoinCost() })
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaRepo = remember(context) { FirebaseMediaRepository(context) }

    var editing by remember { mutableStateOf<GiftCenterItem?>(null) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Hot") }
    var price by remember { mutableStateOf("100") }
    var emoji by remember { mutableStateOf("🎁") }
    var displayOrder by remember { mutableStateOf("100") }
    var animationUrl by remember { mutableStateOf("") }
    var soundUrl by remember { mutableStateOf("") }
    var isAnimated by remember { mutableStateOf(false) }
    var hasSound by remember { mutableStateOf(false) }
    var hostPctOverride by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }
    var uploadingMedia by remember { mutableStateOf(false) }
    var uploadStatusText by remember { mutableStateOf<String?>(null) }

    val giftImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                uploadingMedia = true
                uploadStatusText = "Uploading gift artwork..."
                mediaRepo.uploadPickedImage(
                    uri = uri,
                    folder = MediaFolder.OFFICIAL_EFFECT,
                    linkedCollection = "giftCatalog",
                    linkedField = "animationUrl"
                ).onSuccess { res ->
                    animationUrl = res.record.downloadUrl
                    isAnimated = true
                    uploadStatusText = "Gift artwork uploaded!"
                }.onFailure { err ->
                    uploadStatusText = "Upload failed: ${err.localizedMessage ?: "error"}"
                }
                uploadingMedia = false
            }
        }
    }

    val giftAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                uploadingMedia = true
                uploadStatusText = "Uploading gift voice/sound..."
                mediaRepo.uploadVoiceNote(
                    uri = uri,
                    convId = "gift_sounds"
                ).onSuccess { res ->
                    soundUrl = res.record.downloadUrl
                    hasSound = true
                    uploadStatusText = "Voice/sound audio uploaded!"
                }.onFailure { err ->
                    uploadStatusText = "Audio upload failed: ${err.localizedMessage ?: "error"}"
                }
                uploadingMedia = false
            }
        }
    }

    fun loadForEdit(item: GiftCenterItem) {
        editing = item
        name = item.name
        category = item.category
        price = item.effectiveCoinCost().toString()
        emoji = item.emoji
        displayOrder = item.displayOrder.toString()
        animationUrl = item.animationUrl.orEmpty()
        soundUrl = item.soundUrl.orEmpty()
        isAnimated = item.isAnimated || item.category.equals("Animated", ignoreCase = true)
        hasSound = item.hasSound || item.category.equals("Voice", ignoreCase = true) || !item.soundUrl.isNullOrBlank()
        hostPctOverride = item.receiverRewardPercent?.toString().orEmpty()
        enabled = item.enabled && !item.deleted
        uploadStatusText = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(title = if (editing == null) "Create / Override Live Gift" else "Editing Gift: ${editing!!.name} (${editing!!.id})") {
                AdminTextField("Gift Name", name, { name = it }, "admin_gift_name")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        AdminNumberField("Price (Coins)", price, { price = it }, "admin_gift_price")
                    }
                    Column(modifier = Modifier.weight(0.7f)) {
                        AdminNumberField("Display Order", displayOrder, { displayOrder = it }, "admin_gift_order")
                    }
                    Column(modifier = Modifier.weight(0.6f)) {
                        AdminTextField("Emoji", emoji, { emoji = it }, "admin_gift_emoji")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            giftImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !uploadingMedia,
                        modifier = Modifier.weight(1f).testTag("admin_upload_gift_image_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = AdminGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Upload Image/GIF", color = Color.White, fontSize = 11.5.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { giftAudioPicker.launch(arrayOf("audio/*")) },
                        enabled = !uploadingMedia,
                        modifier = Modifier.weight(1f).testTag("admin_upload_gift_audio_btn")
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Upload Voice/Sound", color = Color.White, fontSize = 11.5.sp, maxLines = 1)
                    }
                }
                if (uploadingMedia) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AdminGold)
                        Text(uploadStatusText ?: "Uploading...", color = AdminGold, fontSize = 11.5.sp)
                    }
                } else if (!uploadStatusText.isNullOrBlank()) {
                    Text(uploadStatusText!!, color = AdminEmerald, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (animationUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AsyncImage(
                            model = resolveLalaImageModel(animationUrl),
                            contentDescription = "Gift preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, AdminGold, RoundedCornerShape(12.dp))
                        )
                        Text("Custom gift image/animation attached", color = AdminGold, fontSize = 11.5.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                AdminTextField("Animation / Image URL (Optional)", animationUrl, { animationUrl = it }, "admin_gift_anim_url")
                Spacer(Modifier.height(6.dp))
                AdminTextField("Voice / Sound Audio URL (Optional)", soundUrl, { soundUrl = it }, "admin_gift_sound_url")
                Spacer(Modifier.height(6.dp))
                AdminNumberField("Per-Gift Host % Override (Optional, blank = Global)", hostPctOverride, { hostPctOverride = it }, "admin_gift_host_pct")
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("Hot", "Animated", "Voice", "Lucky", "Luxury", "VIP", "Royal", "Vehicle", "Entry Effects", "Normal")) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                if (cat == "Animated") isAnimated = true
                                if (cat == "Voice") hasSound = true
                            },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }
                AdminToggleRow("✨ Animated Gift Effect (Full-screen visual)", isAnimated) { isAnimated = it }
                AdminToggleRow("🔊 Voice / Sound Gift (Plays sound on receive)", hasSound) { hasSound = it }
                AdminToggleRow("Gift Active (Visible & Purchasable)", enabled) { enabled = it }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val parsedHost = hostPctOverride.toIntOrNull()?.takeIf { it in 1..99 }
                            val item = GiftCenterItem(
                                id = editing?.id ?: "gift_${System.currentTimeMillis()}",
                                name = name.trim(),
                                category = category,
                                coinCost = price.toIntOrNull() ?: 10,
                                emoji = emoji.trim().ifBlank { "🎁" },
                                effectLabel = editing?.effectLabel ?: "$category Spotlight",
                                enabled = enabled,
                                animationUrl = animationUrl.trim().takeIf { it.isNotBlank() },
                                priceCoins = price.toIntOrNull() ?: 10,
                                deleted = !enabled,
                                receiverRewardPercent = parsedHost,
                                platformSharePercent = parsedHost?.let { 100 - it },
                                displayOrder = (displayOrder.toIntOrNull() ?: 100).coerceIn(0, 100_000),
                                isAnimated = isAnimated || category == "Animated",
                                hasSound = hasSound || category == "Voice" || soundUrl.isNotBlank(),
                                soundUrl = soundUrl.trim().takeIf { it.isNotBlank() }
                            )
                            onSaveGift(item, editing)
                            editing = null
                            name = ""
                            price = "100"
                            displayOrder = "100"
                            animationUrl = ""
                            soundUrl = ""
                            isAnimated = false
                            hasSound = false
                            hostPctOverride = ""
                            uploadStatusText = null
                        },
                        enabled = !saving && !uploadingMedia && name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                        modifier = Modifier.weight(1f).testTag("admin_save_gift_btn")
                    ) {
                        Text(if (editing == null) "Save Gift to Backend" else "Update Gift", fontWeight = FontWeight.Bold)
                    }
                    if (editing != null) {
                        OutlinedButton(onClick = {
                            editing = null; name = ""; price = "100"; displayOrder = "100"
                            animationUrl = ""; soundUrl = ""; isAnimated = false; hasSound = false; hostPctOverride = ""; uploadStatusText = null
                        }) {
                            Text("Cancel", color = Color.White)
                        }
                    }
                }
            }
        }

        items(mergedForAdmin, key = { it.id }) { gift ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, if (gift.isAvailableForPurchase()) AdminBorder else AdminCrimson.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!gift.animationUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = resolveLalaImageModel(gift.animationUrl),
                            contentDescription = gift.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Text(gift.emoji, fontSize = 24.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#${gift.displayOrder} ${gift.name} (${gift.category})",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val splitNote = gift.receiverRewardPercent?.let { " • Custom $it/${100 - it}%" } ?: ""
                        val fxTag = buildString {
                            if (gift.isAnimated || gift.category == "Animated") append(" • ✨Animated")
                            if (gift.hasSound || gift.category == "Voice" || !gift.soundUrl.isNullOrBlank()) append(" • 🔊Voice")
                        }
                        Text(
                            text = "${gift.effectiveCoinCost()} Coins • ${if (gift.isAvailableForPurchase()) "ACTIVE" else "DISABLED"}$fxTag$splitNote",
                            color = if (gift.isAvailableForPurchase()) AdminGold else AdminCrimson,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = { loadForEdit(gift) }, modifier = Modifier.testTag("admin_edit_gift_${gift.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Gift", tint = AdminGold)
                    }
                    if (gift.isAvailableForPurchase()) {
                        IconButton(onClick = { onRemoveGift(gift) }, modifier = Modifier.testTag("admin_remove_gift_${gift.id}")) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Gift", tint = AdminCrimson)
                        }
                    } else {
                        IconButton(
                            onClick = { onSaveGift(gift.copy(enabled = true, deleted = false), gift) },
                            modifier = Modifier.testTag("admin_reactivate_gift_${gift.id}")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = "Reactivate Gift", tint = AdminEmerald)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BannersAdminSection(
    banners: List<PromoBanner>,
    saving: Boolean,
    onSaveBanner: (String?, String, String, String, String, Int, Boolean, String?) -> Unit,
    onDeleteBanner: (PromoBanner) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaRepo = remember(context) { FirebaseMediaRepository(context) }

    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var placement by remember { mutableStateOf("all") }
    var actionTarget by remember { mutableStateOf("vip") }
    var priority by remember { mutableStateOf("100") }
    var mediaUrl by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    var uploadingBanner by remember { mutableStateOf(false) }
    var bannerUploadMsg by remember { mutableStateOf<String?>(null) }

    val bannerPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                uploadingBanner = true
                bannerUploadMsg = "Uploading banner photo..."
                mediaRepo.uploadPickedImage(
                    uri = uri,
                    folder = MediaFolder.OFFICIAL_BANNER,
                    linkedCollection = "promoBanners",
                    linkedField = "mediaUrl"
                ).onSuccess { res ->
                    mediaUrl = res.record.downloadUrl
                    bannerUploadMsg = "Banner photo uploaded!"
                }.onFailure { err ->
                    bannerUploadMsg = "Upload failed: ${err.localizedMessage ?: "error"}"
                }
                uploadingBanner = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(title = if (editingId == null) "Publish Poster / Banner" else "Edit Banner") {
                AdminTextField("Banner Title", title, { title = it }, "admin_banner_title")
                Spacer(Modifier.height(6.dp))
                AdminTextField("Subtitle", subtitle, { subtitle = it }, "admin_banner_subtitle")
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        bannerPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !uploadingBanner,
                    modifier = Modifier.fillMaxWidth().testTag("admin_upload_banner_photo_btn")
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = AdminGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (uploadingBanner) "Uploading Banner Photo..." else "Upload Banner Photo from Gallery", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                if (uploadingBanner) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AdminGold)
                        Text(bannerUploadMsg ?: "Uploading...", color = AdminGold, fontSize = 11.5.sp)
                    }
                } else if (!bannerUploadMsg.isNullOrBlank()) {
                    Text(bannerUploadMsg!!, color = AdminEmerald, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (mediaUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    AsyncImage(
                        model = resolveLalaImageModel(mediaUrl),
                        contentDescription = "Banner preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, AdminGold, RoundedCornerShape(12.dp))
                    )
                }
                Spacer(Modifier.height(6.dp))
                AdminTextField("Image URL (Auto-filled on upload or paste https://...)", mediaUrl, { mediaUrl = it }, "admin_banner_media_url")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        AdminTextField("Action Target (vip/store/ranking/invite)", actionTarget, { actionTarget = it }, "admin_banner_target")
                    }
                    Column(modifier = Modifier.weight(0.6f)) {
                        AdminNumberField("Priority", priority, { priority = it }, "admin_banner_priority")
                    }
                }
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("all", "explore_top", "party_banner", "square_top", "live_room_banner")) { p ->
                        FilterChip(selected = placement == p, onClick = { placement = p }, label = { Text(p, fontSize = 11.sp) })
                    }
                }
                AdminToggleRow("Active & Visible in App", active) { active = it }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onSaveBanner(
                            editingId, title, subtitle, placement, actionTarget,
                            priority.toIntOrNull() ?: 50, active, mediaUrl.ifBlank { null }
                        )
                        editingId = null; title = ""; subtitle = ""; mediaUrl = ""; bannerUploadMsg = null
                    },
                    enabled = !saving && !uploadingBanner && title.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                    modifier = Modifier.fillMaxWidth().testTag("admin_save_banner_btn")
                ) {
                    Text("Save & Push Banner to App", fontWeight = FontWeight.Bold)
                }
            }
        }
        items(banners, key = { it.id }) { banner ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!banner.mediaUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = resolveLalaImageModel(banner.mediaUrl),
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 64.dp, height = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(banner.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text(
                            "${banner.placement} • Priority ${banner.priority} • ${if (banner.active) "LIVE" else "PAUSED"}",
                            color = if (banner.active) AdminEmerald else AdminMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(onClick = {
                        editingId = banner.id; title = banner.title; subtitle = banner.subtitle
                        placement = banner.placement; actionTarget = banner.actionTarget
                        priority = banner.priority.toString(); mediaUrl = banner.mediaUrl.orEmpty()
                        active = banner.active; bannerUploadMsg = null
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Banner", tint = AdminGold)
                    }
                    IconButton(onClick = { onDeleteBanner(banner) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Banner", tint = AdminCrimson)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoinPackagesAdminSection(
    packages: List<CoinPackageConfig>,
    saving: Boolean,
    onSavePackage: (CoinPackageConfig) -> Unit,
    onDeletePackage: (CoinPackageConfig) -> Unit
) {
    val displayed = remember(packages) { packages.ifEmpty { CentralConfigDefaults.defaultCoinPackages } }
    var editingId by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var coins by remember { mutableStateOf("5000") }
    var bonus by remember { mutableStateOf("250") }
    var priceCents by remember { mutableStateOf("499") }
    var badge by remember { mutableStateOf("HOT") }
    var sortOrder by remember { mutableStateOf("1") }
    var active by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(title = if (editingId.isBlank()) "Create Coin Package" else "Edit Package: $editingId") {
                AdminTextField("Package Label", label, { label = it }, "admin_pkg_label")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { AdminNumberField("Coins", coins, { coins = it }, "admin_pkg_coins") }
                    Column(Modifier.weight(1f)) { AdminNumberField("Bonus Coins", bonus, { bonus = it }, "admin_pkg_bonus") }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { AdminNumberField("Price (USD Cents, e.g. 499 = $4.99)", priceCents, { priceCents = it }, "admin_pkg_price") }
                    Column(Modifier.weight(0.6f)) { AdminTextField("Badge", badge, { badge = it }, "admin_pkg_badge") }
                }
                AdminToggleRow("Active in Wallet & Seller Portal", active) { active = it }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val cents = priceCents.toLongOrNull() ?: 99L
                        onSavePackage(
                            CoinPackageConfig(
                                id = editingId,
                                label = label.trim(),
                                coins = coins.toLongOrNull() ?: 1_000L,
                                bonusCoins = bonus.toLongOrNull() ?: 0L,
                                priceUsdCents = cents,
                                priceLabel = String.format(java.util.Locale.US, "$%.2f", cents / 100.0),
                                badge = badge.trim(),
                                active = active,
                                sortOrder = sortOrder.toIntOrNull() ?: 1
                            )
                        )
                        editingId = ""; label = ""
                    },
                    enabled = !saving && label.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                    modifier = Modifier.fillMaxWidth().testTag("admin_save_pkg_btn")
                ) {
                    Text("Save Coin Package", fontWeight = FontWeight.Bold)
                }
            }
        }
        items(displayed, key = { it.id }) { pkg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${pkg.label} (${pkg.priceLabel})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text(
                            "${pkg.coins} Coins + ${pkg.bonusCoins} Bonus • ${if (pkg.active) "ACTIVE" else "HIDDEN"}",
                            color = if (pkg.active) AdminGold else AdminMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(onClick = {
                        editingId = pkg.id; label = pkg.label; coins = pkg.coins.toString()
                        bonus = pkg.bonusCoins.toString(); priceCents = pkg.priceUsdCents.toString()
                        badge = pkg.badge; sortOrder = pkg.sortOrder.toString(); active = pkg.active
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Package", tint = AdminGold)
                    }
                    IconButton(onClick = { onDeletePackage(pkg) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Package", tint = AdminCrimson)
                    }
                }
            }
        }
    }
}

@Composable
internal fun VirtualStoreAdminSection(
    items: List<VirtualItem>,
    saving: Boolean,
    onSaveItem: (
        existingId: String?,
        name: String,
        description: String,
        itemType: VirtualItemType,
        assetUrl: String,
        fileFormat: String,
        durationOptions: List<VirtualItemDurationOption>,
        published: Boolean,
        archived: Boolean,
        displayOrder: Int,
        minVipTier: Int,
        pickedUri: Uri?
    ) -> Unit,
    onSetItemStatus: (VirtualItem, String) -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var itemType by remember { mutableStateOf(VirtualItemType.PROFILE_FRAME) }
    var assetUrl by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var price7d by remember { mutableStateOf("1500") }
    var price30d by remember { mutableStateOf("5000") }
    var pricePerm by remember { mutableStateOf("") }
    var displayOrder by remember { mutableStateOf("10") }
    var minVipTier by remember { mutableStateOf("0") }
    var published by remember { mutableStateOf(true) }
    var filterType by remember { mutableStateOf<VirtualItemType?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
        }
    }

    val filteredItems = remember(items, filterType) {
        if (filterType == null) items else items.filter { it.resolvedType() == filterType }
    }

    fun resetForm() {
        editingId = null
        name = ""
        description = ""
        assetUrl = ""
        pickedUri = null
        price7d = "1500"
        price30d = "5000"
        pricePerm = ""
        displayOrder = "10"
        minVipTier = "0"
        published = true
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(
                title = if (editingId == null) "Upload Digital Store Item (9 Categories)" else "Editing Item: $editingId"
            ) {
                Text(
                    "Select Category (Synced Live to Mobile Store)",
                    color = AdminGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(VirtualItemType.primaryStoreTypes) { t ->
                        FilterChip(
                            selected = itemType == t,
                            onClick = { itemType = t },
                            label = { Text(t.label, fontSize = 11.sp) },
                            modifier = Modifier.testTag("admin_store_type_${t.code}")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                AdminTextField("Item Name", name, { name = it }, "admin_store_name")
                Spacer(Modifier.height(6.dp))
                AdminTextField("Description", description, { description = it }, "admin_store_desc")
                Spacer(Modifier.height(6.dp))

                // Real Zero-Permission Device Upload (Android Photo Picker -> Firebase Storage / Backend)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val previewModel: Any? = pickedUri ?: assetUrl.trim().takeIf { it.length >= 8 }
                    if (previewModel != null) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AdminBg)
                                .border(1.dp, AdminGold, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            VirtualAssetImage(
                                model = previewModel,
                                contentDescription = "Selected item preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("admin_store_pick_asset_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = AdminGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (pickedUri != null) "Image Ready (Tap to Change)" else "Upload Image / GIF / WebP",
                            color = AdminGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (pickedUri != null) {
                        OutlinedButton(onClick = { pickedUri = null }) {
                            Text("Clear", color = AdminCrimson, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                AdminTextField("Or Direct HTTPS Asset URL (PNG/GIF/WebP/MP4/JSON)", assetUrl, { assetUrl = it }, "admin_store_url")
                Spacer(Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { AdminNumberField("7-Day Price", price7d, { price7d = it }, "admin_store_p7") }
                    Column(Modifier.weight(1f)) { AdminNumberField("30-Day Price", price30d, { price30d = it }, "admin_store_p30") }
                    Column(Modifier.weight(1f)) { AdminNumberField("Permanent (Opt)", pricePerm, { pricePerm = it }, "admin_store_pperm") }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { AdminNumberField("Display Order (0=Top)", displayOrder, { displayOrder = it }, "admin_store_order") }
                    Column(Modifier.weight(1f)) { AdminNumberField("Min VIP Tier (0-10)", minVipTier, { minVipTier = it }, "admin_store_vip") }
                }
                AdminToggleRow("Active in Mobile Store", published) { published = it }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val opts = buildList {
                                val p7 = price7d.toLongOrNull()?.takeIf { it > 0L }
                                val p30 = price30d.toLongOrNull()?.takeIf { it > 0L }
                                val pPerm = pricePerm.toLongOrNull()?.takeIf { it > 0L }
                                if (p7 != null) add(VirtualItemDurationOption("opt_7d", "7 Days", 7, p7, true))
                                if (p30 != null) add(VirtualItemDurationOption("opt_30d", "30 Days", 30, p30, true))
                                if (pPerm != null) add(VirtualItemDurationOption("opt_perm", "Permanent", 0, pPerm, true))
                            }
                            onSaveItem(
                                editingId,
                                name,
                                description.ifBlank { itemType.label },
                                itemType,
                                assetUrl,
                                "webp",
                                opts,
                                published,
                                false,
                                (displayOrder.toIntOrNull() ?: 100).coerceIn(0, 100_000),
                                (minVipTier.toIntOrNull() ?: 0).coerceIn(0, 10),
                                pickedUri
                            )
                            resetForm()
                        },
                        enabled = !saving && name.isNotBlank() && (pickedUri != null || assetUrl.trim().length >= 8),
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                        modifier = Modifier.weight(1f).testTag("admin_save_store_item_btn")
                    ) {
                        Text(if (editingId == null) "Upload & Publish to Store" else "Save Item Updates", fontWeight = FontWeight.Bold)
                    }
                    if (editingId != null) {
                        OutlinedButton(onClick = { resetForm() }) {
                            Text("Cancel", color = Color.White)
                        }
                    }
                }
            }
        }

        // Category Filter Row for Admin Library
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = filterType == null,
                        onClick = { filterType = null },
                        label = { Text("All (${items.size})", fontSize = 11.sp) }
                    )
                }
                items(VirtualItemType.primaryStoreTypes) { t ->
                    val cnt = items.count { it.resolvedType() == t }
                    FilterChip(
                        selected = filterType == t,
                        onClick = { filterType = if (filterType == t) null else t },
                        label = { Text("${t.label} ($cnt)", fontSize = 11.sp) }
                    )
                }
            }
        }

        if (filteredItems.isEmpty()) {
            item {
                AdminSectionCard(title = "Store Catalog Empty") {
                    Text(
                        "No items uploaded in this category yet. Upload an image/animation above to publish directly to the mobile store.",
                        color = AdminMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        items(filteredItems, key = { it.itemId }) { item ->
            val minPrice = item.startingPriceCoins()
            val status = item.resolvedStatus()
            val statusColor = when (status) {
                VirtualItemStatus.ACTIVE -> AdminEmerald
                VirtualItemStatus.INACTIVE -> AdminGold
                else -> AdminCrimson
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, if (status == VirtualItemStatus.ACTIVE) AdminBorder else statusColor.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AdminBg),
                        contentAlignment = Alignment.Center
                    ) {
                        VirtualAssetImage(
                            model = item.resolvedPreviewUrl(),
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#${item.displayOrder} ${item.name}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.itemId} • ${item.resolvedType().label}${if (item.minVipTier > 0) " • VIP ${item.minVipTier}+" else ""}",
                            color = AdminMuted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "From $minPrice Coins • ${status.uppercase()}",
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = {
                            editingId = item.itemId
                            name = item.name
                            description = item.description
                            itemType = item.resolvedType()
                            assetUrl = item.assetUrl
                            pickedUri = null
                            published = status == VirtualItemStatus.ACTIVE
                            displayOrder = item.displayOrder.toString()
                            minVipTier = item.minVipTier.toString()
                            price7d = (item.durationOptions.firstOrNull { it.durationDays == 7 }?.priceCoins
                                ?: item.durationOptions.firstOrNull()?.priceCoins ?: 1500L).toString()
                            price30d = (item.durationOptions.firstOrNull { it.durationDays == 30 }?.priceCoins
                                ?: item.durationOptions.getOrNull(1)?.priceCoins ?: 5000L).toString()
                            pricePerm = item.durationOptions.firstOrNull { it.durationDays == 0 }?.priceCoins?.toString().orEmpty()
                        },
                        modifier = Modifier.testTag("admin_edit_store_${item.itemId}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Store Item", tint = AdminGold)
                    }
                    if (status == VirtualItemStatus.ACTIVE) {
                        IconButton(
                            onClick = { onSetItemStatus(item, VirtualItemStatus.INACTIVE) },
                            modifier = Modifier.testTag("admin_deactivate_store_${item.itemId}")
                        ) {
                            Icon(Icons.Default.PauseCircle, contentDescription = "Deactivate Item", tint = AdminGold)
                        }
                    } else {
                        IconButton(
                            onClick = { onSetItemStatus(item, VirtualItemStatus.ACTIVE) },
                            modifier = Modifier.testTag("admin_activate_store_${item.itemId}")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Activate Item", tint = AdminEmerald)
                        }
                    }
                    if (status != VirtualItemStatus.REMOVED) {
                        IconButton(
                            onClick = { onSetItemStatus(item, VirtualItemStatus.REMOVED) },
                            modifier = Modifier.testTag("admin_remove_store_${item.itemId}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove From Store", tint = AdminCrimson)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LevelsAndVipAdminSection(
    levelConfig: LevelConfig,
    vipConfig: VipConfig,
    savingLevels: Boolean,
    savingVip: Boolean,
    onSaveLevelConfig: (LevelConfig, String) -> Unit,
    onSaveVipConfig: (VipConfig) -> Unit
) {
    var curveMult by remember(levelConfig.version) { mutableStateOf(levelConfig.curveMultiplier.toString()) }
    var rewardsEnabled by remember(levelConfig.version) { mutableStateOf(levelConfig.levelRewardsEnabled) }
    var editableTiers by remember(vipConfig) { mutableStateOf(vipConfig.tiers.sortedBy { it.tier }) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(title = "User Levels & Experience Requirements (v${levelConfig.version})") {
                Text(
                    "Current Level 1 XP: ${levelConfig.thresholds.getOrNull(1) ?: 100} • Max Lv.${levelConfig.thresholds.lastIndex}",
                    color = AdminGold,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                AdminNumberField("XP Curve Multiplier (1+)", curveMult, { curveMult = it }, "admin_level_multiplier")
                AdminToggleRow("Level-Up Rewards Enabled", rewardsEnabled) { rewardsEnabled = it }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val mult = (curveMult.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                        val scaled = LevelProgressionEngine.defaultWealthThresholds().mapIndexed { idx, base ->
                            if (idx == 0) 0L else (base * mult).coerceAtLeast(idx.toLong())
                        }
                        onSaveLevelConfig(
                            levelConfig.copy(
                                curveMultiplier = mult,
                                thresholds = scaled,
                                wealthThresholds = scaled,
                                levelRewardsEnabled = rewardsEnabled
                            ),
                            "Updated XP multiplier to ${mult}x"
                        )
                    },
                    enabled = !savingLevels,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                    modifier = Modifier.fillMaxWidth().testTag("admin_save_levels_btn")
                ) {
                    Text("Publish Level & XP Requirements", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            AdminSectionCard(title = "VIP 1–10 Tiers & Pricing (vipConfigs/current)") {
                editableTiers.forEachIndexed { idx, tier ->
                    var priceText by remember(tier.tier, tier.priceCoins) { mutableStateOf(tier.priceCoins.toString()) }
                    var daysText by remember(tier.tier, tier.durationDays) { mutableStateOf(tier.durationDays.toString()) }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AdminBg,
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("VIP ${tier.tier} — ${tier.name}", color = AdminGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                AdminToggleRow("Active", tier.enabled) { checked ->
                                    editableTiers = editableTiers.toMutableList().also { list ->
                                        list[idx] = tier.copy(enabled = checked)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    AdminNumberField("Coins", priceText, { v ->
                                        priceText = v
                                        v.toIntOrNull()?.let { parsed ->
                                            editableTiers = editableTiers.toMutableList().also { list ->
                                                list[idx] = list[idx].copy(priceCoins = parsed)
                                            }
                                        }
                                    }, "admin_vip_price_${tier.tier}")
                                }
                                Column(Modifier.weight(1f)) {
                                    AdminNumberField("Days", daysText, { v ->
                                        daysText = v
                                        v.toIntOrNull()?.let { parsed ->
                                            editableTiers = editableTiers.toMutableList().also { list ->
                                                list[idx] = list[idx].copy(durationDays = parsed)
                                            }
                                        }
                                    }, "admin_vip_days_${tier.tier}")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onSaveVipConfig(vipConfig.copy(tiers = editableTiers)) },
                    enabled = !savingVip,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                    modifier = Modifier.fillMaxWidth().testTag("admin_save_vip_btn")
                ) {
                    Text("Save & Sync All VIP Tiers", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun AnnouncementsAndAuditSection(
    announcements: List<OfficialAnnouncement>,
    versions: List<ConfigVersionEntry>,
    auditLogs: List<AdminAuditLog>,
    saving: Boolean,
    onSaveAnnouncement: (String?, String, String, String, String, Boolean) -> Unit,
    onDeleteAnnouncement: (OfficialAnnouncement) -> Unit,
    onRollbackVersion: (ConfigVersionEntry) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var actionTarget by remember { mutableStateOf("vip") }
    var active by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionCard(title = "Publish Official App Announcement") {
                AdminTextField("Announcement Title", title, { title = it }, "admin_ann_title")
                Spacer(Modifier.height(6.dp))
                AdminTextField("Announcement Message", body, { body = it }, "admin_ann_body")
                Spacer(Modifier.height(6.dp))
                AdminTextField("Deep Link Target (vip/store/ranking/reward)", actionTarget, { actionTarget = it }, "admin_ann_target")
                AdminToggleRow("Active Broadcast", active) { active = it }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onSaveAnnouncement(null, title, body, "Open", actionTarget, active)
                        title = ""; body = ""
                    },
                    enabled = !saving && title.isNotBlank() && body.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                    modifier = Modifier.fillMaxWidth().testTag("admin_publish_ann_btn")
                ) {
                    Text("Publish Official Announcement", fontWeight = FontWeight.Bold)
                }
            }
        }
        items(announcements, key = { it.id }) { ann ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ann.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text(ann.body, color = AdminMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onDeleteAnnouncement(ann) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Announcement", tint = AdminCrimson)
                    }
                }
            }
        }
        item {
            AdminSectionCard(title = "Configuration Version History & Rollback (${versions.size})") {
                if (versions.isEmpty()) {
                    Text("No version snapshots yet.", color = AdminMuted, fontSize = 12.sp)
                } else {
                    versions.take(10).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("v${entry.version} • ${entry.domain}", color = AdminGold, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                Text(entry.summary, color = Color.White, fontSize = 11.5.sp, maxLines = 2)
                                Text("By ${entry.actorName}", color = AdminMuted, fontSize = 10.5.sp)
                            }
                            if (entry.domain == "economy_settings" && entry.previousJson.isNotBlank()) {
                                IconButton(onClick = { onRollbackVersion(entry) }) {
                                    Icon(Icons.Default.Restore, contentDescription = "Rollback", tint = AdminGold)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            AdminSectionCard(title = "Immutable Admin Audit Log (${auditLogs.size})") {
                if (auditLogs.isEmpty()) {
                    Text("No audit entries yet.", color = AdminMuted, fontSize = 12.sp)
                } else {
                    auditLogs.take(12).forEach { log ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text("${log.actionType} • ${log.adminName}", color = AdminEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(log.summary, color = Color.White, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ServerSyncAdminSection(
    isCeo: Boolean,
    saving: Boolean,
    onRefreshAllLevels: () -> Unit,
    onSweepStaleRooms: () -> Unit,
    onResetAllCoins: (excludeCeo: Boolean) -> Unit
) {
    var excludeCeo by remember { mutableStateOf(true) }
    var showCoinResetConfirm by remember { mutableStateOf(false) }
    var confirmPhrase by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isCeo) {
            item {
                AdminSectionCard(title = "Owner / CEO Exclusive Controls") {
                    Text(
                        text = "Only the verified LALA LIVE Owner/CEO can run server-wide synchronization and global coin resets.",
                        color = AdminCrimson,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            return@LazyColumn
        }

        item {
            AdminSectionCard(title = "Sync All Accounts' Levels & Public Profiles") {
                Text(
                    text = "Recalculates authoritative Wealth, Charm, and Streaming levels across ALL registered accounts (including older accounts) and mirrors them to public profiles & badges.",
                    color = AdminMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onRefreshAllLevels,
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_refresh_all_levels_btn")
                ) {
                    if (saving) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Refresh All Accounts' Levels & Profiles", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            AdminSectionCard(title = "Live Broadcast Health & Ghost Room Cleanup") {
                Text(
                    text = "Scans all active liveRooms and automatically closes disconnected/stale rooms whose host heartbeat has expired so Explore & Live lists stay 100% accurate.",
                    color = AdminMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onSweepStaleRooms,
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_sweep_stale_rooms_btn")
                ) {
                    Text("Close Stale / Ghost Live Rooms", color = AdminBg, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        item {
            AdminSectionCard(title = "Danger Zone: Global Coin Balance Reset (0 Coins)") {
                Text(
                    text = "Resets coinsBalance and coin wallet availableBalance to 0 across ALL user accounts in Firestore. Every execution is permanently logged in Admin Audit Logs.",
                    color = AdminCrimson,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Exclude CEO / Owner Account", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Keep your own CEO coin balance untouched", color = AdminMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = excludeCeo,
                        onCheckedChange = { excludeCeo = it },
                        modifier = Modifier.testTag("admin_global_reset_exclude_ceo_switch")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        confirmPhrase = ""
                        showCoinResetConfirm = true
                    },
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_global_coin_reset_btn")
                ) {
                    Text("Reset All Users' Coins to 0", color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    if (showCoinResetConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCoinResetConfirm = false },
            containerColor = AdminCardBg,
            titleContentColor = AdminCrimson,
            textContentColor = Color.White,
            title = {
                Text("Confirm Global Coin Reset", fontWeight = FontWeight.ExtraBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (excludeCeo) {
                            "This will set coins to 0 for ALL users (excluding your CEO account). This cannot be undone."
                        } else {
                            "This will set coins to 0 for ALL users INCLUDING your CEO account. This cannot be undone."
                        },
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Type RESET below to confirm:",
                        color = AdminGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = confirmPhrase,
                        onValueChange = { confirmPhrase = it },
                        singleLine = true,
                        placeholder = { Text("RESET", color = AdminMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AdminCrimson,
                            unfocusedBorderColor = AdminBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_global_reset_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCoinResetConfirm = false
                        onResetAllCoins(excludeCeo)
                    },
                    enabled = confirmPhrase.trim().equals("RESET", ignoreCase = true) && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                    modifier = Modifier.testTag("admin_global_reset_confirm_btn")
                ) {
                    Text("Confirm Reset", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showCoinResetConfirm = false }) {
                    Text("Cancel", color = AdminMuted)
                }
            }
        )
    }
}


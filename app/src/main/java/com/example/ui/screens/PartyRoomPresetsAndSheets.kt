package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.ui.components.LalaCrownArtwork
import com.example.ui.components.resolveLalaImageModel

// --- PARTY ROOM BACKGROUND, SEAT MODE CODEC & PRE-LIVE SETUP SHEETS ---

data class PartyRoomDecodedTheme(
    val backgroundKey: String = "velvet",
    val customBackgroundUrl: String? = null,
    val seatMode: String = "voice", // "voice" | "video" | "voice_video"
    val videoSeatCount: Int = 0
)

object PartyRoomConfigCodec {
    fun encode(
        backgroundKey: String,
        customBackgroundUrl: String?,
        seatMode: String,
        videoSeatCount: Int
    ): String {
        val cleanBg = if (!customBackgroundUrl.isNullOrBlank()) {
            "url:${customBackgroundUrl.trim()}"
        } else {
            backgroundKey.ifBlank { "velvet" }
        }
        val cleanMode = when (seatMode) {
            "video", "voice_video" -> seatMode
            else -> "voice"
        }
        return "pbg:$cleanBg|mode:$cleanMode|vc:${videoSeatCount.coerceIn(0, 14)}"
    }

    fun decode(roomTheme: String?, videoParty: Boolean): PartyRoomDecodedTheme {
        val raw = roomTheme.orEmpty().trim()
        if (raw.startsWith("pbg:")) {
            val parts = raw.split("|")
            val bgPart = parts.firstOrNull { it.startsWith("pbg:") }?.removePrefix("pbg:").orEmpty()
            val modePart = parts.firstOrNull { it.startsWith("mode:") }?.removePrefix("mode:").orEmpty()
            val vcPart = parts.firstOrNull { it.startsWith("vc:") }?.removePrefix("vc:")?.toIntOrNull() ?: 0
            val isUrl = bgPart.startsWith("url:")
            val customUrl = if (isUrl) bgPart.removePrefix("url:").takeIf { it.isNotBlank() } else null
            val bgKey = if (isUrl) "custom" else bgPart.ifBlank { "velvet" }
            val resolvedMode = when (modePart) {
                "video", "voice_video", "voice" -> modePart
                else -> if (videoParty) "video" else "voice"
            }
            return PartyRoomDecodedTheme(
                backgroundKey = bgKey,
                customBackgroundUrl = customUrl,
                seatMode = resolvedMode,
                videoSeatCount = vcPart
            )
        }
        val legacyKey = when (raw) {
            "Royal Champagne" -> "champagne_club"
            "Neon Violet Club" -> "music_stage"
            "Aurora Galaxy" -> "aurora_night"
            "Midnight Emerald" -> "royal_emerald"
            else -> "velvet"
        }
        return PartyRoomDecodedTheme(
            backgroundKey = legacyKey,
            customBackgroundUrl = null,
            seatMode = if (videoParty) "video" else "voice",
            videoSeatCount = if (videoParty) 6 else 0
        )
    }

    fun seatSupportsVideo(room: LiveRoom, seatNumber: Int): Boolean {
        val decoded = decode(room.roomTheme, room.videoParty)
        return when (decoded.seatMode) {
            "video" -> true
            "voice_video" -> seatNumber <= decoded.videoSeatCount.coerceAtLeast(2)
            else -> false
        }
    }
}

data class PartyBackgroundPreset(
    val id: String,
    val title: String,
    val badge: String,
    @DrawableRes val drawableRes: Int? = null,
    val fallbackColors: List<Color> = listOf(Color(0xFF2B0B2A), Color(0xFF14071A))
)

object PartyRoomCatalogs {
    val partyTags = listOf(
        "Emotional Share",
        "Music Party",
        "Gossip",
        "Singing",
        "Make Friends",
        "Games",
        "Chatting"
    )

    val backgroundPresets = listOf(
        PartyBackgroundPreset(
            id = "velvet",
            title = "Royal Velvet",
            badge = "Free",
            drawableRes = R.drawable.img_party_bg_velvet_1796233035312,
            fallbackColors = listOf(Color(0xFF3A0E24), Color(0xFF1A0714))
        ),
        PartyBackgroundPreset(
            id = "tiger_vip",
            title = "VIP Tiger",
            badge = "Lv.5",
            drawableRes = R.drawable.img_party_bg_tiger_vip_1796233038153,
            fallbackColors = listOf(Color(0xFF332009), Color(0xFF140C04))
        ),
        PartyBackgroundPreset(
            id = "couple_vip",
            title = "VIP Lounge",
            badge = "Lv.6",
            drawableRes = R.drawable.img_party_bg_couple_vip_1796233038311,
            fallbackColors = listOf(Color(0xFF351328), Color(0xFF170815))
        ),
        PartyBackgroundPreset(
            id = "music_stage",
            title = "Music Stage",
            badge = "Lv.7",
            drawableRes = R.drawable.img_party_bg_music_stage_1796233040395,
            fallbackColors = listOf(Color(0xFF2E105E), Color(0xFF100626))
        ),
        PartyBackgroundPreset(
            id = "aurora_night",
            title = "Aurora Sky",
            badge = "Lv.8",
            drawableRes = null,
            fallbackColors = listOf(Color(0xFF0E294B), Color(0xFF1B1046), Color(0xFF0A061C))
        ),
        PartyBackgroundPreset(
            id = "champagne_club",
            title = "Gold Club",
            badge = "Lv.10",
            drawableRes = null,
            fallbackColors = listOf(Color(0xFF3E260C), Color(0xFF211208), Color(0xFF0E0804))
        ),
        PartyBackgroundPreset(
            id = "royal_emerald",
            title = "Emerald VIP",
            badge = "Lv.12",
            drawableRes = null,
            fallbackColors = listOf(Color(0xFF09362B), Color(0xFF0B1C2F), Color(0xFF060C18))
        ),
        PartyBackgroundPreset(
            id = "rose_palace",
            title = "Rose Palace",
            badge = "Lv.15",
            drawableRes = null,
            fallbackColors = listOf(Color(0xFF4C1136), Color(0xFF240929), Color(0xFF100417))
        )
    )
}

data class PartySeatOption(
    val mode: String, // "voice" | "video" | "voice_video"
    val totalSeats: Int,
    val videoSeats: Int = 0,
    val label: String = "$totalSeats People"
)

object PartySeatModeOptions {
    val voiceOptions = listOf(6, 7, 8, 9, 10, 12, 15, 16, 18, 25).map {
        PartySeatOption(mode = "voice", totalSeats = it, videoSeats = 0, label = "$it People")
    }
    val videoOptions = listOf(3, 4, 5, 6, 9).map {
        PartySeatOption(mode = "video", totalSeats = it, videoSeats = it, label = "$it People")
    }
    val hybridOptions = listOf(
        PartySeatOption(mode = "voice_video", totalSeats = 6, videoSeats = 2, label = "6 People"),
        PartySeatOption(mode = "voice_video", totalSeats = 8, videoSeats = 4, label = "8 People"),
        PartySeatOption(mode = "voice_video", totalSeats = 10, videoSeats = 2, label = "10 People"),
        PartySeatOption(mode = "voice_video", totalSeats = 10, videoSeats = 6, label = "10 People"),
        PartySeatOption(mode = "voice_video", totalSeats = 12, videoSeats = 4, label = "12 People"),
        PartySeatOption(mode = "voice_video", totalSeats = 14, videoSeats = 6, label = "14 People")
    )
}

@Composable
fun PartyRoomBackgroundLayer(
    roomTheme: String?,
    videoParty: Boolean,
    modifier: Modifier = Modifier
) {
    val decoded = remember(roomTheme, videoParty) {
        PartyRoomConfigCodec.decode(roomTheme, videoParty)
    }
    val preset = remember(decoded.backgroundKey) {
        PartyRoomCatalogs.backgroundPresets.firstOrNull { it.id == decoded.backgroundKey }
            ?: PartyRoomCatalogs.backgroundPresets.first()
    }
    Box(modifier = modifier.fillMaxSize()) {
        val customModel = remember(decoded.customBackgroundUrl) {
            resolveLalaImageModel(decoded.customBackgroundUrl)
        }
        when {
            customModel != null -> {
                AsyncImage(
                    model = customModel,
                    contentDescription = "Custom party room background",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            preset.drawableRes != null -> {
                Image(
                    painter = painterResource(id = preset.drawableRes),
                    contentDescription = preset.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(preset.fallbackColors))
                )
            }
        }
        // Soft readability vignette so white HUD & seats always stay crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x6610051B), Color(0x3D12061E), Color(0xAA0D0418))
                    )
                )
        )
        // Party Mode ambient room lights: lightweight overhead stage beams & warm pulsing aurora glow
        PartyRoomAmbientStageLights(
            modifier = Modifier
                .fillMaxSize()
                .testTag("party_room_stage_lights")
        )
    }
}

@Composable
private fun PartyRoomAmbientStageLights(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "party_stage_lights")
    val sway by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_sway"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "light_pulse"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Left magenta-pink stage spotlight cone
        val leftBeam = Path().apply {
            moveTo(w * 0.12f, 0f)
            lineTo(w * (0.04f + sway * 0.05f), h * 0.62f)
            lineTo(w * (0.48f + sway * 0.08f), h * 0.56f)
            close()
        }
        drawPath(
            path = leftBeam,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFEC4899).copy(alpha = 0.28f * pulse),
                    Color(0xFFA855F7).copy(alpha = 0.10f * pulse),
                    Color.Transparent
                ),
                startY = 0f,
                endY = h * 0.62f
            )
        )

        // Right cyan-violet stage spotlight cone
        val rightBeam = Path().apply {
            moveTo(w * 0.88f, 0f)
            lineTo(w * (0.52f - sway * 0.08f), h * 0.56f)
            lineTo(w * (0.96f - sway * 0.05f), h * 0.62f)
            close()
        }
        drawPath(
            path = rightBeam,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.26f * pulse),
                    Color(0xFF8B5CF6).copy(alpha = 0.10f * pulse),
                    Color.Transparent
                ),
                startY = 0f,
                endY = h * 0.62f
            )
        )

        // Top-center warm golden crown glow over host & top seats
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFDE047).copy(alpha = 0.22f * pulse),
                    Color(0xFFC084FC).copy(alpha = 0.08f * pulse),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.06f),
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = Offset(w * 0.5f, h * 0.06f)
        )

        // Overhead party light fixture bulbs along the top stage rim
        val bulbColors = listOf(
            Color(0xFFFF66CC),
            Color(0xFFFDE047),
            Color(0xFF67E8F9),
            Color(0xFFC084FC),
            Color(0xFFFF66CC)
        )
        val bulbCount = bulbColors.size
        for (i in 0 until bulbCount) {
            val bx = w * (0.12f + i * (0.76f / (bulbCount - 1)))
            val by = h * 0.015f
            val color = bulbColors[i]
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.55f * pulse), Color.Transparent),
                    center = Offset(bx, by),
                    radius = w * 0.09f
                ),
                radius = w * 0.09f,
                center = Offset(bx, by)
            )
            drawCircle(
                color = color.copy(alpha = 0.9f),
                radius = w * 0.010f,
                center = Offset(bx, by)
            )
        }
    }
}

private val PartyPinkVioletGradient = listOf(Color(0xFFEC72F8), Color(0xFFA87BFF))

// --- 1. PARTY RULES AGREEMENT DIALOG (LALA LIVE BRANDED) ---

@Composable
fun PartyRulesAgreementDialog(
    onAgreed: () -> Unit,
    onDismiss: () -> Unit
) {
    var agreedChecked by remember { mutableStateOf(true) }
    val rules = remember {
        listOf(
            Triple("1", "Pornographic behaviour is strictly prohibited", "Any pornographic or vulgar content is strictly prohibited in the livestream room"),
            Triple("2", "Minors livestreaming is strictly prohibited", "Minors livestreaming is prohibited in the livestream room, and sexual abuse and sexual exploitation of minors is strictly prohibited"),
            Triple("3", "Disclosure of personal privacy is strictly prohibited", "It is strictly forbidden to leak your own or other people's privacy in the livestream room."),
            Triple("4", "Acts of terrorism are strictly prohibited", "Any discussion of violence and terrorist activities is strictly prohibited in the livestream room"),
            Triple("5", "Insults, provocations and confrontations are strictly prohibited", "Any verbal abuse, harassment, or hostile provocation is strictly prohibited in the livestream room")
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .heightIn(max = 560.dp)
                .testTag("party_rules_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFFFFCE6), Color.White, Color.White)
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(PartyPinkVioletGradient)),
                        contentAlignment = Alignment.Center
                    ) {
                        LalaCrownArtwork(modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = "LALA LIVE",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1F1633)
                    )
                }

                Text(
                    text = "Please abide by the rules of the public livestream room",
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F1633),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rules.forEachIndexed { idx, (num, headline, desc) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFF7CC),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFD43B)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(num, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3E2700))
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(headline, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F1633), lineHeight = 17.sp)
                                    Text(desc, fontSize = 11.5.sp, color = Color(0xFF473E57), lineHeight = 15.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, Color(0xFFDC2626), CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (idx) {
                                        0 -> Text("18+", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F1633))
                                        1 -> Text("18", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F1633))
                                        2 -> Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                        3 -> Icon(Icons.Default.Report, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                        else -> Icon(Icons.Default.Block, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { agreedChecked = !agreedChecked }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (agreedChecked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = "Agree to livestreamer rules",
                            tint = if (agreedChecked) Color(0xFFA855F7) else Color(0xFF9CA3AF),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "I have read and agreed to Livestreamer Agreement and Livestreamer Code of Conduct",
                            fontSize = 11.5.sp,
                            color = Color(0xFF6B7280),
                            lineHeight = 15.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            if (agreedChecked) Brush.horizontalGradient(PartyPinkVioletGradient)
                            else Brush.horizontalGradient(listOf(Color(0xFFD1D5DB), Color(0xFFD1D5DB)))
                        )
                        .clickable(enabled = agreedChecked, onClick = onAgreed)
                        .testTag("party_rules_agree_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "I have known and agreed",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

// --- 2. CHANGE ROOM COVER SHEET (3 TIMES / DAY LIMIT + ZERO-PERMISSION PHOTO PICKER) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeRoomCoverSheet(
    currentCoverUri: String?,
    dailyUploadsUsed: Int,
    onPickNewCover: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val remaining = (3 - dailyUploadsUsed).coerceAtLeast(0)
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingUri = uri
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Change room cover",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F1633)
            )
            Text(
                text = if (remaining > 0) {
                    "Number of changes left today: $remaining times"
                } else {
                    "Daily limit exceeded (0/3 left today). Resets tomorrow."
                },
                fontSize = 12.5.sp,
                color = if (remaining > 0) Color(0xFF6B7280) else Color(0xFFDC2626),
                fontWeight = if (remaining > 0) FontWeight.Normal else FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Box(
                modifier = Modifier
                    .size(164.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFFF5F3FF))
                    .border(1.5.dp, Color(0xFFD8B4FE), RoundedCornerShape(18.dp))
                    .clickable(enabled = remaining > 0) {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .testTag("change_cover_pick_tile"),
                contentAlignment = Alignment.Center
            ) {
                val displayModel: Any? = pendingUri ?: remember(currentCoverUri) { resolveLalaImageModel(currentCoverUri) }
                if (displayModel != null) {
                    AsyncImage(
                        model = displayModel,
                        contentDescription = "Room cover preview",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0x8816082C))
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Select from album", fontSize = 11.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Select from album", tint = Color(0xFF9333EA), modifier = Modifier.size(34.dp))
                        Text("Select from album", fontSize = 12.sp, color = Color(0xFF6B21A8), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = remaining > 0,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Color(0xFFC084FC)),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF9333EA), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Select from album", color = Color(0xFF7E22CE), fontWeight = FontWeight.SemiBold)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (remaining > 0 && pendingUri != null) Brush.horizontalGradient(PartyPinkVioletGradient)
                        else Brush.horizontalGradient(listOf(Color(0xFFE5E7EB), Color(0xFFE5E7EB)))
                    )
                    .clickable(enabled = remaining > 0 && pendingUri != null) {
                        pendingUri?.let {
                            onPickNewCover(it)
                            onDismiss()
                        }
                    }
                    .testTag("change_cover_confirm_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (remaining > 0) "Confirm" else "Daily Limit Reached",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (remaining > 0 && pendingUri != null) Color.White else Color(0xFF9CA3AF)
                )
            }
        }
    }
}

// --- 3. SELECT PARTY BACKGROUND SHEET (HD PRESETS + GALLERY UPLOAD) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectPartyBackgroundSheet(
    selectedBgKey: String,
    customBackgroundUrl: String?,
    onSelectPreset: (String) -> Unit,
    onUploadCustomBackground: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableStateOf("Level") }
    val bgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadCustomBackground(uri)
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Select party background",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F1633),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                listOf("Level", "My backpack").forEach { tab ->
                    val active = activeTab == tab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { activeTab = tab }
                    ) {
                        Text(
                            text = tab,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color(0xFF1F1633) else Color(0xFF9CA3AF)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(if (active) Color(0xFFA855F7) else Color.Transparent)
                        )
                    }
                }
            }

            if (activeTab == "Level") {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 310.dp)
                ) {
                    item(key = "upload_plus_tile") {
                        Box(
                            modifier = Modifier
                                .aspectRatio(0.74f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFF9FAFB))
                                .border(
                                    width = if (!customBackgroundUrl.isNullOrBlank()) 2.dp else 1.2.dp,
                                    color = if (!customBackgroundUrl.isNullOrBlank()) Color(0xFFA855F7) else Color(0xFFD8B4FE),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                .testTag("party_bg_upload_tile"),
                            contentAlignment = Alignment.Center
                        ) {
                            val customModel = remember(customBackgroundUrl) { resolveLalaImageModel(customBackgroundUrl) }
                            if (customModel != null) {
                                AsyncImage(
                                    model = customModel,
                                    contentDescription = "Custom gallery background",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFA855F7)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Add, contentDescription = "Upload gallery photo", tint = Color(0xFF9333EA), modifier = Modifier.size(28.dp))
                                    Text("Gallery", fontSize = 11.sp, color = Color(0xFF6B21A8), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    items(PartyRoomCatalogs.backgroundPresets, key = { it.id }) { preset ->
                        val selected = selectedBgKey == preset.id && customBackgroundUrl.isNullOrBlank()
                        Box(
                            modifier = Modifier
                                .aspectRatio(0.74f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (selected) 2.2.dp else 0.8.dp,
                                    color = if (selected) Color(0xFFA855F7) else Color(0xFFE5E7EB),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onSelectPreset(preset.id)
                                    onDismiss()
                                }
                                .testTag("party_bg_preset_${preset.id}")
                        ) {
                            if (preset.drawableRes != null) {
                                Image(
                                    painter = painterResource(id = preset.drawableRes),
                                    contentDescription = preset.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.verticalGradient(preset.fallbackColors))
                                )
                            }
                            // Top-left Level / Free pill
                            Surface(
                                shape = RoundedCornerShape(bottomEnd = 10.dp),
                                color = if (preset.badge == "Free") Color(0xCC9333EA) else Color(0xCC1F1633),
                                modifier = Modifier.align(Alignment.TopStart)
                            ) {
                                Text(
                                    text = preset.badge,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (preset.badge == "Free") Color.White else Color(0xFFFDE68A),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFA855F7)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color(0x88140624))
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.title,
                                    fontSize = 10.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Wallpaper, contentDescription = null, tint = Color(0xFFC4B5FD), modifier = Modifier.size(40.dp))
                        Text("No backpack themes yet — upload your own photo below!", fontSize = 12.5.sp, color = Color(0xFF6B7280), textAlign = TextAlign.Center)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(PartyPinkVioletGradient))
                    .clickable {
                        bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .testTag("party_bg_upload_cta"),
                contentAlignment = Alignment.Center
            ) {
                Text("Upload background image", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

// --- 4. SEAT MODE SELECTOR SHEET (VOICE / VIDEO / VOICE & VIDEO UP TO 25 SEATS) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartySeatModeSheet(
    currentMode: String,
    currentSeatCount: Int,
    currentVideoSeats: Int,
    onConfirm: (mode: String, totalSeats: Int, videoSeats: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(currentMode.ifBlank { "voice" }) }
    var pickedOption by remember {
        mutableStateOf(
            PartySeatOption(
                mode = currentMode.ifBlank { "voice" },
                totalSeats = currentSeatCount,
                videoSeats = currentVideoSeats
            )
        )
    }

    val options = when (selectedTab) {
        "video" -> PartySeatModeOptions.videoOptions
        "voice_video" -> PartySeatModeOptions.hybridOptions
        else -> PartySeatModeOptions.voiceOptions
    }

    LaunchedEffect(selectedTab) {
        if (pickedOption.mode != selectedTab) {
            pickedOption = options.first()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Seat mode",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F1633),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            // Segmented 3-Tab Pill: Voice | Video | Voice & Video
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFF3F4F6),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    listOf(
                        "voice" to "Voice",
                        "video" to "Video",
                        "voice_video" to "Voice & Video"
                    ).forEach { (key, title) ->
                        val active = selectedTab == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (active) Color.White else Color.Transparent)
                                .clickable { selectedTab = key }
                                .padding(vertical = 8.dp)
                                .testTag("seat_mode_tab_$key"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color(0xFF1F1633) else Color(0xFF6B7280),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Visual Seat Layout Cards Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 280.dp)
            ) {
                items(options, key = { "${it.mode}_${it.totalSeats}_${it.videoSeats}" }) { opt ->
                    val isSelected = pickedOption.mode == opt.mode &&
                        pickedOption.totalSeats == opt.totalSeats &&
                        pickedOption.videoSeats == opt.videoSeats
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) Color(0xFFFAF5FF) else Color(0xFFF9FAFB),
                        border = BorderStroke(
                            width = if (isSelected) 1.6.dp else 1.dp,
                            color = if (isSelected) Color(0xFFA855F7) else Color(0xFFE5E7EB)
                        ),
                        modifier = Modifier
                            .clickable { pickedOption = opt }
                            .testTag("seat_option_${opt.mode}_${opt.totalSeats}_${opt.videoSeats}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SeatMiniDiagramPreview(option = opt, selected = isSelected)
                            Text(
                                text = opt.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color(0xFF7E22CE) else Color(0xFF374151)
                            )
                            if (opt.mode == "voice_video") {
                                Text(
                                    text = "${opt.videoSeats} Cam • ${opt.totalSeats - opt.videoSeats} Mic",
                                    fontSize = 9.5.sp,
                                    color = Color(0xFF6B7280)
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(PartyPinkVioletGradient))
                    .clickable {
                        onConfirm(pickedOption.mode, pickedOption.totalSeats, pickedOption.videoSeats)
                        onDismiss()
                    }
                    .testTag("seat_mode_confirm_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text("Confirm", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun SeatMiniDiagramPreview(option: PartySeatOption, selected: Boolean) {
    val activeFill = if (selected) Color(0xFFA855F7) else Color(0xFFD1D5DB)
    val videoFill = if (selected) Color(0xFFEC4899) else Color(0xFFBFC5D2)

    when (option.mode) {
        "video" -> {
            val cols = if (option.totalSeats <= 4) 2 else 3
            val rows = (option.totalSeats + cols - 1) / cols
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                var drawn = 0
                repeat(rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(cols) {
                            if (drawn < option.totalSeats) {
                                drawn++
                                Box(
                                    modifier = Modifier
                                        .size(width = 16.dp, height = 13.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(videoFill)
                                )
                            }
                        }
                    }
                }
            }
        }
        "voice_video" -> {
            val audioCount = (option.totalSeats - option.videoSeats).coerceAtLeast(0)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(option.videoSeats.coerceAtMost(4)) {
                        Box(
                            modifier = Modifier
                                .size(width = 14.dp, height = 12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(videoFill)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(audioCount.coerceAtMost(4)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(activeFill)
                        )
                    }
                }
            }
        }
        else -> {
            val cols = when {
                option.totalSeats <= 9 -> 3
                option.totalSeats <= 16 -> 4
                else -> 5
            }
            val dotSize = if (cols >= 5) 7.dp else 9.dp
            val capped = option.totalSeats.coerceAtMost(25)
            val rows = (capped + cols - 1) / cols
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                var drawn = 0
                repeat(rows.coerceAtMost(5)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        repeat(cols) {
                            if (drawn < capped) {
                                drawn++
                                Box(
                                    modifier = Modifier
                                        .size(dotSize)
                                        .clip(CircleShape)
                                        .background(activeFill)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- 5. IN-APP INVITE FRIENDS SHEET ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyInviteFriendsSheet(
    friends: List<PublicProfile>,
    onInvite: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var invitedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Invite friends",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1F1633),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            if (friends.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No friends online right now.", fontSize = 13.sp, color = Color(0xFF6B7280))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(friends, key = { it.userId }) { friend ->
                        val sent = friend.userId in invitedIds
                        val numericId = friend.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileThumbCircle(friend.avatarUri, friend.displayName, 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(friend.displayName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F1633), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("ID: $numericId", fontSize = 11.5.sp, color = Color(0xFF6B7280))
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (sent) Brush.horizontalGradient(listOf(Color(0xFFE5E7EB), Color(0xFFE5E7EB)))
                                        else Brush.horizontalGradient(PartyPinkVioletGradient)
                                    )
                                    .clickable(enabled = !sent) {
                                        invitedIds = invitedIds + friend.userId
                                        onInvite(friend)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                                    .testTag("party_invite_friend_${friend.userId}")
                            ) {
                                Text(
                                    text = if (sent) "Invited" else "Invite",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sent) Color(0xFF6B7280) else Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

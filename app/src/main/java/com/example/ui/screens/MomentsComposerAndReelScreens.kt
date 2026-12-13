package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.GiftCenterItem
import com.example.data.LalaCatalogs
import com.example.data.PublicProfile
import com.example.data.SquarePost
import com.example.ui.components.PoppoPalette
import com.example.ui.components.cleanNumericLalaId
import kotlinx.coroutines.delay

/**
 * Full-screen Poppo-style Post Moments composer.
 * Supports photos, videos, reels (via ReelRecorderStudioScreen), emoji, @mentions, #topics, and privacy sheet.
 */
internal fun createMomentCameraCaptureUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
    val file = File(dir, "moment_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostMomentsScreen(
    publicProfiles: List<PublicProfile>,
    initialMediaType: String = "text",
    initialPickedUris: List<Uri> = emptyList(),
    onPublish: (topic: String, content: String, mediaType: String, pickedUris: List<Uri>, visibility: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf("") }
    var selectedMediaType by remember(initialMediaType) { mutableStateOf(initialMediaType) } // text, image, video, reel
    var pickedUris by remember(initialPickedUris) { mutableStateOf(initialPickedUris) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var privacy by remember { mutableStateOf("public") } // public ("Everyone") or private ("Only me")
    var showMediaSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showMentionSheet by remember { mutableStateOf(false) }
    var showReelStudio by remember { mutableStateOf(false) }
    var previewComposerVideoUri by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            val existing = if (selectedMediaType == "image") pickedUris else emptyList()
            pickedUris = (existing + captured).distinct().take(3)
            selectedMediaType = "image"
        }
    }

    val launchCameraCapture: () -> Unit = {
        runCatching {
            val uri = createMomentCameraCaptureUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Unable to open camera on this device", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            Toast.makeText(context, "Camera permission is required to take a photo", Toast.LENGTH_SHORT).show()
        }
    }

    val openCameraWithPermission: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val existing = if (selectedMediaType == "image") pickedUris else emptyList()
            pickedUris = (existing + uris).distinct().take(3)
            selectedMediaType = "image"
        }
    }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val existing = if (selectedMediaType == "image") pickedUris else emptyList()
            pickedUris = (existing + uri).distinct().take(3)
            selectedMediaType = "image"
        }
    }

    val launchPhotoPicker: () -> Unit = {
        val remaining = if (selectedMediaType == "image") (3 - pickedUris.size).coerceAtLeast(1) else 3
        if (remaining <= 1) {
            singlePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUris = listOf(uri)
            selectedMediaType = "video"
        }
    }

    if (showReelStudio) {
        ReelRecorderStudioScreen(
            onVideoReady = { uri, musicLabel ->
                if (uri != null) {
                    pickedUris = listOf(uri)
                }
                selectedMediaType = "reel"
                if (musicLabel != null && !caption.contains(musicLabel)) {
                    caption = (caption + if (caption.isBlank()) "🎵 $musicLabel" else " 🎵 $musicLabel").take(3000)
                }
                showReelStudio = false
            },
            onBack = { showReelStudio = false }
        )
        return
    }

    val canPost = caption.isNotBlank() || pickedUris.isNotEmpty() || selectedMediaType == "reel"

    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart).testTag("post_moments_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PoppoPalette.InkDark)
                }
                Text(
                    text = "Post Moments",
                    color = PoppoPalette.InkDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(6.dp))

                // Media Grid Row (+ tile and selected previews)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(pickedUris) { uri ->
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PoppoPalette.ChipNeutralBg)
                        ) {
                            if (selectedMediaType == "video" || selectedMediaType == "reel") {
                                com.example.ui.components.LalaVideoThumbnailCard(
                                    videoSource = uri.toString(),
                                    badgeLabel = if (selectedMediaType == "reel") "REEL" else "VIDEO",
                                    playIconSize = 30.dp,
                                    onPlayClick = { previewComposerVideoUri = uri.toString() },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Selected media",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .clickable {
                                        pickedUris = pickedUris.filterNot { it == uri }
                                        if (pickedUris.isEmpty()) selectedMediaType = "text"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(12.dp))
                            }
                        }
                    }

                    if (pickedUris.isEmpty() && selectedMediaType == "reel") {
                        item {
                            Box(
                                modifier = Modifier
                                    .size(86.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFF4A3AF2), Color(0xFFFF5C8A)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                    Text("Reel Ready", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (pickedUris.size < 3) {
                        item {
                            Box(
                                modifier = Modifier
                                    .size(86.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF3F4F8))
                                    .border(1.dp, Color(0xFFE2E6F2), RoundedCornerShape(12.dp))
                                    .clickable { showMediaSheet = true }
                                    .testTag("moments_add_media_box"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        Icons.Default.AddPhotoAlternate,
                                        contentDescription = "Add photos or videos",
                                        tint = PoppoPalette.IndigoPill,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = if (pickedUris.isEmpty()) "Add Media" else "${pickedUris.size}/3",
                                        color = PoppoPalette.InkSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (pickedUris.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when (selectedMediaType) {
                            "video" -> "1 video attached • Ready to post"
                            "reel" -> "Reel attached • Ready to post"
                            else -> "${pickedUris.size} photo${if (pickedUris.size > 1) "s" else ""} attached • Ready to post"
                        },
                        color = PoppoPalette.IndigoPill,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Caption box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp, max = 180.dp)
                ) {
                    if (caption.isEmpty()) {
                        Text(
                            "Say something to record this moment...",
                            color = PoppoPalette.InkMuted,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = caption,
                        onValueChange = { if (it.length <= 3000) caption = it },
                        textStyle = TextStyle(color = PoppoPalette.InkDark, fontSize = 14.sp, lineHeight = 20.sp),
                        cursorBrush = SolidColor(PoppoPalette.IndigoPill),
                        modifier = Modifier.fillMaxSize().testTag("moments_caption_input")
                    )
                }

                Text(
                    text = "${caption.length}/3,000",
                    color = PoppoPalette.InkMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.align(Alignment.End)
                )

                Spacer(Modifier.height(10.dp))

                // Toolbar icons: Camera, Picture Gallery, Video Picker, Emoji, @, #
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ComposerToolIcon(Icons.Default.PhotoCamera, "Open camera") {
                        openCameraWithPermission()
                    }
                    ComposerToolIcon(Icons.Default.PhotoLibrary, "Choose photo") {
                        launchPhotoPicker()
                    }
                    ComposerToolIcon(Icons.Default.Videocam, "Choose video") {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                    ComposerToolIcon(Icons.Default.SentimentSatisfiedAlt, "Emoji") {
                        showEmojiBar = !showEmojiBar
                    }
                    ComposerToolIcon(Icons.Default.AlternateEmail, "Mention user") {
                        showMentionSheet = true
                    }
                    ComposerToolIcon(Icons.Default.Tag, "Topic tag") {
                        val nextTag = LalaCatalogs.squareTopics.firstOrNull { it != selectedTopic } ?: "#MySignatureMove"
                        selectedTopic = nextTag
                        if (!caption.contains(nextTag)) {
                            caption = (caption + if (caption.isBlank()) "$nextTag " else " $nextTag ").take(3000)
                        }
                    }
                }

                if (showEmojiBar) {
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("❤️", "🔥", "✨", "🎉", "🌹", "👑", "🎤", "💔", "😍", "🇵🇰", "💎", "🎵")) { em ->
                            Surface(
                                shape = CircleShape,
                                color = PoppoPalette.ChipNeutralBg,
                                modifier = Modifier.clickable { caption = (caption + em).take(3000) }
                            ) {
                                Text(em, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Quick topic pills matching Poppo screenshot
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LalaCatalogs.squareTopics.take(5)) { topic ->
                        val active = selectedTopic == topic
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) PoppoPalette.SoftIndigoBg else PoppoPalette.ChipNeutralBg,
                            border = if (active) BorderStroke(1.dp, PoppoPalette.IndigoPill.copy(alpha = 0.4f)) else null,
                            modifier = Modifier.clickable {
                                selectedTopic = if (active) "" else topic
                            }
                        ) {
                            Text(
                                text = topic,
                                color = if (active) PoppoPalette.IndigoPill else PoppoPalette.InkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = PoppoPalette.Hairline)

                // Privacy row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPrivacySheet = true }
                        .padding(vertical = 14.dp)
                        .testTag("moments_privacy_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            if (privacy == "public") Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            tint = PoppoPalette.InkSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = if (privacy == "public") "Everyone can view this post" else "Only me can view this post",
                            color = PoppoPalette.InkDark,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = PoppoPalette.InkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Bottom Post Button
            Button(
                onClick = {
                    val finalContent = caption.trim().ifBlank {
                        when (selectedMediaType) {
                            "reel" -> "Check out my new Moment Reel!"
                            "video" -> "Shared a new video moment"
                            else -> "Shared a photo moment"
                        }
                    }
                    onPublish(selectedTopic, finalContent, selectedMediaType, pickedUris, privacy)
                    onBack()
                },
                enabled = canPost,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PoppoPalette.IndigoPill,
                    disabledContainerColor = Color(0xFFBFC4F8),
                    contentColor = Color.White,
                    disabledContentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .height(46.dp)
                    .testTag("moments_submit_post_btn")
            ) {
                Text("Post", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    previewComposerVideoUri?.let { vUri ->
        com.example.ui.components.LalaFullScreenVideoDialog(
            videoUrl = vUri,
            title = "Video Preview",
            onDismiss = { previewComposerVideoUri = null }
        )
    }

    // Bottom Sheet: Add photos / Add videos / Cancel
    if (showMediaSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMediaSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Take photo (Camera)",
                    color = PoppoPalette.InkDark,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMediaSheet = false
                            openCameraWithPermission()
                        }
                        .padding(vertical = 15.dp)
                )
                HorizontalDivider(color = PoppoPalette.Hairline)
                Text(
                    text = "Add photos",
                    color = PoppoPalette.InkDark,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMediaSheet = false
                            launchPhotoPicker()
                        }
                        .padding(vertical = 15.dp)
                )
                HorizontalDivider(color = PoppoPalette.Hairline)
                Text(
                    text = "Add videos / Reels",
                    color = PoppoPalette.InkDark,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMediaSheet = false
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }
                        .padding(vertical = 15.dp)
                )
                HorizontalDivider(color = PoppoPalette.Hairline)
                Text(
                    text = "Record Reel Studio",
                    color = PoppoPalette.IndigoPill,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMediaSheet = false
                            showReelStudio = true
                        }
                        .padding(vertical = 15.dp)
                )
                HorizontalDivider(thickness = 6.dp, color = PoppoPalette.PageBg)
                Text(
                    text = "Cancel",
                    color = PoppoPalette.InkSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showMediaSheet = false }
                        .padding(vertical = 15.dp)
                )
            }
        }
    }

    // Bottom Sheet: Privacy settings (Everyone / Only me)
    if (showPrivacySheet) {
        ModalBottomSheet(
            onDismissRequest = { showPrivacySheet = false },
            containerColor = PoppoPalette.PageBg,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Privacy settings",
                        color = PoppoPalette.InkDark,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        tint = PoppoPalette.InkSecondary,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(20.dp)
                            .clickable { showPrivacySheet = false }
                    )
                }
                Text("Who can view this post?", color = PoppoPalette.InkSecondary, fontSize = 12.5.sp)
                Surface(shape = RoundedCornerShape(14.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    privacy = "public"
                                    showPrivacySheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Everyone", color = PoppoPalette.InkDark, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            if (privacy == "public") {
                                Icon(Icons.Default.Check, contentDescription = null, tint = PoppoPalette.IndigoPill, modifier = Modifier.size(20.dp))
                            }
                        }
                        HorizontalDivider(color = PoppoPalette.Hairline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    privacy = "private"
                                    showPrivacySheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Only me", color = PoppoPalette.InkDark, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            if (privacy == "private") {
                                Icon(Icons.Default.Check, contentDescription = null, tint = PoppoPalette.IndigoPill, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Mention User Sheet
    if (showMentionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMentionSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Mention a Lala Live User", color = PoppoPalette.InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(publicProfiles.take(25), key = { it.userId }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    caption = (caption + " @${user.displayName} ").take(3000)
                                    showMentionSheet = false
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(user.displayName, color = PoppoPalette.InkDark, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Text("ID ${cleanNumericLalaId(user.lalaId)}", color = PoppoPalette.InkMuted, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerToolIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFF3F4F8))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = PoppoPalette.InkDark, modifier = Modifier.size(18.dp))
    }
}

/**
 * Sleek Poppo-style Reel / Video Recorder & Upload Studio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelRecorderStudioScreen(
    onVideoReady: (Uri?, String?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var maxDuration by remember { mutableIntStateOf(60) } // 15 or 60
    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var flashOn by remember { mutableStateOf(false) }
    var beautyOn by remember { mutableStateOf(true) }
    var frontCamera by remember { mutableStateOf(true) }
    var activeFilter by remember { mutableStateOf("Natural") }
    var selectedMusic by remember { mutableStateOf<String?>(null) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var showUploadTip by remember { mutableStateOf(true) }
    var bottomMode by remember { mutableIntStateOf(0) } // 0 Video, 1 Inspiration

    val uploadVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onVideoReady(uri, selectedMusic)
        }
    }

    LaunchedEffect(isRecording, maxDuration) {
        if (isRecording) {
            while (isRecording && elapsedSeconds < maxDuration) {
                delay(1000)
                elapsedSeconds++
            }
            if (elapsedSeconds >= maxDuration) {
                isRecording = false
                onVideoReady(null, selectedMusic ?: "Lala Reel ${maxDuration}s")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF141226), Color(0xFF201A36), Color(0xFF0D0E14))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar: Back + Add Music pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier.clickable { showMusicSheet = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(
                        text = selectedMusic ?: "Add music",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(38.dp))
        }

        // Center live studio viewfinder indicator
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isRecording) {
                Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFFE53935)) {
                    Text(
                        text = String.format("● REC 00:%02d / 00:%02d", elapsedSeconds, maxDuration),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            } else {
                Text(
                    text = "${if (frontCamera) "Front" else "Rear"} Camera • $activeFilter${if (beautyOn) " • Beauty" else ""}",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.5.sp
                )
            }
        }

        // Right vertical controls: Flip, Flash, Beauty, Prop, Filters
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 64.dp, end = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioSideTool(Icons.Default.Cameraswitch, "Flip", false) { frontCamera = !frontCamera }
            StudioSideTool(if (flashOn) Icons.Default.FlashOn else Icons.Default.FlashOff, if (flashOn) "Flash On" else "Flash Off", flashOn) { flashOn = !flashOn }
            StudioSideTool(Icons.Default.FaceRetouchingNatural, "Beauty", beautyOn) { beautyOn = !beautyOn }
            StudioSideTool(Icons.Default.AutoAwesome, "Prop", false) {
                activeFilter = if (activeFilter == "Sparkle") "Natural" else "Sparkle"
            }
            StudioSideTool(Icons.Default.FilterVintage, "Filters", activeFilter != "Natural") {
                val list = listOf("Natural", "Warm Glow", "Neon", "Soft Pink")
                activeFilter = list[(list.indexOf(activeFilter) + 1) % list.size]
            }
        }

        // Bottom controls area
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Optional Poppo "Upload your video here" helper tooltip
            if (showUploadTip) {
                Button(
                    onClick = { showUploadTip = false },
                    colors = ButtonDefaults.buttonColors(containerColor = PoppoPalette.IndigoPill),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Got it", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 42.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Upload your video here", color = PoppoPalette.InkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("🎬", fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Duration selector: 15s | 60s
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(15, 60).forEach { sec ->
                    val selected = maxDuration == sec
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                        modifier = Modifier.clickable { maxDuration = sec }
                    ) {
                        Text(
                            text = "${sec}s",
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Record button + Upload Video button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                // Big Red Record Button
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .padding(6.dp)
                        .clip(if (isRecording) RoundedCornerShape(14.dp) else CircleShape)
                        .background(Color(0xFFDC2B44))
                        .clickable {
                            if (isRecording) {
                                isRecording = false
                                onVideoReady(null, selectedMusic ?: "Lala Reel ${elapsedSeconds.coerceAtLeast(3)}s")
                            } else {
                                elapsedSeconds = 0
                                isRecording = true
                            }
                        }
                        .testTag("reel_record_btn")
                )

                // Right: Upload Video button
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clickable {
                            uploadVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }
                        .testTag("reel_upload_video_btn"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = "Upload Video", tint = PoppoPalette.InkDark, modifier = Modifier.size(22.dp))
                    }
                    Text("Upload Video", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.height(18.dp))

            // Bottom mode selector: Video | Inspiration
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                listOf("Video", "Inspiration").forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        color = if (bottomMode == idx) Color.White else Color.White.copy(alpha = 0.55f),
                        fontSize = 13.5.sp,
                        fontWeight = if (bottomMode == idx) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.clickable { bottomMode = idx }
                    )
                }
            }
        }
    }

    if (showMusicSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMusicSheet = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select Reel Soundtrack", color = PoppoPalette.InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                listOf("Lala Starlight Beat", "Midnight Qawwali Remix", "Poppo Dance Groove", "Acoustic Sunset", "Party Bass Drop").forEach { track ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedMusic == track) PoppoPalette.SoftIndigoBg else PoppoPalette.PageBg,
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedMusic = track
                            showMusicSheet = false
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = PoppoPalette.IndigoPill, modifier = Modifier.size(18.dp))
                                Text(track, color = PoppoPalette.InkDark, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            if (selectedMusic == track) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = PoppoPalette.IndigoPill, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSideTool(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) Color(0xFFFFD54F) else Color.White,
            modifier = Modifier.size(23.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Compact light M3 Bottom Sheet for sending real Coins/Gifts directly on a Moment Post.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostGiftBottomSheet(
    post: SquarePost,
    gifts: List<GiftCenterItem>,
    myCoins: Long,
    isSendingGift: Boolean = false,
    onSendGift: (GiftCenterItem, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGift by remember(gifts) { mutableStateOf(gifts.firstOrNull { it.enabled }) }
    var quantity by remember { mutableIntStateOf(1) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Send Gift to ${post.authorName}", color = PoppoPalette.InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Your Balance: $myCoins Coins", color = PoppoPalette.InkSecondary, fontSize = 11.5.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = PoppoPalette.InkMuted)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.heightIn(max = 220.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(gifts.filter { it.enabled }, key = { it.id }) { gift ->
                    val chosen = selectedGift?.id == gift.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (chosen) PoppoPalette.SoftIndigoBg else PoppoPalette.PageBg,
                        border = if (chosen) BorderStroke(1.5.dp, PoppoPalette.IndigoPill) else null,
                        modifier = Modifier.clickable { selectedGift = gift }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(gift.emoji, fontSize = 24.sp)
                            Text(gift.name, color = PoppoPalette.InkDark, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("🪙 ${gift.coinCost}", color = Color(0xFFD9820B), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 5, 10, 99).forEach { q ->
                        val active = quantity == q
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) PoppoPalette.IndigoPill else PoppoPalette.ChipNeutralBg,
                            modifier = Modifier.clickable { quantity = q }
                        ) {
                            Text(
                                "x$q",
                                color = if (active) Color.White else PoppoPalette.InkDark,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        if (!isSendingGift) {
                            selectedGift?.let { g ->
                                onSendGift(g, quantity)
                            }
                        }
                    },
                    enabled = selectedGift != null && !isSendingGift,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PoppoPalette.IndigoPill),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    modifier = Modifier.height(38.dp).testTag("post_gift_confirm_btn")
                ) {
                    if (isSendingGift) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        val total = (selectedGift?.coinCost ?: 0) * quantity
                        Text("Send ($total 🪙)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * In-App Share Post Bottom Sheet: share a Moment to any registered Lala Live user (1 counted share per UID).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppSharePostBottomSheet(
    currentUid: String,
    publicProfiles: List<PublicProfile>,
    onShareToUser: (PublicProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val candidates = remember(publicProfiles, search, currentUid) {
        publicProfiles
            .filter { it.userId != currentUid }
            .filter { p ->
                search.isBlank() ||
                    p.displayName.contains(search, ignoreCase = true) ||
                    cleanNumericLalaId(p.lalaId).contains(search, ignoreCase = true)
            }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Share Moment to Lala Live Users", color = PoppoPalette.InkDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PoppoPalette.ChipNeutralBg)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = PoppoPalette.InkMuted, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (search.isEmpty()) Text("Search user ID or name...", color = PoppoPalette.InkMuted, fontSize = 12.5.sp)
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        textStyle = TextStyle(color = PoppoPalette.InkDark, fontSize = 12.5.sp),
                        cursorBrush = SolidColor(PoppoPalette.IndigoPill),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (candidates.isEmpty()) {
                Text("No registered users found.", color = PoppoPalette.InkMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(candidates, key = { it.userId }) { user ->
                        Surface(shape = RoundedCornerShape(12.dp), color = PoppoPalette.PageBg, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier.size(36.dp).clip(CircleShape).background(PoppoPalette.SoftIndigoBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(user.displayName.take(1).uppercase(), color = PoppoPalette.IndigoPill, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    }
                                    Column {
                                        Text(user.displayName, color = PoppoPalette.InkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("ID ${cleanNumericLalaId(user.lalaId)}", color = PoppoPalette.InkMuted, fontSize = 11.sp)
                                    }
                                }
                                Button(
                                    onClick = {
                                        onShareToUser(user)
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PoppoPalette.IndigoPill),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Send", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

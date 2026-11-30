package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import android.util.LruCache
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private data class VideoPreviewMeta(
    val thumbnail: Bitmap?,
    val durationMs: Long
)

/**
 * Memory-bounded LRU cache for extracted video thumbnails (max 16 small thumbnails ~4 MB total)
 * so scrolling Moments, Profile, and Chat video cards never spikes RAM or causes OOM.
 */
private object VideoThumbnailCache {
    private const val TAG = "VideoThumbnailCache"
    private val cache = object : LruCache<String, VideoPreviewMeta>(16) {}

    suspend fun load(context: Context, source: String): VideoPreviewMeta = withContext(Dispatchers.IO) {
        if (source.isBlank()) return@withContext VideoPreviewMeta(null, 0L)
        cache.get(source)?.let { cached ->
            if (cached.thumbnail == null || !cached.thumbnail.isRecycled) {
                return@withContext cached
            }
        }
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        var durationMs = 0L
        try {
            if (source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true)) {
                retriever.setDataSource(source, HashMap())
            } else {
                retriever.setDataSource(context.applicationContext, Uri.parse(source))
            }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val rawFrame = retriever.getFrameAtTime(
                500_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.frameAtTime
            if (rawFrame != null) {
                val (tw, th) = com.example.core.SafeBitmapLoader.computeTargetDimensions(
                    rawFrame.width,
                    rawFrame.height,
                    640
                )
                frame = if (tw != rawFrame.width || th != rawFrame.height) {
                    val scaled = Bitmap.createScaledBitmap(rawFrame, tw, th, true)
                    if (scaled !== rawFrame) rawFrame.recycle()
                    scaled
                } else {
                    rawFrame
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Video thumbnail extraction skipped for $source: ${t.message}")
        } finally {
            runCatching { retriever.release() }
        }
        val result = VideoPreviewMeta(thumbnail = frame, durationMs = durationMs)
        cache.put(source, result)
        result
    }
}

fun formatVideoDurationMs(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSeconds = (ms / 1000L).coerceAtLeast(1L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return "%d:%02d".format(mins, secs)
}

/**
 * Displays a real video frame thumbnail + duration badge + glowing Play button for uploaded
 * or locally picked videos (Moments, Reels, Profile posts, Chat video messages).
 */
@Composable
fun LalaVideoThumbnailCard(
    videoSource: String?,
    badgeLabel: String = "VIDEO",
    modifier: Modifier = Modifier,
    playIconSize: Dp = 48.dp,
    onPlayClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val safeSource = videoSource?.trim().orEmpty()
    val meta by produceState<VideoPreviewMeta?>(initialValue = null, key1 = safeSource) {
        value = if (safeSource.isNotBlank()) {
            VideoThumbnailCache.load(context, safeSource)
        } else {
            VideoPreviewMeta(null, 0L)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A1133), Color(0xFF391D6E), Color(0xFF180C2B))
                )
            )
            .then(
                if (onPlayClick != null && safeSource.isNotBlank()) {
                    Modifier.clickable(onClick = onPlayClick)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val thumb = meta?.thumbnail
        if (thumb != null && !thumb.isRecycled) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = "Video preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle dark scrim so Play button & badges remain crisp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x33000000), Color(0x1A000000), Color(0x77000000))
                        )
                    )
            )
        } else if (meta == null && safeSource.isNotBlank()) {
            CircularProgressIndicator(
                color = LalaLuxuryColors.GoldBright,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Default.Videocam,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Play button overlay
        if (safeSource.isNotBlank()) {
            Box(
                modifier = Modifier
                    .size(playIconSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.5.dp, LalaLuxuryColors.GoldBright.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(playIconSize * 0.62f)
                )
            }
        }

        // Top-left VIDEO / REEL badge
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.62f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = badgeLabel,
                color = LalaLuxuryColors.GoldBright,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
            )
        }

        // Bottom-right duration badge
        val durLabel = formatVideoDurationMs(meta?.durationMs ?: 0L)
        if (durLabel.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = durLabel,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Full-screen native video player dialog supporting Firebase Cloud Storage HTTPS MP4/WebM streams
 * and local content:// URIs with Play/Pause, Mute/Unmute, Seek bar, Buffering spinner, and Retry.
 */
@Composable
fun LalaFullScreenVideoDialog(
    videoUrl: String,
    title: String = "Video",
    onDismiss: () -> Unit
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember { mutableIntStateOf(0) }
    var sliderDragging by remember { mutableStateOf(false) }
    var sliderProgress by remember { mutableFloatStateOf(0f) }
    var retryNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(isPrepared, isPlaying, sliderDragging) {
        while (isActive && isPrepared) {
            val vv = videoViewRef
            if (vv != null && !sliderDragging) {
                val pos = runCatching { vv.currentPosition }.getOrDefault(currentPosMs)
                val dur = runCatching { vv.duration }.getOrDefault(totalDurationMs)
                currentPosMs = pos.coerceAtLeast(0)
                if (dur > 0) {
                    totalDurationMs = dur
                    sliderProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            mediaPlayerRef = null
            videoViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Native VideoView with proper lifecycle & error handling
            androidx.compose.runtime.key(videoUrl, retryNonce) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            videoViewRef = this
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                mp.isLooping = true
                                val vol = if (isMuted) 0f else 1f
                                runCatching { mp.setVolume(vol, vol) }
                                totalDurationMs = mp.duration.coerceAtLeast(0)
                                isPrepared = true
                                errorMsg = null
                                start()
                                isPlaying = true
                            }
                            setOnCompletionListener {
                                isPlaying = false
                            }
                            setOnErrorListener { _, what, extra ->
                                Log.e("LalaVideoPlayer", "Playback error what=$what extra=$extra url=$videoUrl")
                                isPrepared = false
                                isPlaying = false
                                errorMsg = "Unable to play this video right now. Check your internet connection and tap Retry."
                                true
                            }
                            runCatching {
                                setVideoURI(Uri.parse(videoUrl))
                            }.onFailure { err ->
                                errorMsg = err.message ?: "Invalid video source"
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            val vv = videoViewRef ?: return@clickable
                            if (!isPrepared) return@clickable
                            if (vv.isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                vv.start()
                                isPlaying = true
                            }
                        }
                )
            }

            // Loading / Buffering indicator
            if (!isPrepared && errorMsg == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = LalaLuxuryColors.GoldBright)
                    Text(
                        text = "Loading video...",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Error state with Retry button
            if (errorMsg != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFF6B8B),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = errorMsg.orEmpty(),
                        color = Color.White,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    TextButton(
                        onClick = {
                            errorMsg = null
                            isPrepared = false
                            retryNonce += 1
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = LalaLuxuryColors.GoldBright)
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", color = LalaLuxuryColors.GoldBright, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Top bar: title + Close button
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xBB000000), Color.Transparent)))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title.ifBlank { "Video" },
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("video_player_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close video", tint = Color.White)
                }
            }

            // Center play indicator when paused
            if (isPrepared && !isPlaying && errorMsg == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.5.dp, LalaLuxuryColors.GoldBright, CircleShape)
                        .clickable {
                            videoViewRef?.start()
                            isPlaying = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Resume video",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            // Bottom playback control bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (totalDurationMs > 0) {
                    Slider(
                        value = sliderProgress,
                        onValueChange = { frac ->
                            sliderDragging = true
                            sliderProgress = frac
                        },
                        onValueChangeFinished = {
                            val targetMs = (sliderProgress * totalDurationMs).toInt()
                            runCatching { videoViewRef?.seekTo(targetMs) }
                            currentPosMs = targetMs
                            sliderDragging = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = LalaLuxuryColors.GoldBright,
                            activeTrackColor = LalaLuxuryColors.GoldBright,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val vv = videoViewRef ?: return@IconButton
                                if (!isPrepared) return@IconButton
                                if (vv.isPlaying) {
                                    vv.pause()
                                    isPlaying = false
                                } else {
                                    vv.start()
                                    isPlaying = true
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("video_player_play_pause_btn")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${formatVideoDurationMs(currentPosMs.toLong()).ifBlank { "0:00" }} / ${formatVideoDurationMs(totalDurationMs.toLong()).ifBlank { "0:00" }}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            val vol = if (isMuted) 0f else 1f
                            runCatching { mediaPlayerRef?.setVolume(vol, vol) }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("video_player_mute_btn")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = if (isMuted) Color(0xFFFF6B8B) else Color.White
                        )
                    }
                }
            }
        }
    }
}

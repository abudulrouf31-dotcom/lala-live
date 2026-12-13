package com.example.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import com.example.data.chat.ChatDeliveryStateMachine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import java.io.File
import java.util.UUID

/**
 * Coordinates single-active voice playback across the entire chat thread so tapping Play on a
 * second voice message cleanly stops and releases the first one.
 */
object VoicePlaybackManager {
    private const val TAG = "VoicePlaybackManager"
    private var mediaPlayer: MediaPlayer? = null

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _progressFraction = MutableStateFlow(0f)
    val progressFraction: StateFlow<Float> = _progressFraction.asStateFlow()

    private val _positionSec = MutableStateFlow(0)
    val positionSec: StateFlow<Int> = _positionSec.asStateFlow()

    fun togglePlay(context: Context, messageId: String, audioUrl: String) {
        if (audioUrl.isBlank()) return
        if (_playingMessageId.value == messageId) {
            stop()
            return
        }
        stop()
        _playingMessageId.value = messageId
        _isBuffering.value = true
        _progressFraction.value = 0f
        _positionSec.value = 0

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                if (audioUrl.startsWith("http://", ignoreCase = true) || audioUrl.startsWith("https://", ignoreCase = true)) {
                    setDataSource(audioUrl)
                } else {
                    setDataSource(context.applicationContext, Uri.parse(audioUrl))
                }
                setOnPreparedListener { mp ->
                    if (_playingMessageId.value == messageId) {
                        _isBuffering.value = false
                        mp.start()
                    } else {
                        runCatching { mp.release() }
                    }
                }
                setOnCompletionListener {
                    if (_playingMessageId.value == messageId) {
                        stop()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Voice MediaPlayer error ($what/$extra) for $messageId")
                    if (_playingMessageId.value == messageId) stop()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to start voice playback: ${t.message}", t)
            stop()
        }
    }

    fun pollProgress() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (mp.isPlaying) {
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceAtLeast(0)
                _progressFraction.value = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                _positionSec.value = pos / 1000
            }
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _playingMessageId.value = null
        _isBuffering.value = false
        _progressFraction.value = 0f
        _positionSec.value = 0
    }
}

/**
 * Real Android MediaRecorder wrapper for recording AAC-LC `.m4a` voice messages to app cache.
 * Never leaks native recorder resources on cancellation or activity stop.
 */
class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    val isRecording: Boolean
        get() = recorder != null

    fun start(): Boolean {
        cancel()
        return runCatching {
            val dir = File(context.cacheDir, "lala_voice_notes").apply { mkdirs() }
            val file = File(dir, "voice_${UUID.randomUUID().toString().replace("-", "").take(12)}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(64000)
            mr.setMaxDuration(120_000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = file
            startedAtMs = System.currentTimeMillis()
            true
        }.onFailure { err ->
            Log.e("VoiceNoteRecorder", "Failed to start audio recording: ${err.message}", err)
            cancel()
        }.getOrDefault(false)
    }

    fun currentAmplitudeNormalized(): Float {
        return runCatching {
            val amp = recorder?.maxAmplitude ?: 0
            (amp.toFloat() / 22_000f).coerceIn(0.12f, 1f)
        }.getOrDefault(0.15f)
    }

    fun elapsedSeconds(): Int {
        if (startedAtMs <= 0L) return 0
        return ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(0)
    }

    /**
     * Stops recording and returns `(Uri, durationSec)` if at least 1 second of audio was captured.
     */
    fun stopAndFinalize(): Pair<Uri, Int>? {
        val mr = recorder ?: return null
        val file = outputFile
        val durationSec = elapsedSeconds().coerceAtLeast(1)
        recorder = null
        startedAtMs = 0L
        return try {
            mr.stop()
            mr.reset()
            mr.release()
            if (file != null && file.exists() && file.length() > 256L) {
                Uri.fromFile(file) to durationSec
            } else {
                file?.delete()
                null
            }
        } catch (t: Throwable) {
            Log.w("VoiceNoteRecorder", "Stop recorder notice: ${t.message}")
            runCatching { mr.release() }
            file?.delete()
            null
        } finally {
            outputFile = null
        }
    }

    fun cancel() {
        val mr = recorder
        recorder = null
        startedAtMs = 0L
        runCatching { mr?.stop() }
        runCatching { mr?.reset() }
        runCatching { mr?.release() }
        outputFile?.let { runCatching { it.delete() } }
        outputFile = null
    }
}

/**
 * Playable Voice Message bubble with waveform progress bars, Play/Pause button, and timer.
 */
@Composable
fun ChatVoiceMessageBubble(
    messageId: String,
    audioUrl: String?,
    durationSec: Int,
    fallbackText: String,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playingId by VoicePlaybackManager.playingMessageId.collectAsState()
    val isBuffering by VoicePlaybackManager.isBuffering.collectAsState()
    val progress by VoicePlaybackManager.progressFraction.collectAsState()
    val positionSec by VoicePlaybackManager.positionSec.collectAsState()

    val isThisPlaying = playingId == messageId
    val hasPlayableAudio = !audioUrl.isNullOrBlank()

    LaunchedEffect(isThisPlaying) {
        while (isThisPlaying && isActive) {
            VoicePlaybackManager.pollProgress()
            delay(180L)
        }
    }

    val accent = if (isMine) Color(0xFFFFDF8E) else LalaLuxuryColors.RoyalPurple
    val trackColor = if (isMine) Color.White.copy(alpha = 0.35f) else Color(0xFFD8DDF0)
    val textColor = if (isMine) Color.White else LalaLuxuryColors.InkPrimary
    val barHeights = remember { listOf(8, 14, 10, 18, 13, 20, 11, 16, 9, 17, 12, 15, 8, 14) }

    Row(
        modifier = modifier
            .widthIn(min = 178.dp, max = 240.dp)
            .clickable(enabled = hasPlayableAudio) {
                VoicePlaybackManager.togglePlay(context, messageId, audioUrl.orEmpty())
            }
            .testTag("chat_voice_bubble_$messageId"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isMine) Color.White.copy(alpha = 0.22f) else accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            if (isThisPlaying && isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = accent
                )
            } else {
                Icon(
                    imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isThisPlaying) "Pause voice message" else "Play voice message",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp)
            ) {
                val activeBars = if (isThisPlaying) (progress * barHeights.size).toInt().coerceIn(1, barHeights.size) else 0
                barHeights.forEachIndexed { idx, h ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(h.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (idx < activeBars) accent else trackColor)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val displayTime = when {
                    isThisPlaying -> ChatDeliveryStateMachine.formatVoiceDuration(positionSec)
                    durationSec > 0 -> ChatDeliveryStateMachine.formatVoiceDuration(durationSec)
                    else -> fallbackText.take(24)
                }
                Text(
                    text = displayTime,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor.copy(alpha = 0.9f)
                )
                if (!hasPlayableAudio) {
                    Text(
                        text = "Legacy",
                        fontSize = 9.5.sp,
                        color = textColor.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

/**
 * Full-screen image preview dialog for shared chat photos.
 */
@Composable
fun LalaFullScreenImageDialog(
    imageUrl: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss)
        ) {
            LalaAsyncImage(
                model = imageUrl,
                contentDescription = "Full screen chat photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x88000000))
                    .testTag("chat_photo_preview_close")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White)
            }
        }
    }
}

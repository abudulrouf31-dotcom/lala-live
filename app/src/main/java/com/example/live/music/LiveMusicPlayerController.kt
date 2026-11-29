package com.example.live.music

import android.app.Application
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.live.zego.ZegoExpressManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

enum class MusicTrackSource {
    LOCAL_SAF,
    ONLINE_LICENSED_PREVIEW
}

data class LiveMusicTrack(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artist: String,
    val sourceUriOrUrl: String,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val source: MusicTrackSource = MusicTrackSource.LOCAL_SAF
)

data class LiveMusicUiState(
    val queue: List<LiveMusicTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val musicVolume: Int = 65, // 0..100 independent background music volume
    val micVolume: Int = 100,  // 0..100 independent microphone capture volume
    val usingZegoAuxMixing: Boolean = false,
    val onlineSearchResults: List<LiveMusicTrack> = emptyList(),
    val isSearchingOnline: Boolean = false,
    val searchQuery: String = "",
    val errorMessage: String? = null,
    val playerVisible: Boolean = false
) {
    val currentTrack: LiveMusicTrack?
        get() = queue.getOrNull(currentIndex)
}

/**
 * Production Live Room Music Player Controller for LALA LIVE.
 *
 * Audio Architecture:
 * - Local audio files selected strictly via Android Storage Access Framework (`OpenMultipleDocuments`)
 *   requiring ZERO broad storage permissions (Google Play Policy compliant).
 * - Online music search uses the legally authorized public iTunes Search API licensed audio previews
 *   and album artwork (no YouTube scraping, no DRM/ad bypass).
 * - When a ZEGOCLOUD RTC broadcast is connected, audio is mixed directly via `ZegoMediaPlayer`
 *   with `enableAux(true)` so remote viewers hear clean synchronized music alongside host voice.
 * - Automatically falls back to local Android `MediaPlayer` when previewing locally or before RTC connect.
 * - Releases all resources cleanly when leaving/ending a Live Room.
 */
class LiveMusicPlayerController(
    private val application: Application,
    private val zegoManager: ZegoExpressManager
) {
    companion object {
        private const val TAG = "LiveMusicPlayer"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var localPlayer: MediaPlayer? = null
    private val cachedTempFiles = mutableListOf<File>()

    private val _state = MutableStateFlow(LiveMusicUiState())
    val state: StateFlow<LiveMusicUiState> = _state.asStateFlow()

    fun addLocalAudioUris(uris: List<Uri>, autoPlayFirst: Boolean = true) {
        if (uris.isEmpty()) return
        scope.launch {
            val newTracks = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val displayName = resolveDisplayName(uri)
                        val cleanTitle = displayName.substringBeforeLast('.').ifBlank { "Local Audio" }
                        LiveMusicTrack(
                            title = cleanTitle,
                            artist = "Device Audio",
                            sourceUriOrUrl = uri.toString(),
                            source = MusicTrackSource.LOCAL_SAF
                        )
                    }.getOrNull()
                }
            }
            if (newTracks.isEmpty()) return@launch
            val startIndex = _state.value.queue.size
            _state.update {
                it.copy(
                    queue = it.queue + newTracks,
                    playerVisible = true,
                    errorMessage = null
                )
            }
            if (autoPlayFirst && _state.value.currentIndex < 0) {
                playAtIndex(startIndex)
            }
        }
    }

    fun addAndPlayOnlineTrack(track: LiveMusicTrack) {
        val currentQueue = _state.value.queue
        val existingIdx = currentQueue.indexOfFirst { it.sourceUriOrUrl == track.sourceUriOrUrl }
        if (existingIdx >= 0) {
            _state.update { it.copy(playerVisible = true) }
            playAtIndex(existingIdx)
        } else {
            val idx = currentQueue.size
            _state.update {
                it.copy(
                    queue = it.queue + track,
                    playerVisible = true,
                    errorMessage = null
                )
            }
            playAtIndex(idx)
        }
    }

    fun enqueueTrack(track: LiveMusicTrack) {
        if (_state.value.queue.any { it.sourceUriOrUrl == track.sourceUriOrUrl }) return
        _state.update {
            it.copy(
                queue = it.queue + track,
                playerVisible = true
            )
        }
    }

    fun removeFromQueue(trackId: String) {
        val cur = _state.value
        val idx = cur.queue.indexOfFirst { it.id == trackId }
        if (idx < 0) return
        val updated = cur.queue.toMutableList().apply { removeAt(idx) }
        if (updated.isEmpty()) {
            stopAndHide(clearQueue = true)
            return
        }
        val wasPlayingCurrent = idx == cur.currentIndex
        val newIndex = when {
            idx < cur.currentIndex -> cur.currentIndex - 1
            idx == cur.currentIndex -> idx.coerceAtMost(updated.lastIndex)
            else -> cur.currentIndex
        }
        _state.update { it.copy(queue = updated, currentIndex = newIndex) }
        if (wasPlayingCurrent) {
            playAtIndex(newIndex)
        }
    }

    fun playAtIndex(index: Int) {
        val track = _state.value.queue.getOrNull(index) ?: return
        _state.update {
            it.copy(
                currentIndex = index,
                isLoading = true,
                isPlaying = false,
                playerVisible = true,
                errorMessage = null
            )
        }
        scope.launch {
            stopLocalPlayerInternal()
            zegoManager.stopAuxMusic()

            val volume = _state.value.musicVolume
            val zegoPlayableSource = resolvePlayableSourceForZego(track)
            val mixedViaZego = if (zegoPlayableSource != null) {
                zegoManager.playAuxMusic(zegoPlayableSource, volume) { err ->
                    _state.update { it.copy(errorMessage = err, isPlaying = false, isLoading = false) }
                }
            } else {
                false
            }

            if (mixedViaZego) {
                _state.update {
                    it.copy(
                        isPlaying = true,
                        isLoading = false,
                        usingZegoAuxMixing = true,
                        errorMessage = null
                    )
                }
                return@launch
            }

            // Local device MediaPlayer playback (for local preview or when Zego RTC isn't connected yet)
            val started = withContext(Dispatchers.IO) {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build()
                        )
                        if (track.source == MusicTrackSource.LOCAL_SAF) {
                            setDataSource(application, Uri.parse(track.sourceUriOrUrl))
                        } else {
                            setDataSource(track.sourceUriOrUrl)
                        }
                        val scalar = (volume / 100f).coerceIn(0f, 1f)
                        setVolume(scalar, scalar)
                        setOnCompletionListener {
                            scope.launch { playNext() }
                        }
                        setOnErrorListener { _, what, _ ->
                            _state.update {
                                it.copy(
                                    isPlaying = false,
                                    isLoading = false,
                                    errorMessage = "Audio playback error ($what)"
                                )
                            }
                            true
                        }
                        prepare()
                        start()
                    }
                    localPlayer = mp
                    true
                }.onFailure { err ->
                    Log.w(TAG, "Local MediaPlayer start failed: ${err.message}")
                }.getOrDefault(false)
            }

            _state.update {
                it.copy(
                    isPlaying = started,
                    isLoading = false,
                    usingZegoAuxMixing = false,
                    errorMessage = if (started) null else "Could not play \"${track.title}\"."
                )
            }
        }
    }

    fun togglePlayPause() {
        val cur = _state.value
        if (cur.currentTrack == null) {
            if (cur.queue.isNotEmpty()) playAtIndex(0)
            return
        }
        if (cur.isPlaying) {
            if (cur.usingZegoAuxMixing) {
                zegoManager.pauseAuxMusic()
            } else {
                runCatching { localPlayer?.pause() }
            }
            _state.update { it.copy(isPlaying = false) }
        } else {
            if (cur.usingZegoAuxMixing) {
                zegoManager.resumeAuxMusic()
            } else {
                val mp = localPlayer
                if (mp != null) {
                    runCatching { mp.start() }
                } else {
                    playAtIndex(cur.currentIndex)
                    return
                }
            }
            _state.update { it.copy(isPlaying = true) }
        }
    }

    fun playNext() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        val nextIdx = (cur.currentIndex + 1) % cur.queue.size
        playAtIndex(nextIdx)
    }

    fun playPrevious() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        val prevIdx = if (cur.currentIndex <= 0) cur.queue.lastIndex else cur.currentIndex - 1
        playAtIndex(prevIdx)
    }

    fun setMusicVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _state.update { it.copy(musicVolume = clamped) }
        zegoManager.setAuxMusicVolume(clamped)
        val scalar = clamped / 100f
        runCatching { localPlayer?.setVolume(scalar, scalar) }
    }

    fun setMicVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        _state.update { it.copy(micVolume = clamped) }
        zegoManager.setMicCaptureVolume(clamped)
    }

    fun searchOnlineMusic(query: String) {
        val trimmed = query.trim()
        _state.update { it.copy(searchQuery = query, errorMessage = null) }
        if (trimmed.length < 2) {
            _state.update { it.copy(onlineSearchResults = emptyList(), isSearchingOnline = false) }
            return
        }
        scope.launch {
            _state.update { it.copy(isSearchingOnline = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = URLEncoder.encode(trimmed, "UTF-8")
                    val url = URL("https://itunes.apple.com/search?media=music&entity=song&limit=15&term=$encoded")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8_000
                        readTimeout = 8_000
                        setRequestProperty("Accept", "application/json")
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) {
                            throw IllegalStateException("Music catalog returned HTTP $code")
                        }
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val root = JSONObject(body)
                        val results = root.optJSONArray("results") ?: return@runCatching emptyList<LiveMusicTrack>()
                        buildList {
                            for (i in 0 until results.length()) {
                                val item = results.optJSONObject(i) ?: continue
                                val previewUrl = item.optString("previewUrl").takeIf { it.startsWith("https://") }
                                    ?: continue
                                val trackName = item.optString("trackName").ifBlank { "Untitled Track" }
                                val artistName = item.optString("artistName").ifBlank { "Unknown Artist" }
                                val artwork = item.optString("artworkUrl100").takeIf { it.startsWith("https://") }
                                val durationMs = item.optLong("trackTimeMillis", 30_000L)
                                add(
                                    LiveMusicTrack(
                                        id = "online_${item.optLong("trackId", i.toLong())}",
                                        title = trackName,
                                        artist = artistName,
                                        sourceUriOrUrl = previewUrl,
                                        artworkUrl = artwork,
                                        durationMs = durationMs,
                                        source = MusicTrackSource.ONLINE_LICENSED_PREVIEW
                                    )
                                )
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            result.onSuccess { tracks ->
                _state.update {
                    it.copy(
                        onlineSearchResults = tracks,
                        isSearchingOnline = false,
                        errorMessage = if (tracks.isEmpty()) "No licensed preview tracks found for \"$trimmed\"." else null
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSearchingOnline = false,
                        errorMessage = "Online music search unavailable: ${err.message}"
                    )
                }
            }
        }
    }

    fun stopAndHide(clearQueue: Boolean = false) {
        stopLocalPlayerInternal()
        zegoManager.stopAuxMusic()
        _state.update {
            it.copy(
                isPlaying = false,
                isLoading = false,
                usingZegoAuxMixing = false,
                playerVisible = false,
                queue = if (clearQueue) emptyList() else it.queue,
                currentIndex = if (clearQueue) -1 else it.currentIndex
            )
        }
    }

    fun release() {
        stopAndHide(clearQueue = true)
        cleanupTempCache()
    }

    private fun stopLocalPlayerInternal() {
        runCatching {
            localPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        localPlayer = null
    }

    private suspend fun resolvePlayableSourceForZego(track: LiveMusicTrack): String? {
        if (track.source == MusicTrackSource.ONLINE_LICENSED_PREVIEW) {
            return track.sourceUriOrUrl
        }
        // Copy SAF content URI to app cache so ZegoMediaPlayer can load a real file path if connected
        return withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(track.sourceUriOrUrl)
                val cacheDir = File(application.cacheDir, "live_music_aux").apply { mkdirs() }
                val tempFile = File(cacheDir, "track_${track.id.take(12)}.audio")
                application.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: return@runCatching null
                cachedTempFiles.add(tempFile)
                tempFile.absolutePath
            }.getOrNull()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        application.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    c.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Local Audio"
    }

    private fun cleanupTempCache() {
        cachedTempFiles.forEach { file -> runCatching { file.delete() } }
        cachedTempFiles.clear()
    }
}

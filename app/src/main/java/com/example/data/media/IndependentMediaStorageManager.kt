package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * CEO-configurable Firebase-Independent Object Storage & CDN Provider configuration
 * stored in Firestore `platform_media_config/active`.
 * Decouples large video/image binaries from Firebase Storage (e.g., Cloudflare R2, AWS S3,
 * or custom HTTPS object storage + CDN) while preserving optional Firebase fallback.
 */
data class MediaStorageProviderConfig(
    val provider: String = "cloudflare_r2", // cloudflare_r2 | aws_s3 | custom_cdn | firebase_fallback
    val uploadEndpointUrl: String = "",
    val cdnBaseUrl: String = "",
    val fallbackCdnUrl: String = "",
    val maxVideoSizeMb: Int = 100,
    val allowFirebaseFallback: Boolean = true,
    val updatedAtMillis: Long = 0L
)

data class MediaUploadProgress(
    val fraction: Float,
    val bytesUploaded: Long,
    val totalBytes: Long,
    val stage: String
)

data class IndependentVideoUploadResult(
    val mediaId: String,
    val provider: String,
    val playbackUrl: String,
    val fallbackPlaybackUrl: String,
    val thumbnailUrl: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int
)

/**
 * Flexible Firebase-independent media storage & video upload manager.
 *
 * Capabilities:
 * - Reads active CEO storage config from `platform_media_config/active`.
 * - Extracts video metadata & compressed JPEG thumbnail on-device via [MediaMetadataRetriever].
 * - Uploads to configured external HTTPS / R2 / S3 presigned endpoint with byte-level progress
 *   and exponential backoff retry.
 * - Falls back cleanly to [FirebaseMediaRepository] when custom endpoint is not yet provisioned
 *   or temporarily unreachable (if CEO allows fallback).
 * - Resolves primary + mirror CDN URLs for fault-tolerant ExoPlayer playback.
 */
class IndependentMediaStorageManager(
    context: Context,
    private val firebaseFallbackRepo: FirebaseMediaRepository = FirebaseMediaRepository(context)
) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedConfig: MediaStorageProviderConfig = MediaStorageProviderConfig()
    @Volatile
    private var lastConfigFetchMs: Long = 0L
    @Volatile
    private var configListener: com.google.firebase.firestore.ListenerRegistration? = null

    init {
        ensureLiveConfigListener()
    }

    private fun parseConfigSnapshot(snap: com.google.firebase.firestore.DocumentSnapshot, now: Long): MediaStorageProviderConfig {
        return MediaStorageProviderConfig(
            provider = snap.getString("provider").orEmpty().ifBlank { "cloudflare_r2" },
            uploadEndpointUrl = snap.getString("uploadEndpointUrl").orEmpty().trim(),
            cdnBaseUrl = snap.getString("cdnBaseUrl").orEmpty().trim().trimEnd('/'),
            fallbackCdnUrl = snap.getString("fallbackCdnUrl").orEmpty().trim().trimEnd('/'),
            maxVideoSizeMb = (snap.getLong("maxVideoSizeMb") ?: 100L).toInt().coerceIn(10, 500),
            allowFirebaseFallback = snap.getBoolean("allowFirebaseFallback") ?: true,
            updatedAtMillis = snap.getLong("updatedAtMillis") ?: now
        )
    }

    fun ensureLiveConfigListener() {
        if (configListener != null) return
        synchronized(this) {
            if (configListener != null) return
            runCatching {
                configListener = db.collection("platform_media_config").document("active")
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            Log.w(TAG, "Live media config listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snap != null && snap.exists()) {
                            val now = System.currentTimeMillis()
                            cachedConfig = parseConfigSnapshot(snap, now)
                            lastConfigFetchMs = now
                        }
                    }
            }.onFailure {
                Log.w(TAG, "Could not attach live media config listener: ${it.message}")
            }
        }
    }

    suspend fun getActiveConfig(forceRefresh: Boolean = false): MediaStorageProviderConfig =
        withContext(Dispatchers.IO) {
            ensureLiveConfigListener()
            val now = System.currentTimeMillis()
            if (!forceRefresh && now - lastConfigFetchMs < CONFIG_TTL_MS && lastConfigFetchMs > 0L) {
                return@withContext cachedConfig
            }
            val snap = withTimeoutOrNull(6_000L) {
                runCatching { db.collection("platform_media_config").document("active").get().await() }.getOrNull()
            }
            if (snap != null && snap.exists()) {
                cachedConfig = parseConfigSnapshot(snap, now)
            }
            lastConfigFetchMs = now
            cachedConfig
        }

    /**
     * Resolves ordered playback URLs (primary CDN first, mirror CDN second, original URL third)
     * so Media3 ExoPlayer can seamlessly recover if one edge node fails.
     */
    fun resolvePlaybackCandidates(primaryUrl: String, fallbackUrl: String = ""): List<String> {
        val candidates = linkedSetOf<String>()
        val cleanPrimary = primaryUrl.trim()
        val cleanFallback = fallbackUrl.trim()
        if (cleanPrimary.isNotBlank()) candidates.add(cleanPrimary)
        if (cleanFallback.isNotBlank()) candidates.add(cleanFallback)

        val cfg = cachedConfig
        if (cfg.cdnBaseUrl.isNotBlank() && cfg.fallbackCdnUrl.isNotBlank() && cleanPrimary.startsWith(cfg.cdnBaseUrl)) {
            val mirrored = cfg.fallbackCdnUrl + cleanPrimary.removePrefix(cfg.cdnBaseUrl)
            candidates.add(mirrored)
        }
        return candidates.toList()
    }

    /**
     * Extracts duration, dimensions, and compressed JPEG thumbnail bytes from a local video Uri.
     */
    suspend fun inspectVideoAndExtractThumbnail(videoUri: Uri): VideoInspection = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        var thumbBytes: ByteArray? = null
        try {
            retriever.setDataSource(appContext, videoUri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (frame != null) {
                val scaled = scaleBitmap(frame, 640)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, baos)
                thumbBytes = baos.toByteArray()
                if (scaled !== frame) scaled.recycle()
                frame.recycle()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Video metadata extraction notice: ${t.message}")
        } finally {
            runCatching { retriever.release() }
        }
        VideoInspection(durationMs = durationMs, width = width, height = height, thumbnailJpegBytes = thumbBytes)
    }

    data class VideoInspection(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val thumbnailJpegBytes: ByteArray?
    )

    /**
     * Uploads a video from gallery or camera using the active CEO-configured storage provider
     * with real byte-level progress reporting, thumbnail upload, and automatic retry.
     */
    suspend fun uploadVideo(
        ownerUid: String,
        videoUri: Uri,
        mimeType: String = "video/mp4",
        onProgress: (MediaUploadProgress) -> Unit = {}
    ): Result<IndependentVideoUploadResult> = withContext(Dispatchers.IO) {
        try {
            val cfg = getActiveConfig()
            val mediaId = "vid_${ownerUid.take(8)}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            onProgress(MediaUploadProgress(0.05f, 0L, 1L, "Preparing video & generating thumbnail..."))
            val inspection = inspectVideoAndExtractThumbnail(videoUri)

            // Copy to temp file for reliable length calculation and retries
            val tempFile = File(appContext.cacheDir, "$mediaId.mp4")
            appContext.contentResolver.openInputStream(videoUri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected video file."))

            val fileSize = tempFile.length()
            val maxBytes = cfg.maxVideoSizeMb.toLong() * 1024L * 1024L
            if (fileSize <= 0L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Selected video file is empty."))
            }
            if (fileSize > maxBytes) {
                tempFile.delete()
                return@withContext Result.failure(
                    IllegalArgumentException("Video exceeds the maximum allowed size of ${cfg.maxVideoSizeMb} MB.")
                )
            }

            // 1. Try independent external HTTPS / R2 / S3 upload if configured
            val useExternal = cfg.provider != "firebase_fallback" && cfg.uploadEndpointUrl.startsWith("https://")
            if (useExternal) {
                val externalResult = uploadToExternalEndpointWithRetry(
                    endpointUrl = cfg.uploadEndpointUrl,
                    cdnBaseUrl = cfg.cdnBaseUrl,
                    fallbackCdnUrl = cfg.fallbackCdnUrl,
                    mediaId = mediaId,
                    file = tempFile,
                    mimeType = mimeType,
                    onProgress = { uploaded, total ->
                        val frac = 0.1f + (uploaded.toFloat() / total.coerceAtLeast(1L).toFloat()) * 0.8f
                        onProgress(MediaUploadProgress(frac.coerceIn(0.1f, 0.9f), uploaded, total, "Uploading video to ${cfg.provider.uppercase()}..."))
                    }
                )
                if (externalResult.isSuccess) {
                    val (playbackUrl, fallbackUrl) = externalResult.getOrThrow()
                    var thumbUrl = ""
                    inspection.thumbnailJpegBytes?.let { bytes ->
                        val tRes = firebaseFallbackRepo.uploadRawImageBytes(
                            rawBytes = bytes,
                            mimeType = "image/jpeg",
                            folder = MediaFolder.MOMENT_POST,
                            ownerUid = ownerUid,
                            linkedCollection = "posts",
                            linkedDocId = mediaId,
                            linkedField = "thumbnailUrl",
                            sourceType = "video_thumbnail"
                        ).getOrNull()
                        thumbUrl = tRes?.record?.downloadUrl.orEmpty()
                    }
                    tempFile.delete()
                    onProgress(MediaUploadProgress(1f, fileSize, fileSize, "Upload complete"))
                    return@withContext Result.success(
                        IndependentVideoUploadResult(
                            mediaId = mediaId,
                            provider = cfg.provider,
                            playbackUrl = playbackUrl,
                            fallbackPlaybackUrl = fallbackUrl,
                            thumbnailUrl = thumbUrl,
                            durationMs = inspection.durationMs,
                            sizeBytes = fileSize,
                            width = inspection.width,
                            height = inspection.height
                        )
                    )
                } else if (!cfg.allowFirebaseFallback) {
                    tempFile.delete()
                    return@withContext Result.failure(
                        externalResult.exceptionOrNull() ?: IllegalStateException("External video upload failed.")
                    )
                }
            }

            // 2. Fallback to Firebase Storage (keeps video working out of the box until R2/S3 endpoint is populated)
            onProgress(MediaUploadProgress(0.25f, 0L, fileSize, "Uploading video to cloud media storage..."))
            val fbRes = firebaseFallbackRepo.uploadPickedVideo(
                uri = Uri.fromFile(tempFile),
                folder = MediaFolder.MOMENT_POST,
                linkedCollection = "posts",
                linkedDocId = mediaId,
                linkedField = "mediaUrl",
                onProgress = { pct ->
                    val frac = 0.25f + (pct.coerceIn(0f, 1f) * 0.65f)
                    onProgress(
                        MediaUploadProgress(
                            fraction = frac,
                            bytesUploaded = (fileSize * pct).toLong(),
                            totalBytes = fileSize,
                            stage = "Uploading video (${(pct * 100).toInt()}%)..."
                        )
                    )
                }
            )
            tempFile.delete()

            val record = fbRes.getOrElse { err -> return@withContext Result.failure(err) }.record
            var thumbUrl = ""
            inspection.thumbnailJpegBytes?.let { bytes ->
                val tRes = firebaseFallbackRepo.uploadRawImageBytes(
                    rawBytes = bytes,
                    mimeType = "image/jpeg",
                    folder = MediaFolder.MOMENT_POST,
                    ownerUid = ownerUid,
                    linkedCollection = "posts",
                    linkedDocId = mediaId,
                    linkedField = "thumbnailUrl",
                    sourceType = "video_thumbnail"
                ).getOrNull()
                thumbUrl = tRes?.record?.downloadUrl.orEmpty()
            }
            onProgress(MediaUploadProgress(1f, fileSize, fileSize, "Upload complete"))
            Result.success(
                IndependentVideoUploadResult(
                    mediaId = mediaId,
                    provider = "firebase_fallback",
                    playbackUrl = record.downloadUrl,
                    fallbackPlaybackUrl = "",
                    thumbnailUrl = thumbUrl,
                    durationMs = inspection.durationMs,
                    sizeBytes = fileSize,
                    width = inspection.width,
                    height = inspection.height
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Independent video upload error", e)
            Result.failure(e)
        }
    }

    private suspend fun uploadToExternalEndpointWithRetry(
        endpointUrl: String,
        cdnBaseUrl: String,
        fallbackCdnUrl: String,
        mediaId: String,
        file: File,
        mimeType: String,
        onProgress: (Long, Long) -> Unit
    ): Result<Pair<String, String>> {
        val objectKey = "videos/$mediaId.mp4"
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                val targetUrl = if (endpointUrl.contains("{key}")) {
                    endpointUrl.replace("{key}", objectKey)
                } else {
                    "${endpointUrl.trimEnd('/')}/$objectKey"
                }
                val total = file.length().coerceAtLeast(1L)
                val body = object : RequestBody() {
                    override fun contentType() = mimeType.toMediaTypeOrNull()
                    override fun contentLength() = total
                    override fun writeTo(sink: BufferedSink) {
                        val buffer = ByteArray(16 * 1024)
                        var uploaded = 0L
                        file.inputStream().use { input ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                sink.write(buffer, 0, read)
                                uploaded += read
                                onProgress(uploaded, total)
                            }
                        }
                    }
                }
                val req = Request.Builder()
                    .url(targetUrl)
                    .put(body)
                    .header("X-Lala-Media-Id", mediaId)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val respText = resp.body?.string().orEmpty().trim()
                        val jsonUrl = runCatching { JSONObject(respText).optString("playbackUrl") }.getOrNull()
                        val primary = when {
                            !jsonUrl.isNullOrBlank() -> jsonUrl
                            cdnBaseUrl.isNotBlank() -> "$cdnBaseUrl/$objectKey"
                            else -> targetUrl
                        }
                        val mirror = if (fallbackCdnUrl.isNotBlank()) "$fallbackCdnUrl/$objectKey" else ""
                        return Result.success(primary to mirror)
                    } else {
                        lastError = IllegalStateException("Storage upload HTTP ${resp.code}")
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < 2) delay((attempt + 1) * 1200L)
        }
        return Result.failure(lastError ?: IllegalStateException("External storage upload failed after retries."))
    }

    private fun scaleBitmap(source: Bitmap, maxEdge: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxEdge && h <= maxEdge) return source
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(source, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
    }

    companion object {
        private const val TAG = "IndependentMediaMgr"
        private const val CONFIG_TTL_MS = 60_000L
    }
}

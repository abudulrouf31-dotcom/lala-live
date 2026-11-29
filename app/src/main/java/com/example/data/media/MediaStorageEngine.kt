package com.example.data.media

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.util.Locale

/**
 * Organized Firebase Cloud Storage folder definitions for LALA LIVE.
 * Every folder maps directly to a dedicated path and security rule in `storage.rules`.
 */
enum class MediaFolder(
    val categoryKey: String,
    val maxEdgePx: Int,
    val compressionQuality: Int,
    val maxRawInputBytes: Long,
    val maxCompressedBytes: Long,
    val preserveTransparencyAndAnimation: Boolean = false
) {
    USER_AVATAR(
        categoryKey = "user_avatar",
        maxEdgePx = 512,
        compressionQuality = 85,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 1024L * 1024
    ),
    USER_COVER(
        categoryKey = "user_cover",
        maxEdgePx = 1280,
        compressionQuality = 84,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 2L * 1024 * 1024
    ),
    USER_PHOTO_WALL(
        categoryKey = "user_photo_wall",
        maxEdgePx = 1080,
        compressionQuality = 84,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 2L * 1024 * 1024
    ),
    LIVE_ROOM_COVER(
        categoryKey = "live_room_cover",
        maxEdgePx = 1080,
        compressionQuality = 84,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 2L * 1024 * 1024
    ),
    MOMENT_POST(
        categoryKey = "moment_post",
        maxEdgePx = 1080,
        compressionQuality = 84,
        maxRawInputBytes = 12L * 1024 * 1024,
        maxCompressedBytes = 3L * 1024 * 1024
    ),
    CHAT_MEDIA(
        categoryKey = "chat_media",
        maxEdgePx = 1080,
        compressionQuality = 82,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 2L * 1024 * 1024
    ),
    OFFICIAL_BANNER(
        categoryKey = "official_banner",
        maxEdgePx = 1280,
        compressionQuality = 86,
        maxRawInputBytes = 12L * 1024 * 1024,
        maxCompressedBytes = 3L * 1024 * 1024
    ),
    OFFICIAL_ANNOUNCEMENT(
        categoryKey = "official_announcement",
        maxEdgePx = 1280,
        compressionQuality = 85,
        maxRawInputBytes = 12L * 1024 * 1024,
        maxCompressedBytes = 3L * 1024 * 1024
    ),
    OFFICIAL_BADGE(
        categoryKey = "official_badge",
        maxEdgePx = 512,
        compressionQuality = 95,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 4L * 1024 * 1024,
        preserveTransparencyAndAnimation = true
    ),
    OFFICIAL_FRAME(
        categoryKey = "official_frame",
        maxEdgePx = 1024,
        compressionQuality = 95,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 6L * 1024 * 1024,
        preserveTransparencyAndAnimation = true
    ),
    OFFICIAL_ENTRY_ANIMATION(
        categoryKey = "official_entry",
        maxEdgePx = 1280,
        compressionQuality = 95,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 8L * 1024 * 1024,
        preserveTransparencyAndAnimation = true
    ),
    OFFICIAL_EFFECT(
        categoryKey = "official_effect",
        maxEdgePx = 1024,
        compressionQuality = 95,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 6L * 1024 * 1024,
        preserveTransparencyAndAnimation = true
    ),
    OFFICIAL_VIRTUAL_ITEM(
        categoryKey = "official_virtual_item",
        maxEdgePx = 1024,
        compressionQuality = 95,
        maxRawInputBytes = 10L * 1024 * 1024,
        maxCompressedBytes = 8L * 1024 * 1024,
        preserveTransparencyAndAnimation = true
    )
}

/**
 * Firestore metadata document stored in `mediaAssets/{assetId}`.
 * Tracks Cloud Storage download URL, storage path, SHA-256 content hash for duplicate prevention,
 * dimensions, file size, and linked Firestore document.
 */
@Keep
@IgnoreExtraProperties
data class MediaAssetRecord(
    @DocumentId val assetId: String = "",
    val ownerUid: String = "",
    val category: String = "",
    val storagePath: String = "",
    val downloadUrl: String = "",
    val contentType: String = "image/webp",
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sha256: String = "",
    val sourceType: String = "upload",
    val linkedCollection: String = "",
    val linkedDocId: String = "",
    val linkedField: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Observable UI upload state shared across Profile, Live Cover, Moments, Chat, Banners, and Announcements.
 */
sealed interface MediaUploadState {
    data object Idle : MediaUploadState
    data class Preparing(val label: String) : MediaUploadState
    data class Uploading(val progress: Float, val label: String) : MediaUploadState
    data class Success(val downloadUrl: String, val label: String, val deduplicated: Boolean = false) : MediaUploadState
    data class Error(val message: String, val label: String, val retryable: Boolean = true) : MediaUploadState
}

/**
 * Result of validating an incoming media file prior to compression/upload.
 */
sealed interface MediaValidationResult {
    data class Valid(val normalizedMimeType: String, val extension: String) : MediaValidationResult
    data class Invalid(val reason: String) : MediaValidationResult
}

data class ParsedBase64Image(
    val mimeType: String,
    val extension: String,
    val bytes: ByteArray
)

data class MigrationItemDescriptor(
    val key: String,
    val collection: String,
    val docId: String,
    val field: String,
    val folder: MediaFolder,
    val scopeId: String,
    val secondaryScopeId: String = ""
)

data class MigrationProgress(
    val running: Boolean = false,
    val completed: Boolean = false,
    val currentStep: String = "Idle",
    val totalScanned: Int = 0,
    val base64Found: Int = 0,
    val migratedCount: Int = 0,
    val skippedAlreadyCloud: Int = 0,
    val skippedCheckpoint: Int = 0,
    val failedCount: Int = 0,
    val lastError: String? = null,
    val recentLogs: List<String> = emptyList()
)

/**
 * Pure JVM-testable media rules, validation, compression sizing, SHA-256 deduplication,
 * Storage path builder, and Base64 parsing helpers.
 */
object MediaStorageEngine {

    val ALLOWED_IMAGE_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif", "image/heic", "image/heif")
    val ALLOWED_VIDEO_MIMES = setOf("video/mp4", "video/webm", "video/quicktime")
    val ALLOWED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
    const val MAX_VIDEO_UPLOAD_BYTES: Long = 25L * 1024 * 1024

    /**
     * Validates image format (JPG, JPEG, PNG, GIF, WebP, HEIC/HEIF) and file size before upload.
     */
    fun validateImageInput(
        mimeType: String?,
        fileName: String?,
        sizeBytes: Long,
        maxBytes: Long = 10L * 1024 * 1024
    ): MediaValidationResult {
        if (sizeBytes <= 0L) {
            return MediaValidationResult.Invalid("Selected image file is empty or unreadable.")
        }
        if (sizeBytes > maxBytes) {
            val maxMb = maxBytes / (1024 * 1024)
            return MediaValidationResult.Invalid("Image exceeds maximum allowed size (${maxMb} MB). Please choose a smaller image.")
        }

        val normalizedMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(";")
        val inferredExt = fileName
            ?.trim()
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }

        val resolvedMime = when {
            normalizedMime in ALLOWED_IMAGE_MIMES -> when (normalizedMime) {
                "image/jpg", "image/heic", "image/heif" -> "image/jpeg"
                else -> normalizedMime!!
            }
            normalizedMime.isNullOrBlank() && inferredExt in ALLOWED_IMAGE_EXTENSIONS -> when (inferredExt) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                else -> "image/jpeg"
            }
            else -> return MediaValidationResult.Invalid(
                "Unsupported image format (${normalizedMime ?: inferredExt ?: "unknown"}). Only PNG, GIF, WebP, JPG, and HEIC are allowed."
            )
        }

        val extension = when (resolvedMime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        return MediaValidationResult.Valid(normalizedMimeType = resolvedMime, extension = extension)
    }

    /**
     * Validates video format (MP4, WebM, MOV) and size cap (25 MB) for Reels & Chat Videos.
     */
    fun validateVideoInput(
        mimeType: String?,
        sizeBytes: Long,
        maxBytes: Long = MAX_VIDEO_UPLOAD_BYTES
    ): MediaValidationResult {
        if (sizeBytes <= 0L) {
            return MediaValidationResult.Invalid("Selected video file is empty or unreadable.")
        }
        if (sizeBytes > maxBytes) {
            val maxMb = maxBytes / (1024 * 1024)
            return MediaValidationResult.Invalid("Video exceeds maximum allowed size (${maxMb} MB).")
        }
        val normalized = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(";")
        if (normalized !in ALLOWED_VIDEO_MIMES) {
            return MediaValidationResult.Invalid("Unsupported video format. Please upload MP4 or WebM.")
        }
        val ext = when (normalized) {
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            else -> "mp4"
        }
        return MediaValidationResult.Valid(normalizedMimeType = normalized!!, extension = ext)
    }

    /**
     * Computes scaled width & height preserving aspect ratio without upscaling small images.
     */
    fun computeTargetDimensions(origWidth: Int, origHeight: Int, maxEdge: Int): Pair<Int, Int> {
        val safeW = origWidth.coerceAtLeast(1)
        val safeH = origHeight.coerceAtLeast(1)
        val safeMax = maxEdge.coerceAtLeast(64)
        val longest = maxOf(safeW, safeH)
        if (longest <= safeMax) return safeW to safeH
        val scale = safeMax.toDouble() / longest.toDouble()
        val targetW = (safeW * scale).toInt().coerceAtLeast(1)
        val targetH = (safeH * scale).toInt().coerceAtLeast(1)
        return targetW to targetH
    }

    /**
     * Computes power-of-2 BitmapFactory `inSampleSize` so huge camera images never cause OOM.
     */
    fun computeInSampleSize(origWidth: Int, origHeight: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        val safeMax = maxEdge.coerceAtLeast(64)
        if (origWidth > safeMax || origHeight > safeMax) {
            val halfW = origWidth / 2
            val halfH = origHeight / 2
            while ((halfW / inSampleSize) >= safeMax && (halfH / inSampleSize) >= safeMax) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /**
     * Computes deterministic 64-char hex SHA-256 digest used for duplicate upload prevention.
     */
    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    /**
     * Builds a deterministic Firestore document ID (`<= 128` safe chars) for deduplication in `mediaAssets`.
     */
    fun buildAssetDocumentId(folder: MediaFolder, scopeId: String, sha256: String): String {
        val cleanScope = sanitizeSegment(scopeId).take(32).ifBlank { "global" }
        val shortHash = sha256.take(24)
        return "${folder.categoryKey}_${cleanScope}_$shortHash".take(120)
    }

    /**
     * Builds an organized Firebase Cloud Storage path matching `storage.rules` strictly.
     */
    fun buildStoragePath(
        folder: MediaFolder,
        ownerUid: String,
        sha256: String,
        extension: String,
        secondaryScopeId: String = ""
    ): String {
        val safeOwner = sanitizeSegment(ownerUid).ifBlank { "unknown" }
        val safeExt = extension.lowercase(Locale.US).filter { it.isLetterOrDigit() }.ifBlank { "webp" }
        val fileName = "${sha256.take(24)}.$safeExt"
        return when (folder) {
            MediaFolder.USER_AVATAR -> "users/$safeOwner/avatars/$fileName"
            MediaFolder.USER_COVER -> "users/$safeOwner/covers/$fileName"
            MediaFolder.USER_PHOTO_WALL -> "users/$safeOwner/photo_wall/$fileName"
            MediaFolder.LIVE_ROOM_COVER -> "liveRooms/$safeOwner/covers/$fileName"
            MediaFolder.MOMENT_POST -> "moments/$safeOwner/$fileName"
            MediaFolder.CHAT_MEDIA -> {
                val safeConv = sanitizeSegment(secondaryScopeId).ifBlank { "direct" }
                "chats/$safeConv/$safeOwner/$fileName"
            }
            MediaFolder.OFFICIAL_BANNER -> "official/banners/$fileName"
            MediaFolder.OFFICIAL_ANNOUNCEMENT -> "official/announcements/$fileName"
            MediaFolder.OFFICIAL_BADGE -> "official/badges/$fileName"
            MediaFolder.OFFICIAL_FRAME -> "official/frames/$fileName"
            MediaFolder.OFFICIAL_ENTRY_ANIMATION -> "official/entries/$fileName"
            MediaFolder.OFFICIAL_EFFECT -> "official/effects/$fileName"
            MediaFolder.OFFICIAL_VIRTUAL_ITEM -> "official/virtual_items/$fileName"
        }
    }

    fun sanitizeSegment(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    fun isLegacyBase64Image(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val trimmed = value.trim()
        return trimmed.startsWith("data:image/", ignoreCase = true) && trimmed.contains(";base64,", ignoreCase = true)
    }

    fun isCloudStorageUrl(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val trimmed = value.trim().lowercase(Locale.US)
        return trimmed.startsWith("https://firebasestorage.googleapis.com/") ||
            trimmed.startsWith("https://storage.googleapis.com/")
    }

    fun isRemoteHttpsUrl(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return value.trim().startsWith("https://", ignoreCase = true)
    }

    fun isLocalDeviceUri(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val lower = value.trim().lowercase(Locale.US)
        return lower.startsWith("content://") || lower.startsWith("file://")
    }

    /**
     * Safely parses a `data:image/<type>;base64,<payload>` string into raw bytes and MIME metadata.
     */
    fun parseBase64DataUri(dataUri: String): Result<ParsedBase64Image> {
        if (!isLegacyBase64Image(dataUri)) {
            return Result.failure(IllegalArgumentException("Not a Base64 image data URI"))
        }
        val trimmed = dataUri.trim()
        val commaIndex = trimmed.indexOf(',')
        if (commaIndex <= 0 || commaIndex >= trimmed.length - 1) {
            return Result.failure(IllegalArgumentException("Malformed Base64 image data URI"))
        }
        val header = trimmed.substring(0, commaIndex).lowercase(Locale.US)
        val mime = header.removePrefix("data:").substringBefore(";base64").trim()
        val normalizedMime = if (mime == "image/jpg") "image/jpeg" else mime
        if (normalizedMime !in ALLOWED_IMAGE_MIMES) {
            return Result.failure(IllegalArgumentException("Unsupported Base64 image MIME: $mime"))
        }
        val payload = trimmed.substring(commaIndex + 1).replace("\\s".toRegex(), "")
        return try {
            val decoded = decodeBase64Strict(payload)
            if (decoded.isEmpty()) {
                Result.failure(IllegalArgumentException("Decoded Base64 image is empty"))
            } else {
                val ext = when (normalizedMime) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> "jpg"
                }
                Result.success(ParsedBase64Image(normalizedMime, ext, decoded))
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid Base64 image payload: ${e.message}", e))
        }
    }

    /**
     * Pure Kotlin RFC-4648 Base64 decoder compatible with Android API 24+ and JVM unit tests.
     */
    private fun decodeBase64Strict(input: String): ByteArray {
        val clean = input.trim()
        if (clean.isEmpty()) return ByteArray(0)
        if (clean.length % 4 != 0) {
            throw IllegalArgumentException("Base64 length must be a multiple of 4")
        }
        val out = ByteArray((clean.length / 4) * 3)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = base64CharValue(clean[i])
            val c1 = base64CharValue(clean[i + 1])
            val ch2 = clean[i + 2]
            val ch3 = clean[i + 3]
            if (c0 < 0 || c1 < 0) throw IllegalArgumentException("Invalid Base64 character")
            val b0 = (c0 shl 2) or (c1 ushr 4)
            out[outIdx++] = b0.toByte()
            if (ch2 != '=') {
                val c2 = base64CharValue(ch2)
                if (c2 < 0) throw IllegalArgumentException("Invalid Base64 character")
                val b1 = ((c1 and 0x0F) shl 4) or (c2 ushr 2)
                out[outIdx++] = b1.toByte()
                if (ch3 != '=') {
                    val c3 = base64CharValue(ch3)
                    if (c3 < 0) throw IllegalArgumentException("Invalid Base64 character")
                    val b2 = ((c2 and 0x03) shl 6) or c3
                    out[outIdx++] = b2.toByte()
                }
            } else if (ch3 != '=') {
                throw IllegalArgumentException("Invalid Base64 padding")
            }
            i += 4
        }
        return out.copyOf(outIdx)
    }

    private fun base64CharValue(c: Char): Int = when (c) {
        in 'A'..'Z' -> c.code - 'A'.code
        in 'a'..'z' -> c.code - 'a'.code + 26
        in '0'..'9' -> c.code - '0'.code + 52
        '+', '-' -> 62
        '/', '_' -> 63
        else -> -1
    }

    /**
     * Pure resumable batch migration helper (used in production and unit tests).
     * Guarantees:
     * 1. Already-cloud URLs are skipped cleanly.
     * 2. Previously checkpointed item keys are skipped cleanly on resume.
     * 3. On upload or Firestore-link failure, original value is NEVER overwritten and checkpoint is NOT marked.
     */
    suspend fun <T> runResumableMigrationBatch(
        items: List<T>,
        completedCheckpoints: MutableSet<String>,
        keyOf: (T) -> String,
        valueOf: (T) -> String?,
        uploadAndVerify: suspend (T, ParsedBase64Image) -> Result<String>,
        linkToFirestore: suspend (T, String) -> Result<Unit>,
        onCheckpointSaved: (String) -> Unit = {},
        onProgress: (MigrationProgress) -> Unit = {}
    ): MigrationProgress {
        var scanned = 0
        var base64Found = 0
        var migrated = 0
        var skippedCloud = 0
        var skippedCheckpoint = 0
        var failed = 0
        var lastErr: String? = null
        val logs = mutableListOf<String>()

        fun emit(step: String, running: Boolean, completed: Boolean) {
            onProgress(
                MigrationProgress(
                    running = running,
                    completed = completed,
                    currentStep = step,
                    totalScanned = scanned,
                    base64Found = base64Found,
                    migratedCount = migrated,
                    skippedAlreadyCloud = skippedCloud,
                    skippedCheckpoint = skippedCheckpoint,
                    failedCount = failed,
                    lastError = lastErr,
                    recentLogs = logs.takeLast(12)
                )
            )
        }

        emit("Starting cloud media migration...", running = true, completed = false)

        for (item in items) {
            scanned++
            val key = keyOf(item)
            val currentValue = valueOf(item)

            if (isCloudStorageUrl(currentValue)) {
                skippedCloud++
                continue
            }
            if (!isLegacyBase64Image(currentValue)) {
                continue
            }

            base64Found++
            if (key in completedCheckpoints) {
                skippedCheckpoint++
                continue
            }

            emit("Migrating $key...", running = true, completed = false)

            val parsed = parseBase64DataUri(currentValue!!).getOrElse { err ->
                failed++
                lastErr = "$key: ${err.message}"
                logs.add("FAILED $key (decode): ${err.message}")
                emit("Decode failed on $key", running = true, completed = false)
                continue
            }

            val uploadedUrl = uploadAndVerify(item, parsed).getOrElse { err ->
                failed++
                lastErr = "$key: ${err.message}"
                logs.add("FAILED $key (upload): ${err.message}")
                emit("Upload failed on $key (legacy image preserved)", running = true, completed = false)
                continue
            }

            if (!isRemoteHttpsUrl(uploadedUrl)) {
                failed++
                lastErr = "$key: Verified URL invalid"
                logs.add("FAILED $key: Returned URL is not HTTPS")
                continue
            }

            val linked = linkToFirestore(item, uploadedUrl)
            if (linked.isFailure) {
                failed++
                val msg = linked.exceptionOrNull()?.message ?: "Firestore link failed"
                lastErr = "$key: $msg"
                logs.add("FAILED $key (link): $msg")
                emit("Firestore update failed on $key (legacy image preserved)", running = true, completed = false)
                continue
            }

            completedCheckpoints.add(key)
            onCheckpointSaved(key)
            migrated++
            logs.add("MIGRATED $key -> Cloud Storage")
            emit("Migrated $key ($migrated/$base64Found)", running = true, completed = false)
        }

        val finalStep = if (failed == 0) {
            "Migration complete ($migrated migrated, $skippedCloud already in Cloud Storage)"
        } else {
            "Finished with $failed error(s) — tap Resume to retry failed items"
        }
        val finalProgress = MigrationProgress(
            running = false,
            completed = true,
            currentStep = finalStep,
            totalScanned = scanned,
            base64Found = base64Found,
            migratedCount = migrated,
            skippedAlreadyCloud = skippedCloud,
            skippedCheckpoint = skippedCheckpoint,
            failedCount = failed,
            lastError = lastErr,
            recentLogs = logs.takeLast(12)
        )
        onProgress(finalProgress)
        return finalProgress
    }
}

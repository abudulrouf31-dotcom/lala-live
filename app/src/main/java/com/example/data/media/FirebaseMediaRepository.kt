package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class UploadedMediaResult(
    val record: MediaAssetRecord,
    val deduplicated: Boolean
)

/**
 * Production Firebase Cloud Storage media repository for LALA LIVE.
 * - Validates file type (JPG/JPEG/PNG/WebP, plus bounded MP4/WebM for videos) and size limits.
 * - Performs OOM-safe downsampling (`inSampleSize`) and quality-preserving WebP/JPEG compression.
 * - Prevents duplicate uploads via deterministic SHA-256 lookup in `mediaAssets/{assetId}`.
 * - Streams real-time upload progress (`0f..1f`) to the UI.
 * - Stores verified HTTPS download URLs and file metadata in Firestore (`mediaAssets`).
 */
class FirebaseMediaRepository(context: Context) {

    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )

    private data class PreparedImage(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String,
        val width: Int,
        val height: Int
    )

    /**
     * Validates, compresses, deduplicates, and uploads a Photo Picker image URI to Firebase Cloud Storage.
     */
    suspend fun uploadPickedImage(
        uri: Uri,
        folder: MediaFolder,
        ownerUidOverride: String? = null,
        secondaryScopeId: String = "",
        linkedCollection: String = "",
        linkedDocId: String = "",
        linkedField: String = "",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        val ownerUid = ownerUidOverride?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to upload media."))

        try {
            onProgress(0.05f)
            val (fileName, queriedSize) = queryUriMetadata(uri)
            val resolvedMimeType = appContext.contentResolver.getType(uri)
                ?.takeIf { it.isNotBlank() && it != "image/*" && it != "application/octet-stream" }
                ?: probeMimeTypeFromUri(uri)

            // If metadata size wasn't reported by Photo Picker provider, fall back to stream size
            val fileSize = if (queriedSize > 0L) queriedSize else readStreamSize(uri)
            val validation = MediaStorageEngine.validateImageInput(
                mimeType = resolvedMimeType ?: "image/jpeg",
                fileName = fileName,
                sizeBytes = fileSize,
                maxBytes = folder.maxRawInputBytes
            )
            if (validation is MediaValidationResult.Invalid) {
                return@withContext Result.failure(IllegalArgumentException(validation.reason))
            }

            onProgress(0.15f)
            val prepared = decodeAndCompressUri(uri, folder).getOrElse {
                return@withContext Result.failure(it)
            }

            uploadPreparedBytes(
                bytes = prepared.bytes,
                mimeType = prepared.mimeType,
                extension = prepared.extension,
                width = prepared.width,
                height = prepared.height,
                folder = folder,
                ownerUid = ownerUid,
                secondaryScopeId = secondaryScopeId,
                linkedCollection = linkedCollection,
                linkedDocId = linkedDocId,
                linkedField = linkedField,
                sourceType = "upload",
                onProgress = { uploadFraction -> onProgress(0.20f + (uploadFraction * 0.78f)) }
            )
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "Image upload OOM for folder=${folder.categoryKey}", oom)
            Result.failure(Exception("This image is too large for device memory. Please choose a smaller photo."))
        } catch (e: Exception) {
            Log.e(TAG, "Image upload failed for folder=${folder.categoryKey}", e)
            Result.failure(Exception(friendlyStorageError(e), e))
        }
    }

    /**
     * Uploads a picked video (Reels / Chat video) to Firebase Cloud Storage with strict size & MIME checks.
     */
    suspend fun uploadPickedVideo(
        uri: Uri,
        folder: MediaFolder,
        secondaryScopeId: String = "",
        linkedCollection: String = "",
        linkedDocId: String = "",
        linkedField: String = "",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        val ownerUid = auth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to upload media."))

        try {
            onProgress(0.05f)
            val (_, fileSize) = queryUriMetadata(uri)
            val mimeType = appContext.contentResolver.getType(uri) ?: "video/mp4"
            val validation = MediaStorageEngine.validateVideoInput(mimeType, fileSize)
            if (validation is MediaValidationResult.Invalid) {
                return@withContext Result.failure(IllegalArgumentException(validation.reason))
            }
            val valid = validation as MediaValidationResult.Valid

            val sha256 = computeSha256FromUriStreaming(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected video."))

            val scopeKey = ownerUid
            val assetId = MediaStorageEngine.buildAssetDocumentId(folder, scopeKey, sha256)
            val storagePath = MediaStorageEngine.buildStoragePath(
                folder = folder,
                ownerUid = ownerUid,
                sha256 = sha256,
                extension = valid.extension,
                secondaryScopeId = secondaryScopeId
            )

            // Duplicate Upload Prevention: reuse existing Cloud Storage URL if same video was already uploaded
            val existingDoc = runCatching {
                db.collection(MEDIA_ASSETS_COLLECTION).document(assetId).get().await()
            }.getOrNull()
            if (existingDoc != null && existingDoc.exists()) {
                val existingRecord = existingDoc.toObject(
                    MediaAssetRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existingRecord != null && MediaStorageEngine.isRemoteHttpsUrl(existingRecord.downloadUrl)) {
                    onProgress(1f)
                    return@withContext Result.success(UploadedMediaResult(record = existingRecord, deduplicated = true))
                }
            }

            val storageRef = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(valid.normalizedMimeType)
                .setCacheControl("public, max-age=31536000, immutable")
                .setCustomMetadata("ownerUid", ownerUid)
                .setCustomMetadata("category", folder.categoryKey)
                .setCustomMetadata("sha256", sha256)
                .build()

            onProgress(0.12f)
            val uploadTask = storageRef.putFile(uri, metadata)
            uploadTask.addOnProgressListener { snapshot ->
                val total = snapshot.totalByteCount
                if (total > 0L) {
                    val frac = (snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.96f)
                    onProgress(0.12f + (frac * 0.85f))
                }
            }
            uploadTask.await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            if (!MediaStorageEngine.isRemoteHttpsUrl(downloadUrl)) {
                return@withContext Result.failure(IllegalStateException("Video upload succeeded but returned an invalid URL."))
            }

            val record = MediaAssetRecord(
                assetId = assetId,
                ownerUid = ownerUid,
                category = folder.categoryKey,
                storagePath = storagePath,
                downloadUrl = downloadUrl,
                contentType = valid.normalizedMimeType,
                sizeBytes = fileSize.coerceAtLeast(0L),
                width = 0,
                height = 0,
                sha256 = sha256,
                sourceType = "upload",
                linkedCollection = linkedCollection,
                linkedDocId = linkedDocId,
                linkedField = linkedField
            )
            runCatching {
                db.collection(MEDIA_ASSETS_COLLECTION).document(assetId).set(
                    mapOf(
                        "assetId" to record.assetId,
                        "ownerUid" to record.ownerUid,
                        "category" to record.category,
                        "storagePath" to record.storagePath,
                        "downloadUrl" to record.downloadUrl,
                        "contentType" to record.contentType,
                        "sizeBytes" to record.sizeBytes,
                        "width" to 0,
                        "height" to 0,
                        "sha256" to record.sha256,
                        "sourceType" to record.sourceType,
                        "linkedCollection" to record.linkedCollection,
                        "linkedDocId" to record.linkedDocId,
                        "linkedField" to record.linkedField,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            onProgress(1f)
            Result.success(UploadedMediaResult(record = record, deduplicated = false))
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "Video upload OOM for folder=${folder.categoryKey}", oom)
            Result.failure(Exception("This video is too large for device memory. Please pick a shorter or compressed video."))
        } catch (e: Exception) {
            Log.e(TAG, "Video upload failed for folder=${folder.categoryKey}", e)
            Result.failure(Exception(friendlyStorageError(e), e))
        }
    }

    /**
     * Streams a recorded `.m4a` voice note directly to Firebase Cloud Storage under
     * `chats/{convId}/{ownerUid}/voice_{assetId}.m4a` (max 10 MB) without loading bytes into RAM.
     */
    suspend fun uploadVoiceNote(
        uri: Uri,
        convId: String,
        ownerUidOverride: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        val ownerUid = ownerUidOverride?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to upload voice notes."))
        try {
            val maxBytes = 10L * 1024L * 1024L
            val (_, queriedSize) = queryUriMetadata(uri)
            val fileSize = if (queriedSize > 0L) queriedSize else readStreamSize(uri)
            if (fileSize <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Recorded voice note is empty."))
            }
            if (fileSize > maxBytes) {
                return@withContext Result.failure(IllegalArgumentException("Voice note exceeds 10 MB limit."))
            }

            onProgress(0.08f)
            val safeConv = convId.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "direct" }.take(64)
            val sha256 = computeSha256FromUriStreaming(uri)
                ?: java.util.UUID.randomUUID().toString().replace("-", "")
            val assetId = MediaStorageEngine.buildAssetDocumentId(MediaFolder.CHAT_MEDIA, ownerUid, sha256)
            val storagePath = "chats/$safeConv/$ownerUid/voice_${sha256.take(16)}.m4a"
            val storageRef = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType("audio/mp4")
                .setCacheControl("public, max-age=31536000, immutable")
                .setCustomMetadata("ownerUid", ownerUid)
                .setCustomMetadata("category", MediaFolder.CHAT_MEDIA.categoryKey)
                .setCustomMetadata("sha256", sha256)
                .build()

            onProgress(0.15f)
            val uploadTask = storageRef.putFile(uri, metadata)
            uploadTask.addOnProgressListener { snapshot ->
                val total = snapshot.totalByteCount
                if (total > 0L) {
                    val frac = (snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.96f)
                    onProgress(0.15f + (frac * 0.82f))
                }
            }
            uploadTask.await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            if (!MediaStorageEngine.isRemoteHttpsUrl(downloadUrl)) {
                return@withContext Result.failure(IllegalStateException("Voice upload returned an invalid URL."))
            }

            val record = MediaAssetRecord(
                assetId = assetId,
                ownerUid = ownerUid,
                category = MediaFolder.CHAT_MEDIA.categoryKey,
                storagePath = storagePath,
                downloadUrl = downloadUrl,
                contentType = "audio/mp4",
                sizeBytes = fileSize,
                width = 0,
                height = 0,
                sha256 = sha256,
                sourceType = "upload",
                linkedCollection = "conversations/$safeConv/messages",
                linkedDocId = "",
                linkedField = "mediaUri"
            )
            runCatching {
                db.collection(MEDIA_ASSETS_COLLECTION).document(assetId).set(
                    mapOf(
                        "assetId" to record.assetId,
                        "ownerUid" to record.ownerUid,
                        "category" to record.category,
                        "storagePath" to record.storagePath,
                        "downloadUrl" to record.downloadUrl,
                        "contentType" to record.contentType,
                        "sizeBytes" to record.sizeBytes,
                        "width" to 0,
                        "height" to 0,
                        "sha256" to record.sha256,
                        "sourceType" to record.sourceType,
                        "linkedCollection" to record.linkedCollection,
                        "linkedDocId" to record.linkedDocId,
                        "linkedField" to record.linkedField,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            onProgress(1f)
            Result.success(UploadedMediaResult(record = record, deduplicated = false))
        } catch (e: Exception) {
            Log.e(TAG, "Voice note upload failed for conv=$convId", e)
            Result.failure(Exception(friendlyStorageError(e), e))
        }
    }

    private fun computeSha256FromUriStreaming(uri: Uri): String? {
        return runCatching {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    /**
     * Compresses and uploads raw image bytes (used by MediaMigrationManager for Base64 -> Cloud Storage migration).
     */
    suspend fun uploadRawImageBytes(
        rawBytes: ByteArray,
        mimeType: String,
        folder: MediaFolder,
        ownerUid: String,
        secondaryScopeId: String = "",
        linkedCollection: String = "",
        linkedDocId: String = "",
        linkedField: String = "",
        sourceType: String = "migrated_base64",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        try {
            val validation = MediaStorageEngine.validateImageInput(
                mimeType = mimeType,
                fileName = null,
                sizeBytes = rawBytes.size.toLong(),
                maxBytes = folder.maxRawInputBytes
            )
            if (validation is MediaValidationResult.Invalid) {
                return@withContext Result.failure(IllegalArgumentException(validation.reason))
            }

            val prepared = decodeAndCompressBytes(rawBytes, folder).getOrElse {
                return@withContext Result.failure(it)
            }

            uploadPreparedBytes(
                bytes = prepared.bytes,
                mimeType = prepared.mimeType,
                extension = prepared.extension,
                width = prepared.width,
                height = prepared.height,
                folder = folder,
                ownerUid = ownerUid,
                secondaryScopeId = secondaryScopeId,
                linkedCollection = linkedCollection,
                linkedDocId = linkedDocId,
                linkedField = linkedField,
                sourceType = sourceType,
                onProgress = onProgress
            )
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "Raw bytes upload OOM for folder=${folder.categoryKey}", oom)
            Result.failure(Exception("Image is too large for device memory. Please pick a smaller image."))
        } catch (e: Exception) {
            Log.e(TAG, "Raw bytes upload failed for folder=${folder.categoryKey}", e)
            Result.failure(Exception(friendlyStorageError(e), e))
        }
    }

    /**
     * Best-effort cleanup of an old Cloud Storage image AFTER its replacement has been verified & linked.
     * Never throws to the caller so UX is unaffected if the old object was already removed or shared.
     */
    suspend fun deleteStorageObjectByUrlIfOwned(downloadUrl: String?) = withContext(Dispatchers.IO) {
        if (!MediaStorageEngine.isCloudStorageUrl(downloadUrl)) return@withContext
        try {
            val ref = storage.getReferenceFromUrl(downloadUrl!!.trim())
            ref.delete().await()
        } catch (e: Exception) {
            Log.w(TAG, "Old Cloud Storage object cleanup skipped: ${e.message}")
        }
    }

    private suspend fun uploadPreparedBytes(
        bytes: ByteArray,
        mimeType: String,
        extension: String,
        width: Int,
        height: Int,
        folder: MediaFolder,
        ownerUid: String,
        secondaryScopeId: String,
        linkedCollection: String,
        linkedDocId: String,
        linkedField: String,
        sourceType: String,
        onProgress: (Float) -> Unit
    ): Result<UploadedMediaResult> {
        val sha256 = MediaStorageEngine.computeSha256Hex(bytes)
        val scopeKey = if (folder == MediaFolder.OFFICIAL_BANNER || folder == MediaFolder.OFFICIAL_ANNOUNCEMENT) {
            "official"
        } else {
            ownerUid
        }
        val assetId = MediaStorageEngine.buildAssetDocumentId(folder, scopeKey, sha256)
        val storagePath = MediaStorageEngine.buildStoragePath(
            folder = folder,
            ownerUid = ownerUid,
            sha256 = sha256,
            extension = extension,
            secondaryScopeId = secondaryScopeId
        )

        // Duplicate Upload Prevention: check if this exact content hash was already uploaded & verified
        val existingDoc = runCatching {
            db.collection(MEDIA_ASSETS_COLLECTION).document(assetId).get().await()
        }.getOrNull()

        if (existingDoc != null && existingDoc.exists()) {
            val existingRecord = existingDoc.toObject(
                MediaAssetRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (existingRecord != null && MediaStorageEngine.isRemoteHttpsUrl(existingRecord.downloadUrl)) {
                onProgress(1f)
                return Result.success(UploadedMediaResult(record = existingRecord, deduplicated = true))
            }
        }

        val storageRef = storage.reference.child(storagePath)
        val metadata = StorageMetadata.Builder()
            .setContentType(mimeType)
            .setCacheControl("public, max-age=31536000, immutable")
            .setCustomMetadata("ownerUid", ownerUid)
            .setCustomMetadata("category", folder.categoryKey)
            .setCustomMetadata("sha256", sha256)
            .build()

        val downloadUrlResult = runCatching {
            val uploadTask = storageRef.putBytes(bytes, metadata)
            uploadTask.addOnProgressListener { snapshot ->
                val total = snapshot.totalByteCount
                if (total > 0L) {
                    onProgress((snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 0.95f))
                }
            }
            uploadTask.await()
            storageRef.downloadUrl.await().toString()
        }

        val downloadUrl = downloadUrlResult.getOrElse { storageErr ->
            // If Firebase Cloud Storage bucket isn't initialized yet or returns 404/403 on an image,
            // fall back cleanly to a compact Firestore-safe JPEG data URI (<150 KB) so Moments & Profile
            // photos work 100% out-of-the-box and stay eligible for MediaMigrationManager once Storage is enabled.
            if (mimeType.startsWith("image/", ignoreCase = true)) {
                Log.w(TAG, "Cloud Storage unavailable (${storageErr.message}); using compact inline image fallback.")
                val inlineResult = encodeCompactInlineDataUri(
                    sourceBytes = bytes,
                    sourceMime = mimeType,
                    preserveTransparencyAndAnimation = folder.preserveTransparencyAndAnimation
                ) ?: return Result.failure(Exception(friendlyStorageError(storageErr as? Exception ?: Exception(storageErr)), storageErr))
                onProgress(1f)
                val fallbackRecord = MediaAssetRecord(
                    assetId = assetId,
                    ownerUid = ownerUid,
                    category = folder.categoryKey,
                    storagePath = "inline/$storagePath",
                    downloadUrl = inlineResult.first,
                    contentType = inlineResult.second,
                    sizeBytes = bytes.size.toLong(),
                    width = width,
                    height = height,
                    sha256 = sha256,
                    sourceType = "inline_fallback",
                    linkedCollection = linkedCollection,
                    linkedDocId = linkedDocId,
                    linkedField = linkedField
                )
                return Result.success(UploadedMediaResult(record = fallbackRecord, deduplicated = false))
            }
            return Result.failure(Exception(friendlyStorageError(storageErr as? Exception ?: Exception(storageErr)), storageErr))
        }

        if (!MediaStorageEngine.isRemoteHttpsUrl(downloadUrl)) {
            return Result.failure(IllegalStateException("Storage upload succeeded but returned an invalid URL."))
        }

        val metadataPayload = mutableMapOf<String, Any>(
            "ownerUid" to ownerUid,
            "category" to folder.categoryKey,
            "storagePath" to storagePath,
            "downloadUrl" to downloadUrl,
            "contentType" to mimeType,
            "sizeBytes" to bytes.size.toLong(),
            "width" to width,
            "height" to height,
            "sha256" to sha256,
            "sourceType" to sourceType,
            "linkedCollection" to linkedCollection.take(64),
            "linkedDocId" to linkedDocId.take(128),
            "linkedField" to linkedField.take(64),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        // Write asset metadata registry (non-fatal if Firestore rules lag, though rules allow it)
        runCatching {
            db.collection(MEDIA_ASSETS_COLLECTION).document(assetId).set(metadataPayload).await()
        }.onFailure { err ->
            Log.w(TAG, "mediaAssets metadata write warning for $assetId: ${err.message}")
        }

        onProgress(1f)
        val record = MediaAssetRecord(
            assetId = assetId,
            ownerUid = ownerUid,
            category = folder.categoryKey,
            storagePath = storagePath,
            downloadUrl = downloadUrl,
            contentType = mimeType,
            sizeBytes = bytes.size.toLong(),
            width = width,
            height = height,
            sha256 = sha256,
            sourceType = sourceType,
            linkedCollection = linkedCollection,
            linkedDocId = linkedDocId,
            linkedField = linkedField
        )
        return Result.success(UploadedMediaResult(record = record, deduplicated = false))
    }

    /**
     * Re-compresses image bytes into a Firestore-safe data URI (<= 175 KB raw / ~234 KB Base64).
     * When `preserveTransparencyAndAnimation` is true (custom PNG frames, GIF/WebP animations, badges),
     * keeps transparent PNG/WebP/GIF intact instead of flattening to opaque JPEG.
     */
    private fun encodeCompactInlineDataUri(
        sourceBytes: ByteArray,
        sourceMime: String = "image/jpeg",
        preserveTransparencyAndAnimation: Boolean = false
    ): Pair<String, String>? {
        return runCatching {
            if (preserveTransparencyAndAnimation) {
                val detected = detectMagicMime(sourceBytes) ?: sourceMime
                if (sourceBytes.size <= 175_000 && detected in setOf("image/png", "image/gif", "image/webp")) {
                    val b64 = android.util.Base64.encodeToString(sourceBytes, android.util.Base64.NO_WRAP)
                    return@runCatching "data:$detected;base64,$b64" to detected
                }
                val decoded = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size) ?: return null
                var edge = 512
                var compactBytes: ByteArray
                do {
                    val (tw, th) = MediaStorageEngine.computeTargetDimensions(decoded.width, decoded.height, edge)
                    val scaled = if (tw != decoded.width || th != decoded.height) {
                        Bitmap.createScaledBitmap(decoded, tw, th, true)
                    } else {
                        decoded
                    }
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                    compactBytes = out.toByteArray()
                    if (scaled !== decoded) scaled.recycle()
                    edge = (edge * 3) / 4
                } while (compactBytes.size > 175_000 && edge >= 160)
                decoded.recycle()
                if (compactBytes.isEmpty()) return null
                val b64 = android.util.Base64.encodeToString(compactBytes, android.util.Base64.NO_WRAP)
                return@runCatching "data:image/png;base64,$b64" to "image/png"
            }
            val decoded = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size) ?: return null
            val (tw, th) = MediaStorageEngine.computeTargetDimensions(decoded.width, decoded.height, 920)
            val scaled = if (tw != decoded.width || th != decoded.height) {
                Bitmap.createScaledBitmap(decoded, tw, th, true)
            } else {
                decoded
            }
            var quality = 84
            var compactBytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                compactBytes = out.toByteArray()
                quality -= 8
            } while (compactBytes.size > 168_000 && quality >= 36)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            if (compactBytes.isEmpty()) return null
            val b64 = android.util.Base64.encodeToString(compactBytes, android.util.Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64" to "image/jpeg"
        }.getOrNull()
    }

    private fun detectMagicMime(bytes: ByteArray): String? {
        if (bytes.size >= 6) {
            val isGif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte()
            if (isGif) return "image/gif"
        }
        if (bytes.size >= 8) {
            val isPng = (bytes[0].toInt() and 0xFF) == 0x89 && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            if (isPng) return "image/png"
        }
        if (bytes.size >= 12) {
            val isRiff = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
            val isWebp = bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            if (isRiff && isWebp) return "image/webp"
        }
        return null
    }

    private fun probeMimeTypeFromUri(uri: Uri): String? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
        opts.outMimeType?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun readStreamSize(uri: Uri): Long = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
            }
            total
        } ?: 0L
    }.getOrDefault(0L)

    private fun queryUriMetadata(uri: Uri): Pair<String?, Long> {
        var displayName: String? = null
        var size = -1L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        if (size <= 0L) {
            size = runCatching {
                appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
        }
        if (size <= 0L) {
            size = readStreamSize(uri)
        }
        return displayName to size
    }

    private fun decodeAndCompressUri(uri: Uri, folder: MediaFolder): Result<PreparedImage> {
        // 0. Lossless Transparency & Animation Preservation for Custom Virtual Store Assets (PNG / GIF / WebP)
        if (folder.preserveTransparencyAndAnimation) {
            val rawBytes = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (rawBytes != null && rawBytes.isNotEmpty()) {
                val magicMime = detectMagicMime(rawBytes)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                val w = bounds.outWidth.coerceAtLeast(0)
                val h = bounds.outHeight.coerceAtLeast(0)

                // Always keep animated GIF & WebP raw bytes untouched so animation frames + transparency survive 100%
                if (magicMime == "image/gif" || magicMime == "image/webp") {
                    if (rawBytes.size.toLong() <= folder.maxRawInputBytes) {
                        val ext = if (magicMime == "image/gif") "gif" else "webp"
                        return Result.success(PreparedImage(rawBytes, magicMime, ext, w, h))
                    }
                }
                // Keep transparent PNG raw bytes untouched when within size & dimension limits
                if (magicMime == "image/png" && rawBytes.size.toLong() <= folder.maxCompressedBytes &&
                    maxOf(w, h) <= folder.maxEdgePx
                ) {
                    return Result.success(PreparedImage(rawBytes, "image/png", "png", w, h))
                }
                // Oversized PNG/image -> scale cleanly with ARGB_8888 and lossless PNG alpha preservation
                val decoded = BitmapFactory.decodeByteArray(
                    rawBytes,
                    0,
                    rawBytes.size,
                    BitmapFactory.Options().apply {
                        inSampleSize = MediaStorageEngine.computeInSampleSize(w.coerceAtLeast(1), h.coerceAtLeast(1), folder.maxEdgePx)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                )
                if (decoded != null) {
                    val (tw, th) = MediaStorageEngine.computeTargetDimensions(decoded.width, decoded.height, folder.maxEdgePx)
                    val scaled = if (tw != decoded.width || th != decoded.height) {
                        Bitmap.createScaledBitmap(decoded, tw, th, true)
                    } else {
                        decoded
                    }
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    val outBytes = baos.toByteArray()
                    val finalW = scaled.width
                    val finalH = scaled.height
                    if (scaled !== decoded) scaled.recycle()
                    decoded.recycle()
                    if (outBytes.isNotEmpty()) {
                        return Result.success(PreparedImage(outBytes, "image/png", "png", finalW, finalH))
                    }
                }
            }
        }

        // 1. Primary path on Android 9+ (API 28+): ImageDecoder handles JPG/PNG/WebP/HEIC/HEIF
        //    with automatic EXIF orientation correction and hardware-safe target sizing.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decodedViaImageDecoder = runCatching {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (targetW, targetH) = MediaStorageEngine.computeTargetDimensions(
                        info.size.width,
                        info.size.height,
                        folder.maxEdgePx
                    )
                    decoder.setTargetSize(targetW, targetH)
                }
            }.getOrNull()
            if (decodedViaImageDecoder != null) {
                return compressBitmapForFolder(decodedViaImageDecoder, folder)
            }
        }

        // 2. Memory-safe two-pass BitmapFactory stream decode BEFORE loading raw bytes into RAM
        val safeStreamBitmap = com.example.core.SafeBitmapLoader.decodeSoftwareBitmapFromUri(
            context = appContext,
            uri = uri,
            maxEdgePx = folder.maxEdgePx
        )
        if (safeStreamBitmap != null) {
            return compressBitmapForFolder(safeStreamBitmap, folder)
        }

        // 3. Final fallback: bounded stream byte read (strictly capped to folder.maxRawInputBytes to prevent OOM)
        val rawBytes = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                val maxAllowed = folder.maxRawInputBytes.coerceAtMost(12L * 1024L * 1024L)
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxAllowed) {
                        return@use null
                    }
                    baos.write(buf, 0, read)
                }
                baos.toByteArray()
            }
        }.getOrNull()
        if (rawBytes != null && rawBytes.isNotEmpty()) {
            return decodeAndCompressBytes(rawBytes, folder)
        }

        return Result.failure(IllegalArgumentException("Unable to read selected image. Please pick a JPG, PNG, WebP, or HEIC photo."))
    }

    private fun decodeAndCompressBytes(rawBytes: ByteArray, folder: MediaFolder): Result<PreparedImage> {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            return Result.failure(IllegalArgumentException("Invalid raw image bytes."))
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = MediaStorageEngine.computeInSampleSize(
                boundsOpts.outWidth,
                boundsOpts.outHeight,
                folder.maxEdgePx
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return Result.failure(IllegalStateException("Failed to decode raw image bytes."))

        return compressBitmapForFolder(sampled, folder)
    }

    private fun compressBitmapForFolder(decoded: Bitmap, folder: MediaFolder): Result<PreparedImage> {
        val (targetW, targetH) = MediaStorageEngine.computeTargetDimensions(
            decoded.width,
            decoded.height,
            folder.maxEdgePx
        )
        val scaled = if (targetW != decoded.width || targetH != decoded.height) {
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        } else {
            decoded
        }

        val useWebp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val format = if (useWebp) {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.JPEG
        }
        val outMime = if (useWebp) "image/webp" else "image/jpeg"
        val outExt = if (useWebp) "webp" else "jpg"

        var quality = folder.compressionQuality
        var outputBytes: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            scaled.compress(format, quality, baos)
            outputBytes = baos.toByteArray()
            quality -= 8
        } while (outputBytes.size.toLong() > folder.maxCompressedBytes && quality >= 45)

        val finalW = scaled.width
        val finalH = scaled.height
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()

        if (outputBytes.isEmpty()) {
            return Result.failure(IllegalStateException("Image compression failed."))
        }
        if (outputBytes.size.toLong() > folder.maxCompressedBytes * 2) {
            return Result.failure(IllegalStateException("Compressed image is still too large. Please select a smaller image."))
        }

        return Result.success(
            PreparedImage(
                bytes = outputBytes,
                mimeType = outMime,
                extension = outExt,
                width = finalW,
                height = finalH
            )
        )
    }

    private fun friendlyStorageError(error: Exception): String {
        val msg = error.message.orEmpty()
        return when {
            msg.contains("User does not have permission", ignoreCase = true) ||
                msg.contains("403", ignoreCase = true) ->
                "Upload blocked by Storage permissions. Ensure you are signed in with the right account."
            msg.contains("Object does not exist", ignoreCase = true) ||
                msg.contains("404", ignoreCase = true) ||
                msg.contains("bucket", ignoreCase = true) ->
                "Firebase Cloud Storage bucket is not yet initialized in Firebase Console. Enable Storage and deploy storage.rules."
            msg.contains("network", ignoreCase = true) ||
                msg.contains("Unable to resolve host", ignoreCase = true) ->
                "Network error during upload. Check your connection and tap Retry."
            msg.isNotBlank() -> msg
            else -> "Image upload failed. Please try again."
        }
    }

    companion object {
        private const val TAG = "FirebaseMediaRepository"
        const val MEDIA_ASSETS_COLLECTION = "mediaAssets"
    }
}

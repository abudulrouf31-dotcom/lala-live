package com.example.data.media

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Resumable, idempotent Base64-to-Firebase-Cloud-Storage migration manager for LALA LIVE.
 *
 * Safety Guarantees:
 * - Never deletes or overwrites legacy Base64 data until the Cloud Storage upload succeeds,
 *   the HTTPS download URL is verified, and the Firestore document update succeeds.
 * - Persists completed item keys in SharedPreferences so interrupted migrations safely resume
 *   without duplicating uploads.
 * - Supports silent per-user self-migration on login AND full CEO global migration from Admin Settings.
 */
class MediaMigrationManager(
    context: Context,
    private val mediaRepository: FirebaseMediaRepository = FirebaseMediaRepository(context)
) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _progress = MutableStateFlow(MigrationProgress())
    val progress: StateFlow<MigrationProgress> = _progress.asStateFlow()

    private data class FieldMigrationJob(
        val key: String,
        val collection: String,
        val docId: String,
        val field: String,
        val folder: MediaFolder,
        val ownerUid: String,
        val currentValue: String?,
        val mirrorCollection: String? = null,
        val mirrorDocId: String? = null
    )

    private data class PostMediaListJob(
        val key: String,
        val postId: String,
        val authorUid: String,
        val index: Int,
        val currentValue: String?
    )

    /**
     * Automatically and safely migrates the signed-in user's own legacy Base64 avatar, cover,
     * and hosted live room covers to Firebase Cloud Storage so images persist cleanly across devices.
     */
    suspend fun migrateCurrentUserLegacyMedia(uid: String): MigrationProgress = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext MigrationProgress()
        val checkpoints = loadCheckpoints()
        val jobs = mutableListOf<FieldMigrationJob>()

        runCatching {
            val userSnap = db.collection("users").document(uid).get().await()
            if (userSnap.exists()) {
                val avatar = userSnap.getString("avatarUri")
                val cover = userSnap.getString("coverUri")
                if (MediaStorageEngine.isLegacyBase64Image(avatar)) {
                    jobs.add(
                        FieldMigrationJob(
                            key = "users/$uid/avatarUri",
                            collection = "users",
                            docId = uid,
                            field = "avatarUri",
                            folder = MediaFolder.USER_AVATAR,
                            ownerUid = uid,
                            currentValue = avatar,
                            mirrorCollection = "publicProfiles",
                            mirrorDocId = uid
                        )
                    )
                }
                if (MediaStorageEngine.isLegacyBase64Image(cover)) {
                    jobs.add(
                        FieldMigrationJob(
                            key = "users/$uid/coverUri",
                            collection = "users",
                            docId = uid,
                            field = "coverUri",
                            folder = MediaFolder.USER_COVER,
                            ownerUid = uid,
                            currentValue = cover,
                            mirrorCollection = "publicProfiles",
                            mirrorDocId = uid
                        )
                    )
                }
            }
        }.onFailure { Log.w(TAG, "Self-migration user scan skipped: ${it.message}") }

        runCatching {
            val rooms = db.collection("liveRooms")
                .whereEqualTo("hostUid", uid)
                .limit(20)
                .get()
                .await()
            rooms.documents.forEach { doc ->
                val cover = doc.getString("coverUri")
                if (MediaStorageEngine.isLegacyBase64Image(cover)) {
                    jobs.add(
                        FieldMigrationJob(
                            key = "liveRooms/${doc.id}/coverUri",
                            collection = "liveRooms",
                            docId = doc.id,
                            field = "coverUri",
                            folder = MediaFolder.LIVE_ROOM_COVER,
                            ownerUid = uid,
                            currentValue = cover
                        )
                    )
                }
            }
        }.onFailure { Log.w(TAG, "Self-migration liveRooms scan skipped: ${it.message}") }

        if (jobs.isEmpty()) {
            return@withContext MigrationProgress(completed = true, currentStep = "Profile media already on Cloud Storage")
        }

        executeFieldJobs(jobs, checkpoints, updatePublicProgress = false)
    }

    /**
     * CEO Global Cloud Media Migration:
     * Scans promoBanners, officialAnnouncements, liveRooms, users, publicProfiles, and squarePosts
     * for legacy Base64 images and migrates them safely to Firebase Cloud Storage with resume checkpoints.
     */
    suspend fun runCeoGlobalMigration(resumeFromCheckpoint: Boolean = true): MigrationProgress = withContext(Dispatchers.IO) {
        if (_progress.value.running) return@withContext _progress.value

        val checkpoints = if (resumeFromCheckpoint) loadCheckpoints() else mutableSetOf<String>().also { clearCheckpoints() }
        _progress.value = MigrationProgress(
            running = true,
            currentStep = "Scanning Firestore collections for legacy Base64 images..."
        )

        val fieldJobs = mutableListOf<FieldMigrationJob>()
        val postListJobs = mutableListOf<PostMediaListJob>()

        // 1. Promotional Banners & Event Posters
        runCatching {
            val snaps = db.collection("promoBanners").limit(100).get().await()
            snaps.documents.forEach { doc ->
                val mediaUrl = doc.getString("mediaUrl")
                fieldJobs.add(
                    FieldMigrationJob(
                        key = "promoBanners/${doc.id}/mediaUrl",
                        collection = "promoBanners",
                        docId = doc.id,
                        field = "mediaUrl",
                        folder = MediaFolder.OFFICIAL_BANNER,
                        ownerUid = doc.getString("createdByUid") ?: "ceo",
                        currentValue = mediaUrl
                    )
                )
            }
        }.onFailure { Log.w(TAG, "Banner scan error: ${it.message}") }

        // 2. Official CEO Announcements
        runCatching {
            val snaps = db.collection("officialAnnouncements").limit(100).get().await()
            snaps.documents.forEach { doc ->
                val imageUrl = doc.getString("imageUrl")
                fieldJobs.add(
                    FieldMigrationJob(
                        key = "officialAnnouncements/${doc.id}/imageUrl",
                        collection = "officialAnnouncements",
                        docId = doc.id,
                        field = "imageUrl",
                        folder = MediaFolder.OFFICIAL_ANNOUNCEMENT,
                        ownerUid = doc.getString("createdByUid") ?: "ceo",
                        currentValue = imageUrl
                    )
                )
            }
        }.onFailure { Log.w(TAG, "Announcement scan error: ${it.message}") }

        // 3. Live Room Covers
        runCatching {
            val snaps = db.collection("liveRooms").limit(120).get().await()
            snaps.documents.forEach { doc ->
                val hostUid = doc.getString("hostUid").orEmpty().ifBlank { doc.id }
                fieldJobs.add(
                    FieldMigrationJob(
                        key = "liveRooms/${doc.id}/coverUri",
                        collection = "liveRooms",
                        docId = doc.id,
                        field = "coverUri",
                        folder = MediaFolder.LIVE_ROOM_COVER,
                        ownerUid = hostUid,
                        currentValue = doc.getString("coverUri")
                    )
                )
            }
        }.onFailure { Log.w(TAG, "LiveRooms scan error: ${it.message}") }

        // 4. User Avatars & Profile Covers (updates both `users` and `publicProfiles` together)
        runCatching {
            val snaps = db.collection("users").limit(200).get().await()
            snaps.documents.forEach { doc ->
                val uid = doc.id
                fieldJobs.add(
                    FieldMigrationJob(
                        key = "users/$uid/avatarUri",
                        collection = "users",
                        docId = uid,
                        field = "avatarUri",
                        folder = MediaFolder.USER_AVATAR,
                        ownerUid = uid,
                        currentValue = doc.getString("avatarUri"),
                        mirrorCollection = "publicProfiles",
                        mirrorDocId = uid
                    )
                )
                fieldJobs.add(
                    FieldMigrationJob(
                        key = "users/$uid/coverUri",
                        collection = "users",
                        docId = uid,
                        field = "coverUri",
                        folder = MediaFolder.USER_COVER,
                        ownerUid = uid,
                        currentValue = doc.getString("coverUri"),
                        mirrorCollection = "publicProfiles",
                        mirrorDocId = uid
                    )
                )
            }
        }.onFailure { Log.w(TAG, "Users scan error: ${it.message}") }

        // 5. Moments Posts (`authorAvatarUri` + `mediaUris` array elements)
        runCatching {
            val snaps = db.collection("squarePosts").limit(150).get().await()
            snaps.documents.forEach { doc ->
                val authorUid = doc.getString("authorUid").orEmpty().ifBlank { "user" }
                fieldJobs.add(
                    FieldMigrationJob(
                        key = "squarePosts/${doc.id}/authorAvatarUri",
                        collection = "squarePosts",
                        docId = doc.id,
                        field = "authorAvatarUri",
                        folder = MediaFolder.USER_AVATAR,
                        ownerUid = authorUid,
                        currentValue = doc.getString("authorAvatarUri")
                    )
                )
                @Suppress("UNCHECKED_CAST")
                val mediaUris = doc.get("mediaUris") as? List<String> ?: emptyList()
                mediaUris.forEachIndexed { idx, value ->
                    postListJobs.add(
                        PostMediaListJob(
                            key = "squarePosts/${doc.id}/mediaUris[$idx]",
                            postId = doc.id,
                            authorUid = authorUid,
                            index = idx,
                            currentValue = value
                        )
                    )
                }
            }
        }.onFailure { Log.w(TAG, "SquarePosts scan error: ${it.message}") }

        val firstPass = executeFieldJobs(fieldJobs, checkpoints, updatePublicProgress = true)

        if (postListJobs.isEmpty()) {
            _progress.value = firstPass
            return@withContext firstPass
        }

        // Migrate `squarePosts.mediaUris` list elements safely
        val postPass = MediaStorageEngine.runResumableMigrationBatch(
            items = postListJobs,
            completedCheckpoints = checkpoints,
            keyOf = { it.key },
            valueOf = { it.currentValue },
            uploadAndVerify = { job, parsed ->
                mediaRepository.uploadRawImageBytes(
                    rawBytes = parsed.bytes,
                    mimeType = parsed.mimeType,
                    folder = MediaFolder.MOMENT_POST,
                    ownerUid = job.authorUid,
                    linkedCollection = "squarePosts",
                    linkedDocId = job.postId,
                    linkedField = "mediaUris"
                ).map { it.record.downloadUrl }
            },
            linkToFirestore = { job, downloadUrl ->
                runCatching {
                    val postRef = db.collection("squarePosts").document(job.postId)
                    db.runTransaction { tx ->
                        val snap = tx.get(postRef)
                        @Suppress("UNCHECKED_CAST")
                        val currentList = (snap.get("mediaUris") as? List<String>)?.toMutableList()
                            ?: return@runTransaction
                        if (job.index in currentList.indices) {
                            currentList[job.index] = downloadUrl
                            tx.update(
                                postRef,
                                mapOf(
                                    "mediaUris" to currentList,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }.await()
                    Unit
                }
            },
            onCheckpointSaved = { saveCheckpoint(it) },
            onProgress = { sub ->
                _progress.value = mergeProgress(firstPass, sub)
            }
        )

        val combined = mergeProgress(firstPass, postPass)
        _progress.value = combined
        combined
    }

    fun resetCheckpoints() {
        clearCheckpoints()
        _progress.value = MigrationProgress(
            currentStep = "Checkpoint cleared — ready for fresh scan"
        )
    }

    private suspend fun executeFieldJobs(
        jobs: List<FieldMigrationJob>,
        checkpoints: MutableSet<String>,
        updatePublicProgress: Boolean
    ): MigrationProgress {
        return MediaStorageEngine.runResumableMigrationBatch(
            items = jobs,
            completedCheckpoints = checkpoints,
            keyOf = { it.key },
            valueOf = { it.currentValue },
            uploadAndVerify = { job, parsed ->
                mediaRepository.uploadRawImageBytes(
                    rawBytes = parsed.bytes,
                    mimeType = parsed.mimeType,
                    folder = job.folder,
                    ownerUid = job.ownerUid,
                    linkedCollection = job.collection,
                    linkedDocId = job.docId,
                    linkedField = job.field
                ).map { it.record.downloadUrl }
            },
            linkToFirestore = { job, downloadUrl ->
                runCatching {
                    val updates = mapOf(
                        job.field to downloadUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection(job.collection).document(job.docId).update(updates).await()
                    if (!job.mirrorCollection.isNullOrBlank() && !job.mirrorDocId.isNullOrBlank()) {
                        runCatching {
                            db.collection(job.mirrorCollection).document(job.mirrorDocId).update(updates).await()
                        }
                    }
                    Unit
                }
            },
            onCheckpointSaved = { saveCheckpoint(it) },
            onProgress = { p -> if (updatePublicProgress) _progress.value = p }
        )
    }

    private fun mergeProgress(a: MigrationProgress, b: MigrationProgress): MigrationProgress {
        val totalFailed = a.failedCount + b.failedCount
        val totalMigrated = a.migratedCount + b.migratedCount
        val totalCloud = a.skippedAlreadyCloud + b.skippedAlreadyCloud
        return MigrationProgress(
            running = b.running,
            completed = !b.running,
            currentStep = if (b.running) {
                b.currentStep
            } else if (totalFailed == 0) {
                "Migration complete: $totalMigrated migrated, $totalCloud already on Cloud Storage"
            } else {
                "Completed with $totalFailed error(s) — tap Resume to retry safely"
            },
            totalScanned = a.totalScanned + b.totalScanned,
            base64Found = a.base64Found + b.base64Found,
            migratedCount = totalMigrated,
            skippedAlreadyCloud = totalCloud,
            skippedCheckpoint = a.skippedCheckpoint + b.skippedCheckpoint,
            failedCount = totalFailed,
            lastError = b.lastError ?: a.lastError,
            recentLogs = (a.recentLogs + b.recentLogs).takeLast(14)
        )
    }

    private fun loadCheckpoints(): MutableSet<String> =
        prefs.getStringSet(KEY_COMPLETED_ITEMS, emptySet())?.toMutableSet() ?: mutableSetOf()

    private fun saveCheckpoint(key: String) {
        val current = loadCheckpoints()
        current.add(key)
        prefs.edit().putStringSet(KEY_COMPLETED_ITEMS, current).apply()
    }

    private fun clearCheckpoints() {
        prefs.edit().remove(KEY_COMPLETED_ITEMS).apply()
    }

    companion object {
        private const val TAG = "MediaMigrationManager"
        private const val PREFS_NAME = "lala_media_migration_checkpoint"
        private const val KEY_COMPLETED_ITEMS = "completed_keys"
    }
}

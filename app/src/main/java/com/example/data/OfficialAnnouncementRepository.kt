package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.annotation.Keep
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class OfficialAnnouncement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val dateLabel: String = "",
    val imageUrl: String? = null,
    val actionLabel: String? = "Check for Details",
    val actionTarget: String? = "gift_center",
    val themeKey: String? = "magic_feast",
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object DefaultOfficialAnnouncements {
    fun list(): List<OfficialAnnouncement> = listOf(
        OfficialAnnouncement(
            id = "default_magic_feast",
            title = "Magic Feast is Now Live!",
            body = "The curtain is rising, and the magic begins! The brand-new Magic Feast limited-time Gift Collection is now live on Lala Live.",
            dateLabel = "2026-07-21 13:40",
            imageUrl = null,
            actionLabel = "Check for Details",
            actionTarget = "gift_center",
            themeKey = "magic_feast",
            active = true
        ),
        OfficialAnnouncement(
            id = "default_surprise_shop",
            title = "The Surprise Shop is here!",
            body = "All the rare gifts are here — each one collectible and exclusive to you. Check them out now in the Lala Live Store!",
            dateLabel = "2026-05-22 08:22",
            imageUrl = null,
            actionLabel = "Check for Details",
            actionTarget = "store",
            themeKey = "surprise_shop",
            active = true
        )
    )
}

class OfficialAnnouncementRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    private suspend fun <T> safeCall(
        operation: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            val fsCause = generateSequence<Throwable>(e) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException }
            if (fsCause != null) {
                handleFirestoreError(fsCause, operation, path)
                Result.failure(fsCause)
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, operation, path)
            Result.failure(e)
        }
    }

    /** Real-time stream of active Official Announcements visible to every signed-in user. */
    fun observeActiveAnnouncements(): Flow<List<OfficialAnnouncement>> = callbackFlow {
        val path = "officialAnnouncements"
        val reg = db.collection("officialAnnouncements")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(DefaultOfficialAnnouncements.list())
                    return@addSnapshotListener
                }
                val remote = snap?.documents?.mapNotNull {
                    it.toObject(OfficialAnnouncement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.filter { it.active }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    ?: emptyList()
                // Always show CEO-published announcements first, plus default Lala Live showcase cards if none exist yet
                val merged = if (remote.isNotEmpty()) remote else DefaultOfficialAnnouncements.list()
                trySend(merged)
            }
        awaitClose { reg.remove() }
    }

    /** Full list for CEO Official Announcements management portal. */
    fun observeAllForCeo(): Flow<List<OfficialAnnouncement>> = callbackFlow {
        val path = "officialAnnouncements"
        val reg = db.collection("officialAnnouncements")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(OfficialAnnouncement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Encodes a Photo Picker image URI into a compact Base64 JPEG data URI so all registered users see it across devices. */
    suspend fun encodePickedBannerToDataUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val stream = appContext.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected image"))
            val original = stream.use { BitmapFactory.decodeStream(it) }
                ?: return@withContext Result.failure(IllegalStateException("Unsupported image format"))

            val maxDim = 760
            val scale = minOf(maxDim.toFloat() / original.width.coerceAtLeast(1), maxDim.toFloat() / original.height.coerceAtLeast(1), 1f)
            val targetW = (original.width * scale).toInt().coerceAtLeast(1)
            val targetH = (original.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original

            var quality = 76
            var encoded: String
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                encoded = "data:image/jpeg;base64,$b64"
                quality -= 12
            } while (encoded.length > 220_000 && quality >= 28)

            if (scaled !== original) scaled.recycle()
            original.recycle()

            if (encoded.length > 245_000) {
                Result.failure(IllegalStateException("Image is too large after compression. Pick a smaller image or paste an image URL."))
            } else {
                Result.success(encoded)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishAnnouncement(
        title: String,
        body: String,
        dateLabel: String,
        imageUrl: String?,
        actionLabel: String,
        actionTarget: String,
        themeKey: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val annId = "ann_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "officialAnnouncements/$annId"
        val cleanDate = dateLabel.trim().ifBlank {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        }.take(40)

        return safeCall(OperationType.CREATE, path) {
            val payload = mutableMapOf<String, Any?>(
                "title" to title.trim().take(120),
                "body" to body.trim().take(1500),
                "dateLabel" to cleanDate,
                "imageUrl" to imageUrl?.trim()?.takeIf { it.isNotBlank() }?.take(248000),
                "actionLabel" to actionLabel.trim().ifBlank { "Check for Details" }.take(60),
                "actionTarget" to actionTarget.trim().ifBlank { "gift_center" }.take(60),
                "themeKey" to themeKey.trim().ifBlank { "magic_feast" }.take(40),
                "active" to true,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("officialAnnouncements").document(annId).set(payload).await()
            annId
        }
    }

    suspend fun deleteAnnouncement(announcementId: String): Result<Unit> {
        val path = "officialAnnouncements/$announcementId"
        return safeCall(OperationType.DELETE, path) {
            db.collection("officialAnnouncements").document(announcementId).delete().await()
        }
    }
}

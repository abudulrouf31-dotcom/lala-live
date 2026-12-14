package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class SocialEconomyRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    private fun uid(): String = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")

    fun isCurrentUserCeo(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(CEO_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    private suspend fun <T> safeCall(
        op: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            val fs = generateSequence<Throwable>(e) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException }
            if (fs != null) {
                handleFirestoreError(fs, op, path)
                Result.failure(fs)
            } else throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }

    /** Copies a picked Photo Picker URI into app-internal filesDir so it persists reliably without broad storage permissions. */
    suspend fun persistPickedMediaUri(sourceUri: Uri, prefix: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val mediaDir = File(appContext.filesDir, "lala_media").apply { mkdirs() }
            val mime = appContext.contentResolver.getType(sourceUri) ?: "image/jpeg"
            val ext = when {
                mime.contains("video") -> "mp4"
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                else -> "jpg"
            }
            val outFile = File(mediaDir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected media"))
            Result.success(Uri.fromFile(outFile).toString())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- 1. PUBLIC PROFILE DIRECTORY & PROFILE MEDIA / PRIVACY ---

    suspend fun syncPublicProfile(profile: UserProfile): Result<Unit> {
        val targetUid = profile.userId.ifBlank { uid() }
        val path = "publicProfiles/$targetUid"
        return safeCall(OperationType.WRITE, path) {
            val rawIdClean = profile.lalaId.trim()
                .replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[^a-zA-Z0-9_-]"), "")
            val cleanLalaId = if (rawIdClean.length in 4..24) {
                rawIdClean
            } else {
                rawIdClean.padStart(4, '5').take(24).ifBlank { "5000000" }
            }
            val cleanDisplayName = profile.displayName.trim().ifBlank { "Creator" }.take(60)
            val cleanCountryName = (profile.countryName ?: "Global").trim().ifBlank { "Global" }.take(60)
            val validPrivacy = if (profile.profilePrivacy in setOf("public", "friends", "private")) {
                profile.profilePrivacy
            } else {
                "public"
            }
            val validFaceStatus = if (profile.faceVerificationStatus in setOf(
                    "pending_verification", "processing", "verified",
                    "duplicate_detected", "ceo_approval_required", "rejected", "revoked"
                )
            ) {
                profile.faceVerificationStatus
            } else {
                "pending_verification"
            }
            val map = mutableMapOf<String, Any?>(
                "userId" to targetUid,
                "lalaId" to cleanLalaId,
                "lalaIdLower" to cleanLalaId.lowercase(),
                "displayName" to cleanDisplayName,
                "displayNameLower" to cleanDisplayName.lowercase(),
                "bio" to (profile.bio ?: "").take(240),
                "countryCode" to profile.countryCode.trim().ifBlank { "US" }.take(8),
                "countryName" to cleanCountryName,
                "countryLower" to cleanCountryName.lowercase(),
                "avatarUri" to WalletEconomyCalculator.sanitizeMediaUri(profile.avatarUri),
                "coverUri" to WalletEconomyCalculator.sanitizeMediaUri(profile.coverUri),
                "profilePrivacy" to validPrivacy,
                "vipTier" to profile.vipTier.coerceIn(0, 10),
                "vipExpiresAtMillis" to profile.vipExpiresAtMillis.coerceAtLeast(0L),
                "userLevel" to profile.userLevel.coerceIn(1, 100),
                "totalGiftedCoins" to profile.totalGiftedCoins.coerceAtLeast(0L),
                "wealthLevel" to profile.userLevel.coerceIn(1, 100),
                "charmLevel" to profile.charmLevel.coerceAtLeast(1),
                "streamingLevel" to profile.streamingLevel.coerceIn(1, 25),
                "streamingXp" to profile.streamingXp.coerceAtLeast(0L),
                "equippedFrameId" to profile.equippedFrameId?.take(64)?.takeIf { it.isNotBlank() },
                "equippedFrameUrl" to WalletEconomyCalculator.sanitizeMediaUri(profile.equippedFrameUrl),
                "equippedLiveFrameId" to profile.equippedLiveFrameId?.take(64)?.takeIf { it.isNotBlank() },
                "equippedLiveFrameUrl" to WalletEconomyCalculator.sanitizeMediaUri(profile.equippedLiveFrameUrl),
                "equippedEntryEffectId" to profile.equippedEntryEffectId?.take(64)?.takeIf { it.isNotBlank() },
                "equippedEntryEffectUrl" to WalletEconomyCalculator.sanitizeMediaUri(profile.equippedEntryEffectUrl),
                "equippedBadgeId" to profile.equippedBadgeId?.take(64)?.takeIf { it.isNotBlank() },
                "equippedBadgeUrl" to WalletEconomyCalculator.sanitizeMediaUri(profile.equippedBadgeUrl),
                "specialBadge" to profile.specialBadge?.take(40),
                "coinSellerBadge" to profile.coinSellerBadge,
                "hostVerified" to profile.hostVerified,
                "faceVerificationStatus" to validFaceStatus,
                "blueTickVerified" to (profile.blueTickVerified && validFaceStatus == "verified"),
                "online" to profile.online,
                "followersCount" to profile.followersCount.coerceAtLeast(0),
                "followingCount" to profile.followingCount.coerceAtLeast(0),
                "friendsCount" to profile.friendsCount.coerceAtLeast(0),
                "totalLikes" to profile.totalLikes.coerceAtLeast(0),
                "receivedGiftsCount" to profile.receivedGiftsCount.coerceAtLeast(0),
                "rewardPointsTotal" to profile.rewardPointsBalance.coerceAtLeast(0),
                "agencyUid" to profile.hostAgencyUid?.take(128),
                "agencyName" to profile.agencyName?.take(80),
                "agencyCode" to profile.agencyCode?.take(24),
                "currentLiveRoomId" to profile.currentLiveRoomId?.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("publicProfiles").document(targetUid).set(map, SetOptions.merge()).await()
        }
    }

    /**
     * Updates the user's real-time Live / Party Seat presence on both `publicProfiles/{uid}` and
     * `users/{uid}` so any user viewing their Profile or Moments sees a live indicator and can
     * jump directly into the broadcast or party room.
     */
    suspend fun updatePublicLivePresence(
        roomId: String?,
        roomType: String?
    ): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.success(Unit)
        return safeCall(OperationType.UPDATE, "publicProfiles/$myUid") {
            val cleanRoomId = roomId?.trim()?.take(128)?.takeIf { it.isNotEmpty() }
            val cleanRoomType = roomType?.trim()?.take(32)?.takeIf { it.isNotEmpty() }
            val pubUpdate = mapOf<String, Any?>(
                "currentLiveRoomId" to (cleanRoomId ?: FieldValue.delete()),
                "currentLiveRoomType" to (cleanRoomType ?: FieldValue.delete()),
                "online" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            runCatching {
                db.collection("publicProfiles").document(myUid).update(pubUpdate).await()
            }
            runCatching {
                db.collection("users").document(myUid).update(
                    mapOf<String, Any>(
                        "currentLiveRoomId" to (cleanRoomId ?: FieldValue.delete()),
                        "online" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    fun observePublicProfiles(limit: Long = 100L): Flow<List<PublicProfile>> = callbackFlow {
        val reg = db.collection("publicProfiles")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "publicProfiles")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    FirestoreProfileParser.safeToPublicProfile(it)
                }?.sortedByDescending { it.online } ?: emptyList()
                if (snap?.metadata?.isFromCache == false) {
                    val myUidNow = auth.currentUser?.uid
                    list.firstOrNull { it.userId == myUidNow && it.online }?.updatedAt?.seconds
                        ?.takeIf { it > 0L }
                        ?.let { freshSec ->
                            com.example.data.live.LiveRoomLifecycleEngine.calibrateServerClockOffset(freshSec * 1000L)
                        }
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun fetchPublicProfileByUid(uid: String): Result<PublicProfile?> =
        safeCall(OperationType.GET, "publicProfiles/$uid") {
            val clean = uid.trim()
            if (clean.isEmpty()) return@safeCall null
            val snap = db.collection("publicProfiles").document(clean).get().await()
            if (!snap.exists()) null
            else FirestoreProfileParser.safeToPublicProfile(snap)
        }

    /** Paginated loader for directory browsing beyond the initial live window. */
    suspend fun loadPublicProfilesPage(
        pageSize: Long = 40L,
        lastUserId: String? = null
    ): Result<List<PublicProfile>> = safeCall(OperationType.LIST, "publicProfiles") {
        var query: Query = db.collection("publicProfiles")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(pageSize.coerceIn(10L, 100L))
        if (!lastUserId.isNullOrBlank()) {
            val anchor = db.collection("publicProfiles").document(lastUserId).get().await()
            if (anchor.exists()) {
                query = query.startAfter(anchor)
            }
        }
        query.get().await().documents.mapNotNull {
            FirestoreProfileParser.safeToPublicProfile(it)
        }
    }

    /**
     * Indexed, cursor-paginated global search across ALL registered users in `publicProfiles`.
     * Never downloads the entire user collection; every Firestore read is strictly bounded by [pageSize].
     */
    suspend fun searchAllRegisteredUsersPaginated(
        rawQuery: String,
        pageSize: Int = 20,
        lastUserId: String? = null
    ): Result<GlobalUserSearchPage> = safeCall(OperationType.LIST, "publicProfiles") {
        val parsed = CeoAdminEconomyEngine.normalizeQuery(rawQuery)
        val q = parsed.raw
        val safePageSize = pageSize.coerceIn(5, 40).toLong()
        if (q.isEmpty()) {
            return@safeCall GlobalUserSearchPage(emptyList(), null, false)
        }

        val results = linkedMapOf<String, PublicProfile>()
        val qLower = parsed.lower
        val strippedId = parsed.strippedId
        val numericId = parsed.digitsOnly
        var lastPrimaryCursorId: String? = null
        var hasMore = false

        val anchorDoc = if (!lastUserId.isNullOrBlank()) {
            runCatching { db.collection("publicProfiles").document(lastUserId).get().await() }
                .getOrNull()
                ?.takeIf { it.exists() }
        } else null

        // Helper: server-first query with cache fallback so newly registered or changed IDs appear immediately
        suspend fun queryServerFirst(query: Query): List<DocumentSnapshot> {
            return runCatching {
                query.get(com.google.firebase.firestore.Source.SERVER).await().documents
            }.getOrElse {
                runCatching { query.get().await().documents }.getOrDefault(emptyList())
            }
        }

        // 1) First page: direct exact lookups by Lala ID (numeric & custom alphanumeric), lalaIdLower, and UID
        if (anchorDoc == null) {
            val exactCandidates = linkedSetOf<String>().apply {
                if (numericId.length >= 2) add(numericId)
                if (strippedId.length >= 2) {
                    add(strippedId)
                    add(strippedId.uppercase())
                }
                if (q.length >= 2) add(q)
            }
            for (candidate in exactCandidates) {
                queryServerFirst(
                    db.collection("publicProfiles")
                        .whereEqualTo("lalaId", candidate)
                        .limit(10)
                ).mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                    .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
            }
            numericId.takeIf { it.length in 4..18 }?.toLongOrNull()?.let { numCandidate ->
                queryServerFirst(
                    db.collection("publicProfiles")
                        .whereEqualTo("lalaId", numCandidate)
                        .limit(10)
                ).mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                    .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
            }
            if (strippedId.length >= 2) {
                queryServerFirst(
                    db.collection("publicProfiles")
                        .whereEqualTo("lalaIdLower", strippedId)
                        .limit(10)
                ).mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                    .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
            }
            if (q.length >= 6 && !q.contains(" ")) {
                runCatching {
                    val ref = db.collection("publicProfiles").document(q)
                    val snap = runCatching { ref.get(com.google.firebase.firestore.Source.SERVER).await() }
                        .getOrElse { ref.get().await() }
                    val directDoc = FirestoreProfileParser.safeToPublicProfile(snap)
                    if (directDoc != null && directDoc.userId.isNotBlank()) {
                        results[directDoc.userId] = directDoc
                    }
                }
            }
        }

        // 2) Indexed Lala ID prefix queries (both numeric lalaId and case-insensitive lalaIdLower)
        if (numericId.length >= 2) {
            var idQuery: Query = db.collection("publicProfiles")
                .orderBy("lalaId")
                .startAt(numericId)
                .endAt(numericId + "\uf8ff")
                .limit(safePageSize)
            if (anchorDoc != null && anchorDoc.getString("lalaId") != null) {
                idQuery = idQuery.startAfter(anchorDoc)
            }
            val idDocs = queryServerFirst(idQuery)
            idDocs.mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
            if (idDocs.size >= safePageSize) {
                hasMore = true
                lastPrimaryCursorId = idDocs.lastOrNull()?.id
            }
        }
        if (strippedId.length >= 2 && strippedId != numericId && anchorDoc == null) {
            val lowerIdDocs = queryServerFirst(
                db.collection("publicProfiles")
                    .orderBy("lalaIdLower")
                    .startAt(strippedId)
                    .endAt(strippedId + "\uf8ff")
                    .limit(safePageSize)
            )
            lowerIdDocs.mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
        }

        // 3) Indexed case-insensitive displayNameLower prefix query (paginated)
        var nameLowerQuery: Query = db.collection("publicProfiles")
            .orderBy("displayNameLower")
            .startAt(qLower)
            .endAt(qLower + "\uf8ff")
            .limit(safePageSize)
        if (anchorDoc != null && anchorDoc.getString("displayNameLower") != null) {
            nameLowerQuery = nameLowerQuery.startAfter(anchorDoc)
        }
        val nameLowerDocs = runCatching { nameLowerQuery.get().await().documents }.getOrDefault(emptyList())
        nameLowerDocs.mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
            .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
        if (nameLowerDocs.size >= safePageSize) {
            hasMore = true
            lastPrimaryCursorId = nameLowerDocs.lastOrNull()?.id
        }

        // 4) Legacy displayName prefix fallback (for profiles written before displayNameLower existed)
        if (results.size < safePageSize && anchorDoc == null) {
            val capitalized = q.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            val prefixes = linkedSetOf(q, capitalized)
            for (prefix in prefixes) {
                val legacyDocs = runCatching {
                    db.collection("publicProfiles")
                        .orderBy("displayName")
                        .startAt(prefix)
                        .endAt(prefix + "\uf8ff")
                        .limit(safePageSize)
                        .get().await().documents
                }.getOrDefault(emptyList())
                legacyDocs.mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                    .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
            }
        }

        // 5) Indexed countryLower prefix search (so searching "Pakistan", "USA", etc. finds users globally)
        if (results.size < safePageSize && qLower.length >= 2 && anchorDoc == null) {
            val countryDocs = runCatching {
                db.collection("publicProfiles")
                    .orderBy("countryLower")
                    .startAt(qLower)
                    .endAt(qLower + "\uf8ff")
                    .limit(12)
                    .get().await().documents
            }.getOrDefault(emptyList())
            countryDocs.mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
                .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
        }

        // 6) Bounded contains fallback on first page if indexed queries found nothing
        //    (covers legacy prefixed lalaIds like "ID:20052849" or mid-word displayName searches)
        if (results.isEmpty() && anchorDoc == null && (numericId.length >= 2 || qLower.length >= 2)) {
            val sampleDocs = queryServerFirst(db.collection("publicProfiles").limit(400))
                .mapNotNull { FirestoreProfileParser.safeToPublicProfile(it) }
            GlobalUserSearchStore.rankPublicProfilesByQuery(sampleDocs, rawQuery)
                .take(safePageSize.toInt())
                .forEach { if (it.userId.isNotBlank()) results[it.userId] = it }
        }

        // 7) Privileged users-collection fallback for CEO/Staff (also auto-backfills missing publicProfiles)
        val callerIsCeo = auth.currentUser?.email.equals(CEO_ADMIN_EMAIL, ignoreCase = true)
        if (results.isEmpty() && anchorDoc == null && callerIsCeo) {
            val matchedUsers = linkedMapOf<String, UserProfile>()
            val userIdCandidates = linkedSetOf<String>().apply {
                if (numericId.length >= 2) add(numericId)
                if (strippedId.length >= 2) {
                    add(strippedId)
                    add(strippedId.uppercase())
                }
                if (q.length >= 2) add(q)
            }
            for (cand in userIdCandidates) {
                queryServerFirst(db.collection("users").whereEqualTo("lalaId", cand).limit(10))
                    .mapNotNull { FirestoreProfileParser.safeToUserProfile(it) }
                    .forEach { if (it.userId.isNotBlank()) matchedUsers[it.userId] = it }
            }
            numericId.takeIf { it.length in 4..18 }?.toLongOrNull()?.let { numCandidate ->
                queryServerFirst(db.collection("users").whereEqualTo("lalaId", numCandidate).limit(10))
                    .mapNotNull { FirestoreProfileParser.safeToUserProfile(it) }
                    .forEach { if (it.userId.isNotBlank()) matchedUsers[it.userId] = it }
            }
            if (matchedUsers.isEmpty()) {
                val allUsers = queryServerFirst(db.collection("users").limit(300))
                    .mapNotNull { FirestoreProfileParser.safeToUserProfile(it) }
                allUsers.filter { CeoAdminEconomyEngine.matchUser(rawQuery, it) != null }
                    .take(safePageSize.toInt())
                    .forEach { if (it.userId.isNotBlank()) matchedUsers[it.userId] = it }
            }
            matchedUsers.values.forEach { u ->
                runCatching { syncPublicProfile(u) }
                results[u.userId] = PublicProfile(
                    id = u.userId,
                    userId = u.userId,
                    lalaId = u.lalaId,
                    displayName = u.displayName,
                    countryCode = u.countryCode,
                    countryName = u.countryName,
                    avatarUri = u.avatarUri,
                    vipTier = u.vipTier,
                    userLevel = u.userLevel,
                    streamingLevel = u.streamingLevel,
                    hostVerified = u.hostVerified,
                    blueTickVerified = u.hasActiveBlueTick(),
                    faceVerificationStatus = u.faceVerificationStatus,
                    online = u.online,
                    followersCount = u.followersCount,
                    followingCount = u.followingCount,
                    friendsCount = u.friendsCount,
                    agencyUid = u.hostAgencyUid,
                    agencyName = u.agencyName,
                    agencyCode = u.agencyCode
                )
            }
        }

        val rankedUsers = if (anchorDoc == null) {
            GlobalUserSearchStore.rankPublicProfilesByQuery(results.values.toList(), rawQuery)
                .ifEmpty { results.values.toList() }
        } else {
            results.values.toList()
        }

        GlobalUserSearchPage(
            users = rankedUsers,
            lastCursorUserId = lastPrimaryCursorId ?: rankedUsers.lastOrNull()?.userId,
            hasMore = hasMore
        )
    }

    /** Direct indexed lookup by numeric Lala ID or UID with bounded fallback. */
    suspend fun searchPublicProfilesByQuery(rawQuery: String): Result<List<PublicProfile>> =
        searchAllRegisteredUsersPaginated(rawQuery = rawQuery, pageSize = 25, lastUserId = null)
            .map { it.users }

    suspend fun updateProfileMediaAndPrivacy(
        avatarUri: String? = null,
        coverUri: String? = null,
        profilePrivacy: String? = null,
        online: Boolean? = null
    ): Result<Unit> {
        val myUid = uid()
        val path = "users/$myUid"
        return safeCall(OperationType.UPDATE, path) {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            val safeAvatar = WalletEconomyCalculator.sanitizeMediaUri(avatarUri)
            val safeCover = WalletEconomyCalculator.sanitizeMediaUri(coverUri)
            safeAvatar?.let { updates["avatarUri"] = it }
            safeCover?.let { updates["coverUri"] = it }
            if (profilePrivacy != null) updates["profilePrivacy"] = profilePrivacy
            if (online != null) updates["online"] = online
            val userRef = db.collection("users").document(myUid)
            val userUpdated = runCatching { userRef.update(updates).await() }.isSuccess
            if (!userUpdated) {
                // Retry once after brief delay in case first-launch ensureUserProfile was still committing
                kotlinx.coroutines.delay(500L)
                runCatching { userRef.update(updates).await() }
            }

            val publicRef = db.collection("publicProfiles").document(myUid)
            val existingPublic = runCatching { publicRef.get().await() }.getOrNull()
            if (existingPublic != null && existingPublic.exists()) {
                publicRef.update(updates).await()
            } else {
                // Ensure a complete valid PublicProfile doc exists so other users see the avatar, banner & online badge immediately
                val userSnap = runCatching { userRef.get().await() }.getOrNull()
                val userObj = userSnap?.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (userObj != null) {
                    syncPublicProfile(
                        userObj.copy(
                            userId = myUid,
                            avatarUri = safeAvatar ?: userObj.avatarUri,
                            coverUri = safeCover ?: userObj.coverUri,
                            profilePrivacy = profilePrivacy ?: userObj.profilePrivacy,
                            online = online ?: userObj.online
                        )
                    )
                }
            }
            if (safeAvatar != null) {
                runCatching {
                    val myLiveRooms = db.collection("liveRooms")
                        .whereEqualTo("hostUid", myUid)
                        .whereEqualTo("status", "live")
                        .limit(5L)
                        .get()
                        .await()
                    myLiveRooms.documents.forEach { doc ->
                        runCatching {
                            doc.reference.update(
                                mapOf("coverUri" to safeAvatar, "updatedAt" to FieldValue.serverTimestamp())
                            ).await()
                            doc.reference.collection("seats").document("seat_1").update(
                                mapOf("avatarUri" to safeAvatar, "updatedAt" to FieldValue.serverTimestamp())
                            ).await()
                        }
                    }
                }
            }
        }
    }

    // --- 2. FOLLOW & FRIENDS SYSTEM ---

    fun observeAllFollows(myUid: String, limit: Long = 150L): Flow<List<FollowEdge>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 250L)
        val outgoing = mutableMapOf<String, FollowEdge>()
        val incoming = mutableMapOf<String, FollowEdge>()
        fun emitMerged() {
            trySend((outgoing + incoming).values.toList())
        }
        val regOut = db.collection("follows")
            .whereEqualTo("followerUid", myUid)
            .limit(safeLimit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "follows")
                    return@addSnapshotListener
                }
                outgoing.clear()
                snap?.documents?.forEach { d ->
                    d.toObject(FollowEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { outgoing[it.id] = it }
                }
                emitMerged()
            }
        val regIn = db.collection("follows")
            .whereEqualTo("targetUid", myUid)
            .limit(safeLimit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "follows")
                    return@addSnapshotListener
                }
                incoming.clear()
                snap?.documents?.forEach { d ->
                    d.toObject(FollowEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { incoming[it.id] = it }
                }
                emitMerged()
            }
        awaitClose { regOut.remove(); regIn.remove() }
    }

    fun observeFriendRequests(myUid: String, limit: Long = 100L): Flow<List<FriendRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        val incoming = mutableMapOf<String, FriendRequest>()
        val outgoing = mutableMapOf<String, FriendRequest>()
        fun emitAll() {
            val merged = (incoming + outgoing).values.sortedByDescending { it.createdAt?.seconds ?: 0L }
            trySend(merged)
        }
        val reg1 = db.collection("friendRequests")
            .whereEqualTo("toUid", myUid)
            .limit(safeLimit)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                incoming.clear()
                snap?.documents?.forEach { d ->
                    d.toObject(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { incoming[it.id] = it }
                }
                emitAll()
            }
        val reg2 = db.collection("friendRequests")
            .whereEqualTo("fromUid", myUid)
            .limit(safeLimit)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                outgoing.clear()
                snap?.documents?.forEach { d ->
                    d.toObject(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { outgoing[it.id] = it }
                }
                emitAll()
            }
        awaitClose { reg1.remove(); reg2.remove() }
    }

    fun observeFriendships(myUid: String, limit: Long = 150L): Flow<List<Friendship>> = callbackFlow {
        val reg = db.collection("friendships")
            .whereArrayContains("userUids", myUid)
            .limit(limit.coerceIn(20L, 250L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "friendships")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun toggleFollow(
        me: UserProfile,
        target: PublicProfile,
        currentlyFollowing: Boolean
    ): Result<Boolean> {
        val myUid = uid()
        val edgeId = "${myUid}_${target.userId}"
        return safeCall(OperationType.WRITE, "follows/$edgeId") {
            if (currentlyFollowing) {
                db.collection("follows").document(edgeId).delete().await()
                val newFollowing = (me.followingCount - 1).coerceAtLeast(0)
                db.collection("users").document(myUid).update(
                    mapOf("followingCount" to newFollowing, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                runCatching {
                    db.collection("publicProfiles").document(target.userId).update(
                        mapOf(
                            "followersCount" to (target.followersCount - 1).coerceAtLeast(0),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                false
            } else {
                db.collection("follows").document(edgeId).set(
                    mapOf(
                        "followerUid" to myUid,
                        "targetUid" to target.userId,
                        "followerName" to me.displayName.take(60),
                        "targetName" to target.displayName.take(60),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                db.collection("users").document(myUid).update(
                    mapOf("followingCount" to me.followingCount + 1, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                runCatching {
                    db.collection("publicProfiles").document(target.userId).update(
                        mapOf(
                            "followersCount" to target.followersCount + 1,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                sendSocialNotification(
                    targetUid = target.userId,
                    category = "new_follower",
                    title = "New Follower",
                    body = "${me.displayName} started following you on LALA LIVE.",
                    deterministicId = "follow_${myUid.take(18)}_${target.userId.take(18)}"
                )
                true
            }
        }
    }

    suspend fun sendFriendRequest(me: UserProfile, target: PublicProfile): Result<Unit> {
        val myUid = uid()
        val reqId = "fr_${myUid.take(12)}_${target.userId.take(12)}"
        return safeCall(OperationType.CREATE, "friendRequests/$reqId") {
            db.collection("friendRequests").document(reqId).set(
                mapOf(
                    "fromUid" to myUid,
                    "toUid" to target.userId,
                    "fromName" to me.displayName.take(60),
                    "toName" to target.displayName.take(60),
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendSocialNotification(
                targetUid = target.userId,
                category = "stranger_message",
                title = "Friend Request",
                body = "${me.displayName} sent you a friend request."
            )
        }
    }

    suspend fun respondFriendRequest(request: FriendRequest, accept: Boolean, myFriendsCount: Int): Result<Unit> {
        val myUid = uid()
        return safeCall(OperationType.UPDATE, "friendRequests/${request.id}") {
            db.collection("friendRequests").document(request.id).update(
                mapOf(
                    "status" to if (accept) "accepted" else "rejected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (accept) {
                val sorted = listOf(request.fromUid, request.toUid).sorted()
                val pairId = "f_${sorted[0].take(16)}_${sorted[1].take(16)}"
                db.collection("friendships").document(pairId).set(
                    mapOf(
                        "userUids" to sorted,
                        "userNames" to if (sorted[0] == request.fromUid) listOf(request.fromName, request.toName) else listOf(request.toName, request.fromName),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                db.collection("users").document(myUid).update(
                    mapOf("friendsCount" to myFriendsCount + 1, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                sendSocialNotification(
                    targetUid = request.fromUid,
                    category = "system_message",
                    title = "Friend Request Accepted",
                    body = "${request.toName} accepted your friend request!"
                )
            }
        }
    }

    suspend fun removeFriend(friendship: Friendship, myFriendsCount: Int): Result<Unit> {
        val myUid = uid()
        return safeCall(OperationType.DELETE, "friendships/${friendship.id}") {
            db.collection("friendships").document(friendship.id).delete().await()
            db.collection("users").document(myUid).update(
                mapOf("friendsCount" to (myFriendsCount - 1).coerceAtLeast(0), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    // --- 2B. REAL PROFILE VISITOR TRACKING (users/{userId}/visitors/{visitorUid}) ---

    fun observeMyVisitors(userId: String, limit: Long = 100L): Flow<List<ProfileVisitRecord>> = callbackFlow {
        val reg = db.collection("users")
            .document(userId)
            .collection("visitors")
            .orderBy("lastVisitedAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "users/$userId/visitors")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ProfileVisitRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun recordProfileVisit(me: UserProfile, targetUid: String): Result<Unit> {
        val myUid = uid()
        if (targetUid.isBlank() || targetUid == myUid) return Result.success(Unit)
        val path = "users/$targetUid/visitors/$myUid"
        return safeCall(OperationType.WRITE, path) {
            val docRef = db.collection("users").document(targetUid).collection("visitors").document(myUid)
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val prevCount = existing?.getLong("visitCount")?.toInt() ?: 0
            val nextCount = (prevCount + 1).coerceAtMost(100_000)
            val nowMs = System.currentTimeMillis()
            val cleanId = me.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }.take(24)
            val payload = mutableMapOf<String, Any?>(
                "visitorUid" to myUid,
                "targetUid" to targetUid,
                "visitorName" to me.displayName.ifBlank { "Lala User" }.take(60),
                "visitorLalaId" to cleanId,
                "visitorAvatarUri" to WalletEconomyCalculator.sanitizeMediaUri(me.avatarUri),
                "visitorGender" to (me.gender ?: "Male").take(24),
                "visitorLevel" to me.userLevel.coerceIn(1, 100),
                "visitorVipTier" to me.vipTier.coerceAtLeast(0),
                "visitCount" to nextCount,
                "lastVisitedAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload, SetOptions.merge()).await()
        }
    }

    // --- 3. ENHANCED PHOTO/VIDEO POSTS & SHARES ---

    suspend fun createMediaPost(
        me: UserProfile,
        topicTag: String,
        content: String,
        mediaType: String,
        mediaUris: List<String>,
        visibility: String
    ): Result<Unit> {
        val myUid = uid()
        val postId = "post_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val cleanId = me.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }.take(24)
        return safeCall(OperationType.CREATE, "squarePosts/$postId") {
            val payload = mapOf<String, Any?>(
                "authorUid" to myUid,
                "authorName" to me.displayName.take(60),
                "authorLalaId" to cleanId,
                "authorCountry" to (me.countryName ?: me.countryCode).take(32),
                "authorAvatarUri" to me.avatarUri?.take(240000)?.takeIf { it.isNotBlank() },
                "authorGender" to me.gender?.take(24)?.takeIf { it.isNotBlank() },
                "topicTag" to topicTag.trim().take(40).takeIf { it.isNotBlank() },
                "content" to content.trim().ifBlank { "Shared a moment" }.take(3000),
                "mediaType" to mediaType,
                "mediaUris" to mediaUris.take(6),
                "sharesCount" to 0,
                "likesCount" to 0,
                "commentsCount" to 0,
                "likedByUids" to emptyList<String>(),
                "sharedByUids" to emptyList<String>(),
                "giftsCount" to 0,
                "giftCoinsTotal" to 0,
                "visibility" to visibility,
                "feedVersion" to 2,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("squarePosts").document(postId).set(payload).await()
        }
    }

    suspend fun incrementPostShare(post: SquarePost): Result<Unit> =
        safeCall(OperationType.UPDATE, "squarePosts/${post.id}") {
            db.collection("squarePosts").document(post.id).update(
                mapOf(
                    "sharesCount" to post.sharesCount + 1,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // --- 4. ENHANCED MESSAGING (PHOTO, VIDEO, VOICE, STICKER, TYPING, READ RECEIPTS, DELETE) ---

    private fun safeBlockDocId(targetUid: String): String =
        targetUid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)

    private suspend fun isBlockedBetween(myUid: String, peerUid: String): Boolean {
        val a = myUid.trim()
        val b = peerUid.trim()
        if (a.isBlank() || b.isBlank() || a == b) return false
        val iBlocked = runCatching {
            db.collection("users").document(a).collection("blockedUsers")
                .document(safeBlockDocId(b)).get().await().exists()
        }.getOrDefault(false)
        if (iBlocked) return true
        return runCatching {
            db.collection("users").document(b).collection("blockedUsers")
                .document(safeBlockDocId(a)).get().await().exists()
        }.getOrDefault(false)
    }

    suspend fun sendRichDirectMessage(
        convId: String,
        participantUids: List<String>,
        senderName: String,
        text: String,
        msgType: String,
        mediaUri: String? = null,
        audioDurationSec: Int = 0
    ): Result<Unit> {
        val myUid = uid()
        if (participantUids.size == 2) {
            val peerUid = participantUids.firstOrNull { it != myUid }.orEmpty()
            if (peerUid.isNotBlank() && isBlockedBetween(myUid, peerUid)) {
                return Result.failure(IllegalStateException("Message blocked: user is in Blacklist."))
            }
        }
        val safeMsgType = msgType.trim().lowercase().takeIf {
            it in setOf("text", "image", "video", "voice", "sticker")
        } ?: "text"
        val msgId = "dm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return safeCall(OperationType.CREATE, "conversations/$convId/messages/$msgId") {
            val payload = mutableMapOf<String, Any?>(
                "convId" to convId,
                "participantUids" to participantUids,
                "senderUid" to myUid,
                "senderName" to senderName.ifBlank { "Creator" }.take(60),
                "text" to text.trim().take(1000).ifEmpty { "[$safeMsgType]" },
                "msgType" to safeMsgType,
                "mediaUri" to mediaUri?.take(2000),
                "audioDurationSec" to if (audioDurationSec > 0) audioDurationSec.coerceAtMost(600) else null,
                "deliveryStatus" to "sent",
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            val preview = when (safeMsgType) {
                "image" -> "Photo"
                "video" -> "Video"
                "voice" -> if (audioDurationSec > 0) "Voice message (${audioDurationSec}s)" else "Voice message"
                "sticker" -> text.take(60)
                else -> text.take(120)
            }
            val convRef = db.collection("conversations").document(convId)
            val batch = db.batch()
            batch.set(convRef.collection("messages").document(msgId), payload)
            batch.update(
                convRef,
                mapOf(
                    "lastMessage" to preview,
                    "lastSenderUid" to myUid,
                    "lastReadBy" to listOf(myUid),
                    "typingUids" to FieldValue.arrayRemove(myUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun updateTypingStatus(convId: String, isTyping: Boolean): Result<Unit> {
        val myUid = uid()
        return safeCall(OperationType.UPDATE, "conversations/$convId") {
            db.collection("conversations").document(convId).update(
                mapOf(
                    "typingUids" to if (isTyping) FieldValue.arrayUnion(myUid) else FieldValue.arrayRemove(myUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun markMessagesDelivered(convId: String, messageIds: List<String>): Result<Unit> {
        val cleanIds = messageIds.distinct().take(40)
        if (convId.isBlank() || cleanIds.isEmpty()) return Result.success(Unit)
        return safeCall(OperationType.UPDATE, "conversations/$convId/messages") {
            val batch = db.batch()
            val col = db.collection("conversations").document(convId).collection("messages")
            cleanIds.forEach { msgId ->
                batch.update(col.document(msgId), mapOf("deliveryStatus" to "delivered"))
            }
            batch.commit().await()
        }
    }

    suspend fun markConversationRead(
        convId: String,
        participantUids: List<String>,
        unreadMessageIds: List<String> = emptyList()
    ): Result<Unit> {
        val myUid = uid()
        return safeCall(OperationType.UPDATE, "conversations/$convId") {
            val batch = db.batch()
            val convRef = db.collection("conversations").document(convId)
            batch.update(
                convRef,
                mapOf(
                    "lastReadBy" to FieldValue.arrayUnion(myUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val col = convRef.collection("messages")
            unreadMessageIds.distinct().take(40).forEach { msgId ->
                batch.update(col.document(msgId), mapOf("deliveryStatus" to "read"))
            }
            batch.commit().await()
        }
    }

    suspend fun deleteDirectMessage(convId: String, msgId: String): Result<Unit> =
        safeCall(OperationType.DELETE, "conversations/$convId/messages/$msgId") {
            db.collection("conversations").document(convId).collection("messages").document(msgId).delete().await()
        }

    // --- 5. AUDIO & VIDEO CALL SYSTEM ---

    fun observeCallSessions(myUid: String, limit: Long = 50L): Flow<List<CallSession>> = callbackFlow {
        val reg = db.collection("callSessions")
            .whereArrayContains("participantUids", myUid)
            .limit(limit.coerceIn(10L, 150L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "callSessions")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun startCall(
        me: UserProfile,
        calleeUid: String,
        calleeName: String,
        callType: String,
        appSettings: AppSettings = AppSettings(),
        isMutualFriend: Boolean = false
    ): Result<CallSession> {
        val myUid = uid()
        val cleanCalleeUid = calleeUid.trim()
        val normalizedType = if (callType.equals("video", ignoreCase = true)) "video" else "audio"
        if (cleanCalleeUid.isBlank() || cleanCalleeUid == myUid || cleanCalleeUid.startsWith("peer_")) {
            return Result.failure(IllegalArgumentException("Cannot place a call to this user ID."))
        }
        if (isBlockedBetween(myUid, cleanCalleeUid)) {
            return Result.failure(IllegalStateException("Call blocked: user is in Blacklist."))
        }
        // Admin Calling Security Checks
        if (!appSettings.callsEnabled) {
            return Result.failure(IllegalStateException("Calling is currently disabled by Admin security policy."))
        }
        if (normalizedType == "audio" && !appSettings.audioCallsEnabled) {
            return Result.failure(IllegalStateException("Audio calling is currently paused by Admin."))
        }
        if (normalizedType == "video" && !appSettings.videoCallsEnabled) {
            return Result.failure(IllegalStateException("Video calling is currently paused by Admin."))
        }
        if (appSettings.callMutualFriendsOnly && !isMutualFriend && !me.role.equals("ceo", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Admin security requires mutual friendship to place calls."))
        }
        val myLevel = maxOf(me.wealthLevel, me.userLevel)
        if (appSettings.callMinWealthLevel > 0 && myLevel < appSettings.callMinWealthLevel && !me.role.equals("ceo", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Level ${appSettings.callMinWealthLevel}+ is required by Admin security to place calls."))
        }
        if (me.coinFreezeActive || me.completeFinancialFreeze) {
            return Result.failure(IllegalStateException("Your coin balance is currently frozen and cannot be used for calls."))
        }

        val rate = if (normalizedType == "video") {
            appSettings.videoCallCoinsPerMin.coerceIn(0, 100_000)
        } else {
            appSettings.audioCallCoinsPerMin.coerceIn(0, 100_000)
        }
        val billingMode = appSettings.callBillingMode.takeIf { it in setOf("per_minute", "per_call") } ?: "per_minute"
        val recvPct = appSettings.callReceiverRewardPercent.coerceIn(0, 90)
        val maxMinutes = appSettings.callMaxDurationMinutes.coerceIn(1, 240)

        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return safeCall(OperationType.CREATE, "callSessions/$callId") {
            // Re-verify live balance from Firestore before ringing so 0-coin callers cannot bypass billing
            if (rate > 0) {
                val userSnap = db.collection("users").document(myUid).get().await()
                val liveCoins = userSnap.getLong("coinsBalance") ?: me.coinsBalance
                val frozen = userSnap.getBoolean("coinFreezeActive") == true ||
                    userSnap.getBoolean("completeFinancialFreeze") == true
                if (frozen) {
                    throw IllegalStateException("Your coins are currently frozen and cannot be used for calling.")
                }
                if (liveCoins < rate.toLong()) {
                    val unitLabel = if (billingMode == "per_call") "per call" else "per minute"
                    throw IllegalStateException(
                        "Insufficient coins! ${if (normalizedType == "video") "Video" else "Audio"} call costs $rate Coins $unitLabel (Balance: $liveCoins)."
                    )
                }
            }

            val participants = listOf(myUid, cleanCalleeUid)
            val safeCalleeName = calleeName.trim().ifBlank { "Lala User" }.take(60)
            val safeCallerName = me.displayName.trim().ifBlank { "Creator" }.take(60)
            db.collection("callSessions").document(callId).set(
                mapOf(
                    "participantUids" to participants,
                    "callerUid" to myUid,
                    "callerName" to safeCallerName,
                    "calleeUid" to cleanCalleeUid,
                    "calleeName" to safeCalleeName,
                    "callType" to normalizedType,
                    "status" to "ringing",
                    "durationSeconds" to 0,
                    "coinsPerMinute" to rate,
                    "billingMode" to billingMode,
                    "receiverRewardPercent" to recvPct,
                    "maxDurationMinutes" to maxMinutes,
                    "billedMinutes" to 0,
                    "totalCoinsCharged" to 0L,
                    "receiverDiamondsAwarded" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val callLabel = if (normalizedType == "video") "Video Call" else "Audio Call"
            sendSocialNotification(
                targetUid = cleanCalleeUid,
                category = "video_call_request",
                title = "Incoming $callLabel Request",
                body = "$safeCallerName is calling you ($callLabel) on LALA LIVE.",
                deterministicId = "call_$callId"
            )
            CallSession(
                id = callId,
                participantUids = participants,
                callerUid = myUid,
                callerName = safeCallerName,
                calleeUid = cleanCalleeUid,
                calleeName = safeCalleeName,
                callType = normalizedType,
                status = "ringing",
                coinsPerMinute = rate,
                billingMode = billingMode,
                receiverRewardPercent = recvPct,
                maxDurationMinutes = maxMinutes
            )
        }
    }

    /**
     * Atomically deducts call coins from the caller (idempotent per minuteIndex) and credits the
     * Admin-configured receiver diamond share. Prevents double-billing and overdrafts.
     */
    suspend fun chargeCallInterval(
        call: CallSession,
        minuteIndex: Int
    ): Result<CallBillingTickResult> {
        val myUid = uid()
        if (call.id.isBlank() || call.callerUid != myUid || minuteIndex < 1) {
            return Result.failure(IllegalArgumentException("Invalid call billing request"))
        }
        val callRef = db.collection("callSessions").document(call.id)
        val callerRef = db.collection("users").document(myUid)
        val calleeRef = db.collection("users").document(call.calleeUid)
        val billingKey = "${call.id}_m$minuteIndex"

        return safeCall(OperationType.UPDATE, "callSessions/${call.id}") {
            val tick = db.runTransaction { tx ->
                val callSnap = tx.get(callRef)
                if (!callSnap.exists()) throw IllegalStateException("Call session not found")
                val status = callSnap.getString("status") ?: "ended"
                if (status != "active") {
                    val alreadyBilled = (callSnap.getLong("billedMinutes") ?: 0L).toInt()
                    val alreadyCharged = callSnap.getLong("totalCoinsCharged") ?: 0L
                    val alreadyDiamonds = callSnap.getLong("receiverDiamondsAwarded") ?: 0L
                    return@runTransaction CallBillingTickResult(0L, 0L, alreadyBilled, alreadyCharged, alreadyDiamonds, false)
                }
                val billedSoFar = (callSnap.getLong("billedMinutes") ?: 0L).toInt()
                val mode = callSnap.getString("billingMode") ?: call.billingMode
                val rate = (callSnap.getLong("coinsPerMinute") ?: call.coinsPerMinute.toLong()).coerceAtLeast(0L)
                val recvPct = (callSnap.getLong("receiverRewardPercent") ?: call.receiverRewardPercent.toLong()).coerceIn(0L, 90L)
                val prevCharged = callSnap.getLong("totalCoinsCharged") ?: 0L
                val prevDiamonds = callSnap.getLong("receiverDiamondsAwarded") ?: 0L

                // Idempotency guard: never charge the same minute twice, and only charge once in per_call mode
                if (billedSoFar >= minuteIndex || (mode == "per_call" && billedSoFar >= 1)) {
                    return@runTransaction CallBillingTickResult(0L, 0L, billedSoFar, prevCharged, prevDiamonds, false)
                }

                val callerSnap = tx.get(callerRef)
                val liveCoins = callerSnap.getLong("coinsBalance") ?: 0L
                val callerFrozen = callerSnap.getBoolean("coinFreezeActive") == true ||
                    callerSnap.getBoolean("completeFinancialFreeze") == true

                if (rate == 0L) {
                    tx.update(
                        callRef,
                        mapOf(
                            "billedMinutes" to minuteIndex,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    return@runTransaction CallBillingTickResult(0L, liveCoins, minuteIndex, prevCharged, prevDiamonds, false)
                }

                if (callerFrozen || liveCoins < rate) {
                    return@runTransaction CallBillingTickResult(0L, liveCoins, billedSoFar, prevCharged, prevDiamonds, true)
                }

                val newCallerCoins = (liveCoins - rate).coerceAtLeast(0L)
                val rewardDiamonds = (rate * recvPct) / 100L
                val newTotalCharged = prevCharged + rate
                val newTotalDiamonds = prevDiamonds + rewardDiamonds

                // Read callee doc before any writes if receiver share > 0
                val calleeSnap = if (rewardDiamonds > 0L && call.calleeUid.isNotBlank() && call.calleeUid != myUid) {
                    tx.get(calleeRef)
                } else null

                tx.update(
                    callerRef,
                    mapOf(
                        "coinsBalance" to newCallerCoins,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    callRef,
                    mapOf(
                        "billedMinutes" to minuteIndex,
                        "totalCoinsCharged" to newTotalCharged,
                        "receiverDiamondsAwarded" to newTotalDiamonds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (calleeSnap != null && calleeSnap.exists() && rewardDiamonds > 0L && calleeSnap.getBoolean("completeFinancialFreeze") != true) {
                    val oldWd = calleeSnap.getLong("withdrawalDiamonds")
                        ?: calleeSnap.getLong("rewardPointsBalance")
                        ?: 0L
                    val oldReward = calleeSnap.getLong("rewardPointsBalance") ?: oldWd
                    val oldEarned = calleeSnap.getLong("totalEarnedDiamonds") ?: oldWd
                    tx.update(
                        calleeRef,
                        mapOf(
                            "withdrawalDiamonds" to (oldWd + rewardDiamonds),
                            "rewardPointsBalance" to (oldReward + rewardDiamonds),
                            "totalEarnedDiamonds" to (oldEarned + rewardDiamonds),
                            "lastCallBillingKey" to billingKey,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                CallBillingTickResult(
                    chargedCoins = rate,
                    remainingCoins = newCallerCoins,
                    billedMinutes = minuteIndex,
                    totalCoinsCharged = newTotalCharged,
                    receiverDiamondsAwarded = newTotalDiamonds,
                    insufficientBalance = false
                )
            }.await()

            // Record immutable wallet transaction receipt for caller (and receiver if rewarded)
            if (tick.chargedCoins > 0L) {
                val callKind = if (call.callType == "video") "Video Call" else "Audio Call"
                val unitLabel = if (call.billingMode == "per_call") "Flat Fee" else "Min $minuteIndex"
                runCatching {
                    db.collection("users").document(myUid)
                        .collection("walletTransactions")
                        .document("call_$billingKey")
                        .set(
                            mapOf(
                                "userId" to myUid,
                                "type" to "video_call",
                                "direction" to "expense",
                                "title" to "$callKind with ${call.calleeName} ($unitLabel)".take(120),
                                "accountType" to "Coins account",
                                "targetId" to call.calleeUid.take(64),
                                "amount" to tick.chargedCoins,
                                "balanceAfter" to tick.remainingCoins,
                                "status" to "completed",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            tick
        }
    }

    suspend fun updateCallStatus(
        call: CallSession,
        newStatus: String,
        durationSeconds: Int = call.durationSeconds,
        endedByUid: String? = null,
        endReason: String? = null
    ): Result<Unit> = safeCall(OperationType.UPDATE, "callSessions/${call.id}") {
        val updates = mutableMapOf<String, Any>(
            "status" to newStatus,
            "durationSeconds" to durationSeconds.coerceAtLeast(0),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        endedByUid?.takeIf { it.isNotBlank() }?.let { updates["endedByUid"] = it.take(128) }
        endReason?.takeIf { it.isNotBlank() }?.let { updates["endReason"] = it.take(120) }
        db.collection("callSessions").document(call.id).update(updates).await()
        if (newStatus == "missed") {
            sendSocialNotification(
                targetUid = call.calleeUid,
                category = "video_call_request",
                title = "Missed ${if (call.callType == "video") "Video" else "Audio"} Call",
                body = "You missed a ${call.callType} call from ${call.callerName}.",
                deterministicId = "missed_${call.id}"
            )
        }
    }

    // --- 6. PARTY ROOM ENHANCEMENTS (MIC REQUEST, MODERATOR, PASSWORD, THEME) ---

    suspend fun requestPartyMic(room: LiveRoom, userLabel: String): Result<Unit> =
        safeCall(OperationType.UPDATE, "liveRooms/${room.id}") {
            val uid = uid()
            val cleanLabel = userLabel
                .substringAfter(":", userLabel)
                .replace(":", " ")
                .trim()
                .ifBlank { "Guest" }
                .take(40)
            val formattedEntry = "$uid:$cleanLabel"
            val roomRef = db.collection("liveRooms").document(room.id)
            val snap = roomRef.get().await()
            @Suppress("UNCHECKED_CAST")
            val latestRequests = (snap.get("micRequests") as? List<*>)
                ?.mapNotNull { it as? String }
                ?: room.micRequests
            val alreadyRequested = latestRequests.any { entry ->
                entry.substringBefore(":") == uid || entry == formattedEntry
            }
            if (!alreadyRequested) {
                val updated = (latestRequests + formattedEntry).takeLast(30)
                roomRef.update(
                    mapOf("micRequests" to updated, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            if (room.hostUid.isNotBlank() && room.hostUid != uid) {
                val isVideoCallRoom = room.roomType.equals("video", ignoreCase = true) || room.videoParty
                sendSocialNotification(
                    targetUid = room.hostUid,
                    category = if (isVideoCallRoom) "video_call_request" else "audio_room_invite",
                    title = if (isVideoCallRoom) "Video Call Request" else "Audio Seat Request",
                    body = "$cleanLabel requested to join ${if (isVideoCallRoom) "your live video call" else "a microphone seat"} in \"${room.title.take(60)}\".",
                    deterministicId = "mreq_${room.id.take(18)}_${uid.take(18)}"
                )
            }
        }

    suspend fun toggleRoomModerator(room: LiveRoom, targetUid: String): Result<Unit> =
        safeCall(OperationType.UPDATE, "liveRooms/${room.id}") {
            val updated = if (targetUid in room.moderatorUids) {
                room.moderatorUids - targetUid
            } else {
                (room.moderatorUids + targetUid).distinct().take(20)
            }
            db.collection("liveRooms").document(room.id).update(
                mapOf("moderatorUids" to updated, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun updatePartyRoomSettings(
        room: LiveRoom,
        roomTheme: String,
        roomPassword: String,
        videoParty: Boolean
    ): Result<Unit> = safeCall(OperationType.UPDATE, "liveRooms/${room.id}") {
        db.collection("liveRooms").document(room.id).update(
            mapOf(
                "roomTheme" to roomTheme.take(40),
                "roomPassword" to roomPassword.trim().take(24),
                "videoParty" to videoParty,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // --- 7, 8, 9, 10, 12. GIFT CENTER, 70/30 SPLIT, 4% SEPARATE AGENCY COMMISSION & CONVERSION ---

    fun observeGiftCatalog(limit: Long = 100L): Flow<List<GiftCenterItem>> = callbackFlow {
        val reg = db.collection("giftCatalog")
            .limit(limit.coerceIn(20L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(SocialEconomyCatalogs.defaultGiftCatalog)
                    return@addSnapshotListener
                }
                val remote = snap?.documents?.mapNotNull {
                    it.toObject(GiftCenterItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                val activeCatalog = com.example.data.config.CentralConfigValidator.resolveActiveGiftCatalog(
                    remoteItems = remote,
                    catalogAuthoritative = false
                )
                trySend(activeCatalog)
            }
        awaitClose { reg.remove() }
    }

    suspend fun ceoUpsertGift(
        giftId: String?,
        name: String,
        category: String,
        coinCost: Int,
        emoji: String,
        effectLabel: String,
        enabled: Boolean
    ): Result<Unit> {
        val docId = giftId?.takeIf { it.isNotBlank() } ?: "gc_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        return safeCall(OperationType.WRITE, "giftCatalog/$docId") {
            db.collection("giftCatalog").document(docId).set(
                mapOf(
                    "name" to name.trim().take(60),
                    "category" to category,
                    "coinCost" to coinCost.coerceAtLeast(1),
                    "emoji" to emoji.trim().ifBlank { "🎁" }.take(16),
                    "effectLabel" to effectLabel.trim().take(80),
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeGiftTransactions(limit: Long = 100L): Flow<List<GiftTransaction>> = callbackFlow {
        val reg = db.collection("giftTransactions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 250L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "giftTransactions")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(GiftTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAgencyCommissions(myUid: String, canSeeAll: Boolean, limit: Long = 100L): Flow<List<AgencyCommissionRecord>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 250L)
        val query = if (canSeeAll) {
            db.collection("agencyCommissions").orderBy("createdAt", Query.Direction.DESCENDING).limit(safeLimit)
        } else {
            db.collection("agencyCommissions").whereEqualTo("agencyUid", myUid).limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(AgencyCommissionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observePlatformFinance(): Flow<PlatformFinanceSummary> = callbackFlow {
        val reg = db.collection("platformFinance").document("summary")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(PlatformFinanceSummary())
                    return@addSnapshotListener
                }
                val obj = snap?.toObject(PlatformFinanceSummary::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: PlatformFinanceSummary()
                trySend(obj)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Unified Atomic Gift Economy Engine:
     * - Atomically verifies & deducts totalCoins from sender's users/{myUid}.coinsBalance via transaction
     * - Computes Receiver Reward (default 70%), Platform Share (default 30%), and SEPARATE Agency Commission (default 4%)
     * - Uses deterministic document IDs (`txId`, `wt_$txId`, `wr_$txId`, `gm_$txId`, `agencyCommissions/$txId`) to eliminate duplicate transactions
     * - Atomically increments agency earnings, platform finance, receiver stats, and live room stats (including Wish List & PK score)
     */
    suspend fun sendGiftWithEconomy(
        sender: UserProfile,
        receiverUid: String,
        receiverName: String,
        gift: GiftCenterItem,
        quantity: Int,
        roomId: String?,
        settings: AppSettings,
        levelThresholds: List<Long> = com.example.data.level.LevelProgressionEngine.defaultWealthThresholds(),
        charmThresholds: List<Long> = com.example.data.level.LevelProgressionEngine.defaultCharmThresholds(),
        idempotencyKey: String? = null,
        sourceType: String = "live_gift"
    ): Result<GiftTransaction> {
        val myUid = runCatching { uid() }.getOrElse {
            return Result.failure(IllegalStateException("Please sign in to send gifts."))
        }
        val cleanReceiverUid = receiverUid.trim()
        if (cleanReceiverUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Select a valid recipient to send a gift."))
        }
        val isSelfGift = cleanReceiverUid == myUid
        if (quantity !in 1..WalletEconomyCalculator.MAX_GIFT_QUANTITY) {
            return Result.failure(
                IllegalArgumentException("Gift quantity must be between 1 and ${WalletEconomyCalculator.MAX_GIFT_QUANTITY}.")
            )
        }
        val cleanSourceType = sourceType.trim().lowercase().takeIf {
            it in setOf("live_gift", "pk_gift", "party_gift", "moment_gift", "profile_gift")
        } ?: "live_gift"
        val cleanKey = idempotencyKey?.trim()?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.take(48)
        val txId = if (!cleanKey.isNullOrBlank()) {
            "gtx_$cleanKey"
        } else {
            "gtx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        }

        val receiverPubSnap = runCatching { db.collection("publicProfiles").document(cleanReceiverUid).get().await() }.getOrNull()
        val receiverPub = receiverPubSnap?.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val resolvedReceiverName = receiverName.ifBlank { receiverPub?.displayName ?: "Host" }.take(60)
        val agencyUid = receiverPub?.agencyUid?.trim().orEmpty()
        val agencyName = receiverPub?.agencyName?.trim().orEmpty()
        val hasApprovedAgency = agencyUid.isNotBlank() && agencyUid != myUid && agencyUid != cleanReceiverUid

        return try {
            val senderRef = db.collection("users").document(myUid)
            val receiverRef = db.collection("users").document(cleanReceiverUid)
            val senderTxRef = senderRef.collection("walletTransactions").document("wt_$txId")
            val receiverTxRef = receiverRef.collection("walletTransactions").document("wr_$txId")
            val giftTxRef = db.collection("giftTransactions").document(txId)
            val diamondLedgerRef = db.collection("diamondLedger").document(txId)
            val processedRef = db.collection("giftDiamondProcessed").document(txId)
            val economyLedgerRef = db.collection("coinEconomyLedger").document(txId)
            val settingsRef = db.collection("appSettings").document("global")
            val catalogGiftRef = db.collection("giftCatalog").document(gift.id.trim().ifBlank { "invalid" })
            val platformFinanceRef = db.collection("platformFinance").document("summary")
            val txNowMs = System.currentTimeMillis()
            val prevEstimatedDiamonds = (receiverPub?.rewardPointsTotal ?: 0).toLong().coerceAtLeast(0L)
            val prevKnownCharmLevel = (receiverPub?.charmLevel ?: 1).coerceAtLeast(1)

            // 1. Atomic transaction:
            //    - Enforce strict idempotency across diamondLedger, giftTransactions, and giftDiamondProcessed
            //    - Read authoritative giftCatalog/{giftId} price & appSettings/global 70/30 split on server
            //    - Verify authoritative sender coinsBalance (prevent negative balances)
            //    - Deduct 100% coins from sender, credit host diamonds (70% default), record platform commission (30% default),
            //      and write immutable ledgers + sender/receiver walletTransactions + platformFinance/summary atomically!
            var updatedSenderTotalGifted = sender.totalGiftedCoins
            var updatedSenderLevel = sender.userLevel
            var receiverNewDiamonds = 0L
            var authoritativeGift = gift
            var effectiveReceiverPercent = 70
            var effectivePlatformPercent = 30
            val split = db.runTransaction { tx ->
                // Strict idempotency guard: prevent duplicate coin deduction or duplicate diamond credit on retry
                if (tx.get(diamondLedgerRef).exists() ||
                    tx.get(giftTxRef).exists() ||
                    tx.get(processedRef).exists()
                ) {
                    throw WalletEconomyCalculator.DuplicateGiftTransactionException(txId)
                }

                // Read authoritative server financial settings (defaults to 70% Host / 30% Platform)
                val settingsSnap = tx.get(settingsRef)
                val globalReceiverPct = (settingsSnap.getLong("receiverRewardPercent")?.toInt() ?: 70).coerceIn(1, 99)
                val globalPlatformPct = (100 - globalReceiverPct).coerceIn(1, 99)
                val serverAgencyRate = (settingsSnap.getLong("defaultAgencyCommission")?.toInt() ?: 4).coerceIn(0, 50)
                val catalogAuthoritative = settingsSnap.getBoolean("giftCatalogAuthoritative") ?: false

                // Read authoritative server gift price & per-gift commission (never trust frontend-supplied coinCost)
                val catalogSnap = tx.get(catalogGiftRef)
                val serverGiftItem = if (catalogSnap.exists()) {
                    val rawPrice = (catalogSnap.getLong("priceCoins")?.takeIf { it > 0L }
                        ?: catalogSnap.getLong("coinCost")?.takeIf { it > 0L }
                        ?: 0L).toInt()
                    GiftCenterItem(
                        id = catalogSnap.id,
                        name = catalogSnap.getString("name").orEmpty(),
                        category = catalogSnap.getString("category") ?: "Normal",
                        coinCost = rawPrice,
                        priceCoins = rawPrice,
                        emoji = catalogSnap.getString("emoji") ?: "🎁",
                        effectLabel = catalogSnap.getString("effectLabel"),
                        enabled = catalogSnap.getBoolean("enabled") ?: true,
                        deleted = catalogSnap.getBoolean("deleted") ?: false,
                        receiverRewardPercent = catalogSnap.getLong("receiverRewardPercent")?.toInt(),
                        platformSharePercent = catalogSnap.getLong("platformSharePercent")?.toInt(),
                        animationUrl = catalogSnap.getString("animationUrl")
                    )
                } else {
                    null
                }
                val verifiedGift = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
                    requestedGiftId = gift.id,
                    serverCatalogItem = serverGiftItem,
                    catalogAuthoritative = catalogAuthoritative
                ).getOrThrow()
                authoritativeGift = verifiedGift

                val (serverReceiverPct, serverPlatformPct) = com.example.data.config.CentralConfigValidator.resolveGiftRevenueSplit(
                    gift = verifiedGift,
                    appSettings = AppSettings(
                        receiverRewardPercent = globalReceiverPct,
                        platformSharePercent = globalPlatformPct
                    )
                )
                effectiveReceiverPercent = serverReceiverPct
                effectivePlatformPercent = serverPlatformPct

                // Read authoritative sender balance inside transaction
                val senderSnap = tx.get(senderRef)
                if (!senderSnap.exists()) {
                    throw IllegalStateException("Sender wallet account was not found.")
                }
                com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                    snap = senderSnap,
                    operation = com.example.data.security.FinancialOperationType.GIFT_SEND
                )
                val rawCoins = senderSnap.getLong("coinsBalance") ?: 0L
                if (rawCoins < 0L) {
                    throw IllegalStateException("Wallet balance is invalid. Please contact support.")
                }
                val liveTotalGifted = (senderSnap.getLong("totalGiftedCoins") ?: 0L).coerceAtLeast(0L)
                val computed = WalletEconomyCalculator.computeGiftSplit(
                    senderCoinsBalance = rawCoins,
                    unitCoinCost = verifiedGift.effectiveCoinCost(),
                    quantity = quantity,
                    receiverRewardPercent = serverReceiverPct,
                    platformSharePercent = serverPlatformPct,
                    agencyCommissionRatePercent = if (hasApprovedAgency) serverAgencyRate else 0,
                    agencyActiveAndApproved = hasApprovedAgency && serverAgencyRate > 0
                ).getOrThrow()

                val isLuckyGift = verifiedGift.category.equals("Lucky", ignoreCase = true)
                val wealthExpGain = if (isLuckyGift) {
                    (computed.totalCoins.toLong() / 100L).coerceAtLeast(1L)
                } else {
                    computed.totalCoins.toLong()
                }
                val nextTotalGifted = liveTotalGifted + wealthExpGain
                val nextLevel = com.example.data.level.LevelProgressionEngine
                    .calculateWealthProgress(nextTotalGifted, levelThresholds)
                    .level
                updatedSenderTotalGifted = nextTotalGifted
                updatedSenderLevel = nextLevel

                // Credit configured % Host Diamonds (70% default) + Reward Points + Charm Level
                val diamondsDelta = computed.receiverRewardPoints.toLong()
                val platformShareLong = computed.platformShareCoins.toLong()
                val basePrevDiamonds = if (isSelfGift) {
                    (senderSnap.getLong("withdrawalDiamonds")
                        ?: senderSnap.getLong("rewardPointsBalance")
                        ?: prevEstimatedDiamonds).coerceAtLeast(0L)
                } else prevEstimatedDiamonds
                val basePrevCharm = if (isSelfGift) {
                    (senderSnap.getLong("charmLevel")?.toInt() ?: prevKnownCharmLevel).coerceAtLeast(1)
                } else prevKnownCharmLevel
                val estNextWd = basePrevDiamonds + diamondsDelta
                receiverNewDiamonds = estNextWd
                val computedCharmLevel = com.example.data.level.LevelProgressionEngine
                    .calculateCharmProgress(estNextWd, charmThresholds)
                    .level
                val estNextCharmLevel = maxOf(basePrevCharm, computedCharmLevel)

                if (isSelfGift) {
                    // Atomic single-doc self-gift update: deduct 100% coins and credit exact 70% diamonds in one write
                    tx.update(
                        senderRef,
                        mapOf(
                            "coinsBalance" to computed.senderBalanceAfter,
                            "totalGiftedCoins" to nextTotalGifted,
                            "userLevel" to nextLevel,
                            "wealthLevel" to nextLevel,
                            "withdrawalDiamonds" to FieldValue.increment(diamondsDelta),
                            "rewardPointsBalance" to FieldValue.increment(diamondsDelta),
                            "totalEarnedDiamonds" to FieldValue.increment(diamondsDelta),
                            "receivedGiftsCount" to FieldValue.increment(computed.quantity.toLong()),
                            "charmLevel" to estNextCharmLevel,
                            "lastGiftDiamondTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    // Deduct 100% gift coins from sender atomically (guaranteed >= 0)
                    tx.update(
                        senderRef,
                        mapOf(
                            "coinsBalance" to computed.senderBalanceAfter,
                            "totalGiftedCoins" to nextTotalGifted,
                            "userLevel" to nextLevel,
                            "wealthLevel" to nextLevel,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    tx.update(
                        receiverRef,
                        mapOf(
                            "withdrawalDiamonds" to FieldValue.increment(diamondsDelta),
                            "rewardPointsBalance" to FieldValue.increment(diamondsDelta),
                            "totalEarnedDiamonds" to FieldValue.increment(diamondsDelta),
                            "receivedGiftsCount" to FieldValue.increment(computed.quantity.toLong()),
                            "charmLevel" to estNextCharmLevel,
                            "lastGiftDiamondTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    diamondLedgerRef,
                    mapOf(
                        "id" to txId,
                        "giftTxId" to txId,
                        "hostUid" to cleanReceiverUid,
                        "hostName" to resolvedReceiverName,
                        "senderUid" to myUid,
                        "senderName" to sender.displayName.take(60),
                        "roomId" to (roomId ?: ""),
                        "giftId" to verifiedGift.id,
                        "giftName" to verifiedGift.name.take(60),
                        "giftEmoji" to verifiedGift.emoji.take(16),
                        "quantity" to computed.quantity,
                        "coinsSpent" to computed.totalCoins.toLong(),
                        "diamondsAwarded" to diamondsDelta,
                        "platformShareCoins" to platformShareLong,
                        "conversionPercent" to serverReceiverPct,
                        "previousDiamonds" to basePrevDiamonds,
                        "newDiamonds" to estNextWd,
                        "sourceType" to cleanSourceType,
                        "status" to "credited",
                        "createdAtMillis" to txNowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    processedRef,
                    mapOf(
                        "txId" to txId,
                        "hostUid" to cleanReceiverUid,
                        "senderUid" to myUid,
                        "sourceType" to cleanSourceType,
                        "diamondsAwarded" to diamondsDelta,
                        "platformShareCoins" to platformShareLong,
                        "processedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    receiverTxRef,
                    mapOf(
                        "userId" to cleanReceiverUid,
                        "type" to "gift_received",
                        "direction" to "gain",
                        "title" to "Received ${verifiedGift.name} x${computed.quantity} from ${sender.displayName} ($serverReceiverPct%)".take(120),
                        "accountType" to "Reward Wallet",
                        "targetId" to myUid.take(64),
                        "amount" to diamondsDelta,
                        "balanceAfter" to estNextWd,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    giftTxRef,
                    mapOf(
                        "senderUid" to myUid,
                        "senderName" to sender.displayName.take(60),
                        "receiverUid" to cleanReceiverUid,
                        "receiverName" to resolvedReceiverName,
                        "roomId" to (roomId ?: ""),
                        "sourceType" to cleanSourceType,
                        "giftId" to verifiedGift.id,
                        "giftName" to verifiedGift.name.take(60),
                        "giftCategory" to verifiedGift.category.take(40),
                        "giftEmoji" to verifiedGift.emoji.take(16),
                        "quantity" to computed.quantity,
                        "coinsSpent" to computed.totalCoins,
                        "receiverRewardPoints" to computed.receiverRewardPoints,
                        "platformShareCoins" to computed.platformShareCoins,
                        "agencyUid" to agencyUid,
                        "agencyName" to agencyName.take(80),
                        "agencyCommissionRate" to computed.agencyCommissionRate,
                        "agencyCommissionPoints" to computed.agencyCommissionPoints,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                if (hasApprovedAgency && computed.agencyCommissionPoints > 0) {
                    tx.set(
                        db.collection("agencyCommissions").document(txId),
                        mapOf(
                            "giftTxId" to txId,
                            "agencyUid" to agencyUid,
                            "agencyName" to agencyName.ifBlank { "Agency" }.take(80),
                            "hostUid" to cleanReceiverUid,
                            "hostName" to resolvedReceiverName,
                            "senderUid" to myUid,
                            "giftCoinsSpent" to computed.totalCoins,
                            "commissionRate" to computed.agencyCommissionRate,
                            "commissionPoints" to computed.agencyCommissionPoints,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    economyLedgerRef,
                    WalletEconomyCalculator.buildEconomyLedgerPayload(
                        txId = txId,
                        senderUid = myUid,
                        senderName = sender.displayName,
                        receiverUid = cleanReceiverUid,
                        receiverName = resolvedReceiverName,
                        transactionType = cleanSourceType,
                        coinAmount = computed.totalCoins.toLong(),
                        diamondAmount = diamondsDelta,
                        platformShareCoins = platformShareLong,
                        agencyCommissionCoins = computed.agencyCommissionPoints.toLong(),
                        giftId = verifiedGift.id,
                        giftName = "${verifiedGift.emoji} ${verifiedGift.name}".trim(),
                        giftQuantity = computed.quantity,
                        roomId = roomId.orEmpty(),
                        previousBalance = rawCoins,
                        newBalance = computed.senderBalanceAfter,
                        currency = "MIXED",
                        status = "completed",
                        note = "Gift ($serverReceiverPct% host 💎, $serverPlatformPct% platform)",
                        createdAtMillis = txNowMs,
                        serverTimestampValue = FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    senderTxRef,
                    mapOf(
                        "userId" to myUid,
                        "type" to "gift_sent",
                        "direction" to "expense",
                        "title" to "Sent ${verifiedGift.name} x${computed.quantity} to $resolvedReceiverName".take(120),
                        "accountType" to "Coins account",
                        "targetId" to cleanReceiverUid.take(64),
                        "amount" to computed.totalCoins,
                        "balanceAfter" to computed.senderBalanceAfter,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                // Atomically record Platform Commission (30% default) inside the SAME transaction
                // using SetOptions.merge() + FieldValue.increment() (requires no read permission for regular users)
                tx.set(
                    platformFinanceRef,
                    mapOf(
                        "totalCoinsSpent" to FieldValue.increment(computed.totalCoins.toLong()),
                        "totalReceiverRewards" to FieldValue.increment(diamondsDelta),
                        "totalPlatformRevenue" to FieldValue.increment(platformShareLong),
                        "totalAgencyCommissions" to FieldValue.increment(0L),
                        "totalGiftCount" to FieldValue.increment(computed.quantity.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )

                computed
            }.await()

            // 2. Increment receiver public profile gift & diamond counters (non-blocking post-commit mirror)
            runCatching {
                val updatedCharmLvl = com.example.data.level.LevelProgressionEngine
                    .calculateCharmProgress(receiverNewDiamonds, charmThresholds)
                    .level
                db.collection("publicProfiles").document(cleanReceiverUid).update(
                    mapOf(
                        "receivedGiftsCount" to FieldValue.increment(split.quantity.toLong()),
                        "rewardPointsTotal" to FieldValue.increment(split.receiverRewardPoints.toLong()),
                        "charmLevel" to updatedCharmLvl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // 2B. Persist idempotent Gift Notification into receiver's Notification History
            sendSocialNotification(
                targetUid = cleanReceiverUid,
                category = "gift_received",
                title = "${authoritativeGift.emoji} Gift Received from ${sender.displayName}".take(120),
                body = "${sender.displayName} sent you ${authoritativeGift.name} x${split.quantity} (+${split.receiverRewardPoints} 💎).",
                deterministicId = "gift_${txId}"
            )

            // 3. If inside a Live/Party Room, broadcast ONE real-time gift message & boost room points/popularity/PK
            if (!roomId.isNullOrBlank()) {
                runCatching {
                    val roomRef = db.collection("liveRooms").document(roomId)
                    val roomSnap = roomRef.get().await()
                    val room = roomSnap.toObject(LiveRoom::class.java)
                    if (room != null) {
                        val roomUpdates = mutableMapOf<String, Any>(
                            "pointsEarned" to FieldValue.increment(split.receiverRewardPoints.toLong()),
                            "popularityScore" to FieldValue.increment(split.totalCoins.toLong()),
                            "wishProgress" to FieldValue.increment(split.quantity.toLong()),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        roomRef.update(roomUpdates).await()
                        // PK battle scores are updated strictly server-side from verified giftTransactions/{txId}
                        // via syncPkScoreOnGiftCreated trigger + idempotent updatePkGiftScore Cloud Function.
                        val activePkId = room.pkBattleId?.takeIf { it.isNotBlank() }
                        if (room.pkActive && activePkId != null) {
                            runCatching {
                                com.example.data.pk.PkBattleRepository(appContext)
                                    .updatePkGiftScore(activePkId, txId)
                            }
                        }
                        // Increment diamond gift counter under the recipient's active seat
                        runCatching {
                            val seatsSnap = roomRef.collection("seats").get().await()
                            val matchingSeatDoc = seatsSnap.documents.firstOrNull { seatDoc ->
                                seatDoc.getString("occupantUid") == cleanReceiverUid
                            } ?: if (cleanReceiverUid == room.hostUid) {
                                seatsSnap.documents.firstOrNull { it.id == "seat_1" }
                            } else null
                            matchingSeatDoc?.reference?.update(
                                mapOf(
                                    "giftTotal" to FieldValue.increment(split.receiverRewardPoints.toLong()),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )?.await()
                        }
                    }
                    roomRef.collection("messages").document("gm_$txId").set(
                        mapOf(
                            "roomId" to roomId,
                            "senderUid" to myUid,
                            "senderName" to sender.displayName.take(60),
                            "senderLevel" to updatedSenderLevel.coerceIn(1, 200),
                            "type" to "gift",
                            "text" to "sent ${authoritativeGift.emoji} ${authoritativeGift.name} x${split.quantity} (${split.totalCoins} coins)",
                            "giftName" to authoritativeGift.name.take(60),
                            "giftValue" to split.totalCoins,
                            "giftEmoji" to authoritativeGift.emoji.take(16),
                            "giftQuantity" to split.quantity,
                            "giftCategory" to authoritativeGift.category.take(40),
                            "receiverName" to resolvedReceiverName,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // 4. Sync updated sender level & totalGiftedCoins to sender's publicProfile
            runCatching {
                db.collection("publicProfiles").document(myUid).set(
                    mapOf(
                        "userId" to myUid,
                        "userLevel" to updatedSenderLevel,
                        "wealthLevel" to updatedSenderLevel,
                        "totalGiftedCoins" to updatedSenderTotalGifted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }

            // 5. Notify receiver
            runCatching {
                sendSocialNotification(
                    targetUid = cleanReceiverUid,
                    category = "earnings_notification",
                    title = "Gift Received: ${authoritativeGift.emoji} ${authoritativeGift.name} x${split.quantity}",
                    body = "${sender.displayName} sent you ${authoritativeGift.name} (${split.totalCoins} coins). You earned ${split.receiverRewardPoints} diamonds ($effectiveReceiverPercent%)."
                )
            }

            Result.success(
                GiftTransaction(
                    id = txId,
                    senderUid = myUid,
                    senderName = sender.displayName,
                    receiverUid = cleanReceiverUid,
                    receiverName = resolvedReceiverName,
                    roomId = roomId,
                    sourceType = cleanSourceType,
                    giftId = authoritativeGift.id,
                    giftName = authoritativeGift.name,
                    giftCategory = authoritativeGift.category,
                    giftEmoji = authoritativeGift.emoji,
                    quantity = split.quantity,
                    coinsSpent = split.totalCoins,
                    receiverRewardPoints = split.receiverRewardPoints,
                    platformShareCoins = split.platformShareCoins,
                    agencyUid = agencyUid,
                    agencyName = agencyName,
                    agencyCommissionRate = split.agencyCommissionRate,
                    agencyCommissionPoints = split.agencyCommissionPoints
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: WalletEconomyCalculator.DuplicateGiftTransactionException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapGiftErrorToUserMessage(e), e))
        }
    }

    private fun mapGiftErrorToUserMessage(e: Exception): String {
        val ffe = e as? com.google.firebase.firestore.FirebaseFirestoreException
            ?: e.cause as? com.google.firebase.firestore.FirebaseFirestoreException
        return when (ffe?.code) {
            com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Gift could not be verified by the server. Please check your coin balance and try again."
            com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE,
            com.google.firebase.firestore.FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Network interrupted while sending gift. Your coins were not charged—please try again."
            com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED ->
                "Wallet was busy. Please tap Send again."
            com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND ->
                "Recipient wallet account was not found."
            else -> e.message?.takeIf { it.isNotBlank() } ?: "Unable to complete gift right now. Please try again."
        }
    }

    /** Atomically converts earned Withdrawal Diamonds / Reward Points / Points to Coins at CEO-configured rate (lockstep debit prevents double-spend). */
    suspend fun convertRewardPointsToCoins(
        me: UserProfile,
        pointsToConvert: Int,
        settings: AppSettings
    ): Result<Int> {
        val myUid = uid()
        val txId = "conv_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val nowMs = System.currentTimeMillis()
        return safeCall(OperationType.UPDATE, "users/$myUid") {
            val userRef = db.collection("users").document(myUid)
            val economyLedgerRef = db.collection("coinEconomyLedger").document(txId)
            val rate = settings.pointToCoinRate.coerceIn(1, 100)
            val conversion = db.runTransaction { tx ->
                val snap = tx.get(userRef)
                com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                    snap = snap,
                    operation = com.example.data.security.FinancialOperationType.COIN_EXCHANGE
                )
                val liveCoins = (snap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                val livePoints = (snap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
                val liveReward = (snap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
                val liveWd = (snap.getLong("withdrawalDiamonds") ?: liveReward).coerceAtLeast(0L)
                val calc = WalletEconomyCalculator.computePointsToCoinsConversionLong(
                    coinsBalance = liveCoins,
                    pointsBalance = livePoints,
                    rewardPointsBalance = liveReward,
                    withdrawalDiamonds = liveWd,
                    pointsToConvert = pointsToConvert.toLong(),
                    conversionRatePercent = rate
                ).getOrThrow()

                tx.update(
                    userRef,
                    mapOf(
                        "pointsBalance" to calc.newPointsBalance,
                        "rewardPointsBalance" to calc.newRewardPointsBalance,
                        "withdrawalDiamonds" to calc.newWithdrawalDiamonds,
                        "coinsBalance" to calc.newCoinsBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    economyLedgerRef,
                    WalletEconomyCalculator.buildEconomyLedgerPayload(
                        txId = txId,
                        senderUid = myUid,
                        senderName = me.displayName,
                        receiverUid = myUid,
                        receiverName = me.displayName,
                        transactionType = "points_exchange",
                        coinAmount = calc.coinsGained,
                        diamondAmount = calc.pointsConverted,
                        previousBalance = liveCoins,
                        newBalance = calc.newCoinsBalance,
                        currency = "MIXED",
                        status = "completed",
                        note = "Converted ${calc.pointsConverted} 💎/Pts → ${calc.coinsGained} Coins ($rate%)",
                        createdAtMillis = nowMs,
                        serverTimestampValue = FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("walletTransactions").document("${txId}_pts"),
                    mapOf(
                        "userId" to myUid,
                        "type" to "point_exchange",
                        "direction" to "expense",
                        "title" to "Converted ${calc.pointsConverted} 💎/Pts → ${calc.coinsGained} Coins ($rate%)".take(120),
                        "accountType" to "Reward Wallet",
                        "amount" to calc.pointsConverted,
                        "balanceAfter" to (calc.newPointsBalance + maxOf(calc.newRewardPointsBalance, calc.newWithdrawalDiamonds)),
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    userRef.collection("walletTransactions").document("${txId}_coins"),
                    mapOf(
                        "userId" to myUid,
                        "type" to "point_exchange",
                        "direction" to "gain",
                        "title" to "Converted ${calc.pointsConverted} 💎/Pts → ${calc.coinsGained} Coins ($rate%)".take(120),
                        "accountType" to "Coins account",
                        "amount" to calc.coinsGained,
                        "balanceAfter" to calc.newCoinsBalance,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                calc
            }.await()
            conversion.coinsGained.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }

    // --- 11. MY AGENCY & JOIN AGENCY BY CODE SYSTEM ---

    suspend fun verifyAgencyCode(codeInput: String): Result<AgentProfile> {
        val cleaned = codeInput.trim().uppercase()
        val digitsOnly = cleaned.filter { it.isDigit() }
        if (cleaned.length < 3) return Result.failure(IllegalArgumentException("Please enter a valid Agent ID or Agency Code"))
        return safeCall(OperationType.LIST, "agents") {
            val snap = db.collection("agents").whereEqualTo("status", "approved").get().await()
            val match = snap.documents.mapNotNull {
                it.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.firstOrNull { ag ->
                val agIdDigits = ag.agencyIdCode?.filter { it.isDigit() }.orEmpty()
                val ownerDigits = ag.ownerLalaId?.filter { it.isDigit() }.orEmpty()
                val inviteDigits = ag.inviteCode.filter { it.isDigit() }
                ag.inviteCode.equals(cleaned, ignoreCase = true) ||
                    (ag.agencyIdCode?.equals(cleaned, ignoreCase = true) == true) ||
                    (ag.ownerLalaId?.equals(cleaned, ignoreCase = true) == true) ||
                    ag.agentUid.equals(codeInput.trim(), ignoreCase = false) ||
                    (digitsOnly.length >= 4 && (
                        agIdDigits == digitsOnly ||
                            ownerDigits == digitsOnly ||
                            inviteDigits == digitsOnly
                        ))
            } ?: throw IllegalStateException("No active agency found with ID \"$cleaned\".")
            if (!match.enabled) throw IllegalStateException("Agency \"${match.agencyName}\" is currently disabled.")
            match
        }
    }

    fun observeAgencyJoinRequests(myUid: String, canManageAll: Boolean, limit: Long = 100L): Flow<List<AgencyJoinRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        if (canManageAll) {
            val reg = db.collection("agencyJoinRequests")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    val list = snap?.documents?.mapNotNull {
                        it.toObject(AgencyJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                    trySend(list)
                }
            awaitClose { reg.remove() }
        } else {
            val asUser = mutableMapOf<String, AgencyJoinRequest>()
            val asOwner = mutableMapOf<String, AgencyJoinRequest>()
            fun emitMerged() {
                trySend((asUser + asOwner).values.sortedByDescending { it.createdAt?.seconds ?: 0L })
            }
            val r1 = db.collection("agencyJoinRequests").whereEqualTo("userUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    asUser.clear()
                    snap?.documents?.forEach { d ->
                        d.toObject(AgencyJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { asUser[it.id] = it }
                    }
                    emitMerged()
                }
            val r2 = db.collection("agencyJoinRequests").whereEqualTo("targetAgentUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    asOwner.clear()
                    snap?.documents?.forEach { d ->
                        d.toObject(AgencyJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { asOwner[it.id] = it }
                    }
                    emitMerged()
                }
            awaitClose { r1.remove(); r2.remove() }
        }
    }

    /**
     * Method 1 confirmed Join Agent flow:
     * Enforces all 3 platform rules:
     * 1. An agency owner cannot join another agency.
     * 2. A host can only belong to one agency at a time.
     * 3. Leaving requires applying to the Agency Owner.
     */
    suspend fun joinAgencyConfirmed(
        me: UserProfile,
        targetAgency: AgentProfile,
        myOwnAgency: AgentProfile?,
        settings: AppSettings
    ): Result<Unit> {
        val myUid = uid()
        if (myOwnAgency != null && myOwnAgency.status.equals("approved", ignoreCase = true)) {
            return Result.failure(IllegalStateException("An agency is not allowed to join other agencies."))
        }
        if (targetAgency.agentUid == myUid) {
            return Result.failure(IllegalStateException("You cannot join your own agency."))
        }
        if (!targetAgency.enabled || !targetAgency.status.equals("approved", ignoreCase = true)) {
            return Result.failure(IllegalStateException("This agency is not currently accepting hosts."))
        }
        if (!me.hostAgencyUid.isNullOrBlank() && !settings.allowMultiAgency) {
            return Result.failure(IllegalStateException("Every host can only join one agency. Please apply to your agent to leave first."))
        }
        val resolvedCode = targetAgency.ownerLalaId?.filter { it.isDigit() }?.takeIf { it.length >= 4 }
            ?: targetAgency.agencyIdCode?.takeIf { it.isNotBlank() }
            ?: targetAgency.inviteCode.takeIf { it.isNotBlank() }
            ?: "AG-LIVE"

        return safeCall(OperationType.UPDATE, "users/$myUid") {
            db.collection("users").document(myUid).update(
                mapOf(
                    "hostAgencyUid" to targetAgency.agentUid,
                    "agencyName" to targetAgency.agencyName.take(80),
                    "agencyCode" to resolvedCode.take(24),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                db.collection("publicProfiles").document(myUid).update(
                    mapOf(
                        "agencyUid" to targetAgency.agentUid,
                        "agencyName" to targetAgency.agencyName.take(80),
                        "agencyCode" to resolvedCode.take(24),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            runCatching {
                val hostRef = db.collection("hosts").document(myUid)
                val hostSnap = hostRef.get().await()
                if (hostSnap.exists()) {
                    hostRef.update(
                        mapOf(
                            "agencyUid" to targetAgency.agentUid,
                            "agencyName" to targetAgency.agencyName.take(80),
                            "status" to "active",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    hostRef.set(
                        mapOf(
                            "hostUid" to myUid,
                            "hostName" to me.displayName.ifBlank { "Lala Host" }.take(60),
                            "hostLalaId" to me.lalaId.ifBlank { "LL000000" }.take(24),
                            "agencyUid" to targetAgency.agentUid,
                            "agencyName" to targetAgency.agencyName.take(80),
                            "verified" to true,
                            "status" to "active",
                            "commissionRate" to 70,
                            "monthlySalaryCoins" to 0,
                            "workingHours" to 0,
                            "liveSessions" to 0,
                            "totalPointsEarned" to 0,
                            "bonusEarned" to 0,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            runCatching {
                val reqId = "ajr_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                db.collection("agencyJoinRequests").document(reqId).set(
                    mapOf(
                        "userUid" to myUid,
                        "userName" to me.displayName.ifBlank { "Lala Host" }.take(60),
                        "userLalaId" to me.lalaId.ifBlank { "LL000000" }.take(24),
                        "targetAgentUid" to targetAgency.agentUid,
                        "targetAgencyName" to targetAgency.agencyName.take(80),
                        "targetAgencyCode" to resolvedCode.take(24),
                        "requestType" to "join",
                        "status" to "approved",
                        "note" to "Joined via Method 1 Agent ID",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            runCatching {
                db.collection("agents").document(targetAgency.agentUid).update(
                    mapOf(
                        "hostCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            sendSocialNotification(
                targetUid = targetAgency.agentUid,
                category = "system_message",
                title = "New Host Joined Your Agency",
                body = "${me.displayName} (ID: ${me.lalaId.filter { it.isDigit() }.ifBlank { me.lalaId }}) joined ${targetAgency.agencyName} via Agent ID."
            )
        }
    }

    suspend fun submitAgencyRequest(
        me: UserProfile,
        targetAgency: AgentProfile,
        requestType: String, // join, leave, transfer
        note: String,
        settings: AppSettings
    ): Result<Unit> {
        val myUid = uid()
        if (requestType == "join" && !me.hostAgencyUid.isNullOrBlank() && !settings.allowMultiAgency) {
            return Result.failure(IllegalStateException("You already belong to ${me.agencyName ?: "an agency"}. Request a Leave or Transfer first."))
        }
        val reqId = "ajr_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        return safeCall(OperationType.CREATE, "agencyJoinRequests/$reqId") {
            db.collection("agencyJoinRequests").document(reqId).set(
                mapOf(
                    "userUid" to myUid,
                    "userName" to me.displayName.take(60),
                    "userLalaId" to me.lalaId.ifBlank { "LL000000" },
                    "targetAgentUid" to targetAgency.agentUid,
                    "targetAgencyName" to targetAgency.agencyName.take(80),
                    "targetAgencyCode" to targetAgency.inviteCode.take(24),
                    "requestType" to requestType,
                    "status" to "pending",
                    "note" to note.trim().take(240),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendSocialNotification(
                targetUid = targetAgency.agentUid,
                category = "system_message",
                title = "Agency ${requestType.replaceFirstChar { it.uppercase() }} Request",
                body = "${me.displayName} (${me.lalaId}) submitted a $requestType request for ${targetAgency.agencyName}."
            )
        }
    }

    suspend fun reviewAgencyRequest(request: AgencyJoinRequest, approve: Boolean): Result<Unit> =
        safeCall(OperationType.UPDATE, "agencyJoinRequests/${request.id}") {
            db.collection("agencyJoinRequests").document(request.id).update(
                mapOf(
                    "status" to if (approve) "approved" else "rejected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (approve) {
                val joining = request.requestType == "join" || request.requestType == "transfer"
                val newAgencyUid = if (joining) request.targetAgentUid else ""
                val newAgencyName = if (joining) request.targetAgencyName else ""
                val newAgencyCode = if (joining) request.targetAgencyCode else ""

                // Update user's profile & public directory
                runCatching {
                    db.collection("users").document(request.userUid).update(
                        mapOf(
                            "hostAgencyUid" to newAgencyUid,
                            "agencyName" to newAgencyName,
                            "agencyCode" to newAgencyCode,
                            "hostVerified" to joining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                runCatching {
                    db.collection("publicProfiles").document(request.userUid).update(
                        mapOf(
                            "agencyUid" to newAgencyUid,
                            "agencyName" to newAgencyName,
                            "agencyCode" to newAgencyCode,
                            "hostVerified" to joining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                if (joining) {
                    runCatching {
                        db.collection("hosts").document(request.userUid).set(
                            mapOf(
                                "hostUid" to request.userUid,
                                "hostName" to request.userName.take(60),
                                "hostLalaId" to request.userLalaId.take(24),
                                "agencyUid" to request.targetAgentUid,
                                "agencyName" to request.targetAgencyName.take(80),
                                "verified" to true,
                                "status" to "active",
                                "commissionRate" to 70,
                                "monthlySalaryCoins" to 0,
                                "workingHours" to 0,
                                "liveSessions" to 0,
                                "totalPointsEarned" to 0,
                                "bonusEarned" to 0,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).await()
                    }
                    runCatching {
                        val agSnap = db.collection("agents").document(request.targetAgentUid).get().await()
                        val curCount = agSnap.getLong("hostCount")?.toInt() ?: 0
                        db.collection("agents").document(request.targetAgentUid).update(
                            mapOf("hostCount" to curCount + 1, "updatedAt" to FieldValue.serverTimestamp())
                        ).await()
                    }
                }
                sendSocialNotification(
                    targetUid = request.userUid,
                    category = "system_message",
                    title = "Agency Request Approved",
                    body = if (joining) {
                        "Welcome to ${request.targetAgencyName} (Code: ${request.targetAgencyCode})!"
                    } else {
                        "Your request to leave ${request.targetAgencyName} has been approved."
                    }
                )
            }
        }

    suspend fun leaveMyAgencyDirectly(me: UserProfile): Result<Unit> {
        val myUid = uid()
        return safeCall(OperationType.UPDATE, "users/$myUid") {
            db.collection("users").document(myUid).update(
                mapOf(
                    "hostAgencyUid" to "",
                    "agencyName" to "",
                    "agencyCode" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("publicProfiles").document(myUid).update(
                mapOf(
                    "agencyUid" to "",
                    "agencyName" to "",
                    "agencyCode" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeMyDiamondLedger(hostUid: String): Flow<List<DiamondLedgerEntry>> = callbackFlow {
        if (hostUid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("diamondLedger")
            .whereEqualTo("hostUid", hostUid)
            .limit(120)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(DiamondLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAtMillis } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    private suspend fun sendSocialNotification(
        targetUid: String,
        category: String,
        title: String,
        body: String,
        deterministicId: String? = null
    ) {
        if (targetUid.isBlank()) return
        runCatching {
            val nid = deterministicId
                ?.replace(Regex("[^a-zA-Z0-9_-]"), "")
                ?.take(64)
                ?.takeIf { it.isNotBlank() }
                ?: "sn_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.collection("users").document(targetUid).collection("notifications").document(nid).set(
                mapOf(
                    "userId" to targetUid,
                    "category" to category,
                    "title" to title.take(120),
                    "body" to body.take(1000),
                    "verifiedOfficial" to false,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }
}

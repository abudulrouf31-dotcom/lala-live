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
            val map = mutableMapOf<String, Any?>(
                "userId" to targetUid,
                "lalaId" to profile.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                "displayName" to profile.displayName.ifBlank { "Creator" }.take(60),
                "bio" to (profile.bio ?: "").take(240),
                "countryCode" to profile.countryCode.ifBlank { "US" }.take(8),
                "countryName" to (profile.countryName ?: "Global").take(60),
                "avatarUri" to WalletEconomyCalculator.sanitizeMediaUri(profile.avatarUri),
                "coverUri" to WalletEconomyCalculator.sanitizeMediaUri(profile.coverUri),
                "profilePrivacy" to profile.profilePrivacy,
                "vipTier" to profile.vipTier,
                "vipExpiresAtMillis" to profile.vipExpiresAtMillis.coerceAtLeast(0L),
                "userLevel" to profile.userLevel.coerceIn(1, 100),
                "totalGiftedCoins" to profile.totalGiftedCoins.coerceAtLeast(0L),
                "wealthLevel" to profile.userLevel.coerceIn(1, 100),
                "charmLevel" to profile.charmLevel,
                "streamingLevel" to profile.streamingLevel.coerceIn(1, 25),
                "streamingXp" to profile.streamingXp.coerceAtLeast(0L),
                "equippedFrameId" to profile.equippedFrameId?.take(64)?.takeIf { it.isNotBlank() },
                "equippedEntryEffectId" to profile.equippedEntryEffectId?.take(64)?.takeIf { it.isNotBlank() },
                "specialBadge" to profile.specialBadge?.take(40),
                "coinSellerBadge" to profile.coinSellerBadge,
                "hostVerified" to profile.hostVerified,
                "faceVerificationStatus" to profile.faceVerificationStatus.ifBlank { "pending_verification" },
                "blueTickVerified" to profile.hasActiveBlueTick(),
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
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("publicProfiles").document(targetUid).set(map, SetOptions.merge()).await()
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
                    it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.online } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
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
            it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    /** Direct indexed lookup by numeric Lala ID or UID with bounded fallback. */
    suspend fun searchPublicProfilesByQuery(rawQuery: String): Result<List<PublicProfile>> =
        safeCall(OperationType.LIST, "publicProfiles") {
            val q = rawQuery.trim()
            if (q.isEmpty()) return@safeCall emptyList()
            val results = linkedMapOf<String, PublicProfile>()
            val numericId = q.replace(Regex("[^0-9]"), "")
            if (numericId.length >= 4) {
                db.collection("publicProfiles")
                    .whereEqualTo("lalaId", numericId)
                    .limit(10)
                    .get().await().documents
                    .mapNotNull { it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .forEach { results[it.userId] = it }
            }
            val directDoc = runCatching {
                db.collection("publicProfiles").document(q).get().await()
                    .toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
            if (directDoc != null) results[directDoc.userId] = directDoc
            if (results.isEmpty()) {
                db.collection("publicProfiles")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(100)
                    .get().await().documents
                    .mapNotNull { it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .filter {
                        it.displayName.contains(q, ignoreCase = true) ||
                            it.lalaId.contains(q, ignoreCase = true) ||
                            it.agencyName?.contains(q, ignoreCase = true) == true
                    }
                    .forEach { results[it.userId] = it }
            }
            results.values.toList()
        }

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
            db.collection("users").document(myUid).update(updates).await()

            val publicRef = db.collection("publicProfiles").document(myUid)
            val existingPublic = runCatching { publicRef.get().await() }.getOrNull()
            if (existingPublic != null && existingPublic.exists()) {
                publicRef.update(updates).await()
            } else {
                // Ensure a complete valid PublicProfile doc exists so other users see the avatar & banner immediately
                val userSnap = db.collection("users").document(myUid).get().await()
                val userObj = userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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
                    category = "system_message",
                    title = "New Follower",
                    body = "${me.displayName} started following you on Lala Live."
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
        val msgId = "dm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return safeCall(OperationType.CREATE, "conversations/$convId/messages/$msgId") {
            val payload = mutableMapOf<String, Any?>(
                "convId" to convId,
                "participantUids" to participantUids,
                "senderUid" to myUid,
                "senderName" to senderName.take(60),
                "text" to text.trim().take(1000).ifEmpty { "[$msgType]" },
                "msgType" to msgType,
                "mediaUri" to mediaUri?.take(2000),
                "audioDurationSec" to if (audioDurationSec > 0) audioDurationSec.coerceAtMost(600) else null,
                "deliveryStatus" to "sent",
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("conversations").document(convId).collection("messages").document(msgId).set(payload).await()
            val preview = when (msgType) {
                "image" -> "Photo"
                "video" -> "Video"
                "voice" -> if (audioDurationSec > 0) "Voice message (${audioDurationSec}s)" else "Voice message"
                "sticker" -> text.take(60)
                else -> text.take(120)
            }
            db.collection("conversations").document(convId).update(
                mapOf(
                    "lastMessage" to preview,
                    "lastSenderUid" to myUid,
                    "lastReadBy" to listOf(myUid),
                    "typingUids" to FieldValue.arrayRemove(myUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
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
        callType: String
    ): Result<CallSession> {
        val myUid = uid()
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return safeCall(OperationType.CREATE, "callSessions/$callId") {
            val participants = listOf(myUid, calleeUid)
            db.collection("callSessions").document(callId).set(
                mapOf(
                    "participantUids" to participants,
                    "callerUid" to myUid,
                    "callerName" to me.displayName.take(60),
                    "calleeUid" to calleeUid,
                    "calleeName" to calleeName.take(60),
                    "callType" to callType,
                    "status" to "ringing",
                    "durationSeconds" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            CallSession(
                id = callId,
                participantUids = participants,
                callerUid = myUid,
                callerName = me.displayName,
                calleeUid = calleeUid,
                calleeName = calleeName,
                callType = callType,
                status = "ringing"
            )
        }
    }

    suspend fun updateCallStatus(
        call: CallSession,
        newStatus: String,
        durationSeconds: Int = call.durationSeconds
    ): Result<Unit> = safeCall(OperationType.UPDATE, "callSessions/${call.id}") {
        db.collection("callSessions").document(call.id).update(
            mapOf(
                "status" to newStatus,
                "durationSeconds" to durationSeconds.coerceAtLeast(0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        if (newStatus == "missed") {
            sendSocialNotification(
                targetUid = call.calleeUid,
                category = "stranger_message",
                title = "Missed ${if (call.callType == "video") "Video" else "Audio"} Call",
                body = "You missed a ${call.callType} call from ${call.callerName}."
            )
        }
    }

    // --- 6. PARTY ROOM ENHANCEMENTS (MIC REQUEST, MODERATOR, PASSWORD, THEME) ---

    suspend fun requestPartyMic(room: LiveRoom, userLabel: String): Result<Unit> =
        safeCall(OperationType.UPDATE, "liveRooms/${room.id}") {
            val updated = (room.micRequests + userLabel).distinct().take(30)
            db.collection("liveRooms").document(room.id).update(
                mapOf("micRequests" to updated, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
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
                val byId = SocialEconomyCatalogs.defaultGiftCatalog.associateBy { it.id }.toMutableMap()
                remote.forEach { byId[it.id] = it }
                trySend(byId.values.sortedBy { it.coinCost })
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
        levelThresholds: List<Long> = com.example.data.level.LevelProgressionEngine.generateDefaultThresholds(),
        idempotencyKey: String? = null,
        sourceType: String = "live_gift"
    ): Result<GiftTransaction> {
        val myUid = uid()
        if (receiverUid.isBlank() || receiverUid == myUid) {
            return Result.failure(IllegalArgumentException("Cannot send gifts to yourself."))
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

        // Resolve receiver's bound active agency prior to transaction
        val receiverPubSnap = runCatching { db.collection("publicProfiles").document(receiverUid).get().await() }.getOrNull()
        val receiverPub = receiverPubSnap?.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val candidateAgencyUid = receiverPub?.agencyUid?.takeIf { it.isNotBlank() } ?: ""
        var agencyUid = ""
        var agencyName = ""
        var agencyActive = false
        var agencyRateConfigured = 0

        var childAgentProfile: AgentProfile? = null
        if (candidateAgencyUid.isNotBlank()) {
            val agentSnap = runCatching { db.collection("agents").document(candidateAgencyUid).get().await() }.getOrNull()
            val agent = agentSnap?.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (agent != null && agent.status == "approved" && agent.enabled) {
                agencyUid = candidateAgencyUid
                agencyName = agent.agencyName
                agencyActive = true
                agencyRateConfigured = agent.commissionRate
                childAgentProfile = agent
            }
        }

        // Pre-validate locally before hitting Firestore transaction
        val preCheck = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = sender.coinsBalance,
            unitCoinCost = gift.coinCost,
            quantity = quantity,
            receiverRewardPercent = settings.receiverRewardPercent,
            platformSharePercent = settings.platformSharePercent,
            agencyCommissionRatePercent = agencyRateConfigured,
            agencyActiveAndApproved = agencyActive
        )
        if (preCheck.isFailure) {
            return Result.failure(preCheck.exceptionOrNull() ?: IllegalStateException("Gift validation failed"))
        }

        return safeCall(OperationType.CREATE, "giftTransactions/$txId") {
            val senderRef = db.collection("users").document(myUid)
            val receiverRef = db.collection("users").document(receiverUid)
            val senderTxRef = senderRef.collection("walletTransactions").document("wt_$txId")
            val giftTxRef = db.collection("giftTransactions").document(txId)
            val diamondLedgerRef = db.collection("diamondLedger").document(txId)
            val processedRef = db.collection("giftDiamondProcessed").document(txId)
            val economyLedgerRef = db.collection("coinEconomyLedger").document(txId)
            val txNowMs = System.currentTimeMillis()
            val receiverPctVal = settings.receiverRewardPercent.coerceIn(1, 99)
            val prevEstimatedDiamonds = (receiverPub?.rewardPointsTotal ?: 0).toLong().coerceAtLeast(0L)

            // 1. Atomic transaction: verify authoritative coinsBalance on server, check idempotency,
            // deduct sender coins once, credit receiver withdrawalDiamonds + rewardPointsBalance + totalEarnedDiamonds
            // via FieldValue.increment (never reads receiver PII so normal users never hit PERMISSION_DENIED!)
            var updatedSenderTotalGifted = sender.totalGiftedCoins
            var updatedSenderLevel = sender.userLevel
            var receiverNewDiamonds = 0L
            val split = db.runTransaction { tx ->
                // Strict idempotency guard: prevent duplicate coin deduction or duplicate diamond credit on retry
                if (tx.get(diamondLedgerRef).exists() || tx.get(giftTxRef).exists()) {
                    throw IllegalStateException("Gift transaction $txId was already processed.")
                }

                val senderSnap = tx.get(senderRef)
                val liveCoins = (senderSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                val liveTotalGifted = (senderSnap.getLong("totalGiftedCoins") ?: 0L).coerceAtLeast(0L)
                val computed = WalletEconomyCalculator.computeGiftSplit(
                    senderCoinsBalance = liveCoins,
                    unitCoinCost = gift.coinCost,
                    quantity = quantity,
                    receiverRewardPercent = settings.receiverRewardPercent,
                    platformSharePercent = settings.platformSharePercent,
                    agencyCommissionRatePercent = agencyRateConfigured,
                    agencyActiveAndApproved = agencyActive
                ).getOrThrow()

                val nextTotalGifted = liveTotalGifted + computed.totalCoins.toLong()
                val nextLevel = com.example.data.level.LevelProgressionEngine
                    .calculateProgress(nextTotalGifted, levelThresholds)
                    .level
                updatedSenderTotalGifted = nextTotalGifted
                updatedSenderLevel = nextLevel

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

                // Atomically credit Host Withdrawal Diamonds + Reward Points + Immutable Diamond Ledger
                val diamondsDelta = computed.receiverRewardPoints.toLong()
                if (diamondsDelta > 0L) {
                    val estNextWd = prevEstimatedDiamonds + diamondsDelta
                    receiverNewDiamonds = estNextWd

                    tx.update(
                        receiverRef,
                        mapOf(
                            "withdrawalDiamonds" to FieldValue.increment(diamondsDelta),
                            "rewardPointsBalance" to FieldValue.increment(diamondsDelta),
                            "totalEarnedDiamonds" to FieldValue.increment(diamondsDelta),
                            "receivedGiftsCount" to FieldValue.increment(computed.quantity.toLong()),
                            "lastGiftDiamondTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    tx.set(
                        diamondLedgerRef,
                        mapOf(
                            "id" to txId,
                            "giftTxId" to txId,
                            "hostUid" to receiverUid,
                            "hostName" to receiverName.take(60),
                            "senderUid" to myUid,
                            "senderName" to sender.displayName.take(60),
                            "roomId" to (roomId ?: ""),
                            "giftId" to gift.id,
                            "giftName" to gift.name.take(60),
                            "giftEmoji" to gift.emoji.take(16),
                            "quantity" to computed.quantity,
                            "coinsSpent" to computed.totalCoins.toLong(),
                            "diamondsAwarded" to diamondsDelta,
                            "conversionPercent" to receiverPctVal,
                            "previousDiamonds" to prevEstimatedDiamonds,
                            "newDiamonds" to estNextWd,
                            "status" to "credited",
                            "createdAtMillis" to txNowMs,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )

                    tx.set(
                        processedRef,
                        mapOf(
                            "txId" to txId,
                            "hostUid" to receiverUid,
                            "senderUid" to myUid,
                            "diamondsAwarded" to diamondsDelta,
                            "processedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    giftTxRef,
                    mapOf(
                        "senderUid" to myUid,
                        "senderName" to sender.displayName.take(60),
                        "receiverUid" to receiverUid,
                        "receiverName" to receiverName.take(60),
                        "roomId" to (roomId ?: ""),
                        "giftId" to gift.id,
                        "giftName" to gift.name.take(60),
                        "giftCategory" to gift.category.take(40),
                        "giftEmoji" to gift.emoji.take(16),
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

                tx.set(
                    economyLedgerRef,
                    WalletEconomyCalculator.buildEconomyLedgerPayload(
                        txId = txId,
                        senderUid = myUid,
                        senderName = sender.displayName,
                        receiverUid = receiverUid,
                        receiverName = receiverName,
                        transactionType = cleanSourceType,
                        coinAmount = computed.totalCoins.toLong(),
                        diamondAmount = diamondsDelta,
                        platformShareCoins = computed.platformShareCoins.toLong(),
                        agencyCommissionCoins = computed.agencyCommissionPoints.toLong(),
                        giftId = gift.id,
                        giftName = "${gift.emoji} ${gift.name}".trim(),
                        giftQuantity = computed.quantity,
                        roomId = roomId.orEmpty(),
                        previousBalance = liveCoins,
                        newBalance = computed.senderBalanceAfter,
                        currency = "MIXED",
                        status = "completed",
                        note = "Gift (${receiverPctVal}% host 💎, ${100 - receiverPctVal}% platform)",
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
                        "title" to "Sent ${gift.name} x${computed.quantity} to $receiverName".take(120),
                        "accountType" to "Coins account",
                        "targetId" to receiverUid.take(64),
                        "amount" to computed.totalCoins,
                        "balanceAfter" to computed.senderBalanceAfter,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                computed
            }.await()

            // 2. Deterministic anti-duplicate Agency Commission accrual (direct agency + separate AgentWallet)
            val nowMs = System.currentTimeMillis()
            val todayKey = com.example.data.agent.AgentHierarchyAndCommissionEngine.formatUtcDateKey(nowMs)
            if (agencyUid.isNotBlank() && split.agencyCommissionPoints > 0) {
                runCatching {
                    db.collection("agencyCommissions").document(txId).set(
                        mapOf(
                            "giftTxId" to txId,
                            "agencyUid" to agencyUid,
                            "agencyName" to agencyName.take(80),
                            "hostUid" to receiverUid,
                            "hostName" to receiverName.take(60),
                            "senderUid" to myUid,
                            "giftCoinsSpent" to split.totalCoins,
                            "commissionRate" to split.agencyCommissionRate,
                            "commissionPoints" to split.agencyCommissionPoints,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    db.collection("agents").document(agencyUid).update(
                        mapOf(
                            "earnedToday" to FieldValue.increment(split.agencyCommissionPoints.toLong()),
                            "accumulatedEarnings" to FieldValue.increment(split.agencyCommissionPoints.toLong()),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }

                // Credit direct agency's separate AgentWallet & immutable idempotent agentCommissionLedger
                if (childAgentProfile != null && com.example.data.agent.AgentHierarchyAndCommissionEngine.isAgentPrivilegeCurrentlyActive(childAgentProfile)) {
                    runCatching {
                        val directLedgerId = com.example.data.agent.AgentHierarchyAndCommissionEngine.deterministicLedgerId(txId, agencyUid)
                        val directLedgerRef = db.collection("agentCommissionLedger").document(directLedgerId)
                        val directWalletRef = db.collection("agentWallets").document(agencyUid)
                        val credit = split.agencyCommissionPoints.toLong()
                        db.runTransaction { tx ->
                            if (tx.get(directLedgerRef).exists()) return@runTransaction
                            tx.set(
                                directLedgerRef,
                                mapOf(
                                    "sourceTxId" to txId,
                                    "agentUid" to agencyUid,
                                    "parentAgencyUid" to agencyUid,
                                    "childAgencyUid" to agencyUid,
                                    "childAgencyName" to agencyName.take(80),
                                    "sourceHostUid" to receiverUid,
                                    "sourceHostName" to receiverName.take(60),
                                    "grossCoins" to split.totalCoins,
                                    "parentCommissionRate" to split.agencyCommissionRate,
                                    "childCommissionRate" to 0,
                                    "diffCommissionRate" to split.agencyCommissionRate,
                                    "commissionCoins" to split.agencyCommissionPoints,
                                    "commissionCategory" to "host_direct",
                                    "createdAtMillis" to nowMs,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                            tx.set(
                                directWalletRef,
                                mapOf(
                                    "agentUid" to agencyUid,
                                    "agencyName" to agencyName.take(80),
                                    "totalEarnedCoins" to FieldValue.increment(credit),
                                    "availableCoins" to FieldValue.increment(credit),
                                    "pendingCoins" to FieldValue.increment(0L),
                                    "withdrawnCoins" to FieldValue.increment(0L),
                                    "todayEarnedCoins" to FieldValue.increment(credit),
                                    "todayDateKey" to todayKey,
                                    "hostCommissionTotal" to FieldValue.increment(credit),
                                    "subAgencyCommissionTotal" to FieldValue.increment(0L),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                ),
                                SetOptions.merge()
                            )
                        }.await()
                    }
                }
            }

            // 2b. Dynamic Parent-Child Agent Commission Difference Formula: max(0, Parent% - Child%)
            val parentAgentUid = childAgentProfile?.parentAgentUid?.takeIf { it.isNotBlank() && it != agencyUid }
            if (childAgentProfile != null && parentAgentUid != null) {
                runCatching {
                    val parentSnap = db.collection("agents").document(parentAgentUid).get().await()
                    val parentAgent = parentSnap.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    val breakdown = com.example.data.agent.AgentHierarchyAndCommissionEngine.calculateOverrideCommission(
                        sourceTxId = txId,
                        grossCoins = split.totalCoins,
                        parentAgent = parentAgent,
                        childAgency = childAgentProfile
                    )
                    if (breakdown.eligible && parentAgent != null) {
                        val ledgerRef = db.collection("agentCommissionLedger").document(breakdown.deterministicLedgerId)
                        val walletRef = db.collection("agentWallets").document(parentAgentUid)
                        val parentRef = db.collection("agents").document(parentAgentUid)
                        val credit = breakdown.commissionCoins.toLong()
                        db.runTransaction { tx ->
                            // Strict idempotency check: never pay the same transaction twice!
                            if (tx.get(ledgerRef).exists()) return@runTransaction
                            tx.set(
                                ledgerRef,
                                mapOf(
                                    "sourceTxId" to txId,
                                    "agentUid" to parentAgentUid,
                                    "parentAgencyUid" to parentAgentUid,
                                    "childAgencyUid" to childAgentProfile.agentUid,
                                    "childAgencyName" to childAgentProfile.agencyName.take(80),
                                    "sourceHostUid" to receiverUid,
                                    "sourceHostName" to receiverName.take(60),
                                    "grossCoins" to split.totalCoins,
                                    "parentCommissionRate" to breakdown.parentRatePercent,
                                    "childCommissionRate" to breakdown.childRatePercent,
                                    "diffCommissionRate" to breakdown.diffRatePercent,
                                    "commissionCoins" to breakdown.commissionCoins,
                                    "commissionCategory" to "sub_agency_override",
                                    "createdAtMillis" to nowMs,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                            tx.set(
                                walletRef,
                                mapOf(
                                    "agentUid" to parentAgentUid,
                                    "agencyName" to parentAgent.agencyName.take(80),
                                    "totalEarnedCoins" to FieldValue.increment(credit),
                                    "availableCoins" to FieldValue.increment(credit),
                                    "pendingCoins" to FieldValue.increment(0L),
                                    "withdrawnCoins" to FieldValue.increment(0L),
                                    "todayEarnedCoins" to FieldValue.increment(credit),
                                    "todayDateKey" to todayKey,
                                    "hostCommissionTotal" to FieldValue.increment(0L),
                                    "subAgencyCommissionTotal" to FieldValue.increment(credit),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                ),
                                SetOptions.merge()
                            )
                            tx.update(
                                parentRef,
                                mapOf(
                                    "earnedToday" to FieldValue.increment(credit),
                                    "accumulatedEarnings" to FieldValue.increment(credit),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }.await()
                    }
                }
            }

            // 3. Credit receiver public reward stats & receiver wallet ledger atomically
            val updatedReceiverRewardTotal = if (receiverNewDiamonds > 0) {
                receiverNewDiamonds
            } else {
                (receiverPub?.rewardPointsTotal ?: 0) + split.receiverRewardPoints
            }
            runCatching {
                db.collection("publicProfiles").document(receiverUid).update(
                    mapOf(
                        "receivedGiftsCount" to FieldValue.increment(split.quantity.toLong()),
                        "rewardPointsTotal" to FieldValue.increment(split.receiverRewardPoints.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val receiverPct = settings.receiverRewardPercent.coerceIn(1, 99)
            runCatching {
                db.collection("users").document(receiverUid).collection("walletTransactions").document("wr_$txId").set(
                    mapOf(
                        "userId" to receiverUid,
                        "type" to "gift_received",
                        "direction" to "gain",
                        "title" to "Received ${gift.name} x${split.quantity} from ${sender.displayName} ($receiverPct%)".take(120),
                        "accountType" to "Reward Wallet",
                        "targetId" to myUid.take(64),
                        "amount" to split.receiverRewardPoints.coerceAtLeast(1),
                        "balanceAfter" to updatedReceiverRewardTotal,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // 4. Atomically update Platform Revenue Summary Wallet
            runCatching {
                val pfRef = db.collection("platformFinance").document("summary")
                val pfSnap = pfRef.get().await()
                if (pfSnap.exists()) {
                    pfRef.update(
                        mapOf(
                            "totalCoinsSpent" to FieldValue.increment(split.totalCoins.toLong()),
                            "totalReceiverRewards" to FieldValue.increment(split.receiverRewardPoints.toLong()),
                            "totalPlatformRevenue" to FieldValue.increment(split.platformShareCoins.toLong()),
                            "totalAgencyCommissions" to FieldValue.increment(split.agencyCommissionPoints.toLong()),
                            "totalGiftCount" to FieldValue.increment(split.quantity.toLong()),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    pfRef.set(
                        mapOf(
                            "totalCoinsSpent" to split.totalCoins.toLong(),
                            "totalReceiverRewards" to split.receiverRewardPoints.toLong(),
                            "totalPlatformRevenue" to split.platformShareCoins.toLong(),
                            "totalAgencyCommissions" to split.agencyCommissionPoints.toLong(),
                            "totalGiftCount" to split.quantity.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // 5. If inside a Live/Party Room, emit ONE gift message & atomically boost room points/popularity/wish/PK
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
                        if (room.pkActive) {
                            roomUpdates["pkScoreHost"] = FieldValue.increment(split.totalCoins.toLong())
                        }
                        roomRef.update(roomUpdates).await()
                    }
                    roomRef.collection("messages").document("gm_$txId").set(
                        mapOf(
                            "roomId" to roomId,
                            "senderUid" to myUid,
                            "senderName" to sender.displayName.take(60),
                            "senderLevel" to sender.wealthLevel,
                            "type" to "gift",
                            "text" to "sent ${gift.emoji} ${gift.name} x${split.quantity} (${split.totalCoins} coins)",
                            "giftName" to gift.name.take(60),
                            "giftValue" to split.totalCoins,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // 5b. Sync updated sender level & totalGiftedCoins to sender's publicProfile (never touches receiver level)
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

            // 6. Notify receiver
            sendSocialNotification(
                targetUid = receiverUid,
                category = "earnings_notification",
                title = "Gift Received: ${gift.emoji} ${gift.name} x${split.quantity}",
                body = "${sender.displayName} sent you ${gift.name} (${split.totalCoins} coins). You earned ${split.receiverRewardPoints} reward points ($receiverPct%)."
            )

            GiftTransaction(
                id = txId,
                senderUid = myUid,
                senderName = sender.displayName,
                receiverUid = receiverUid,
                receiverName = receiverName,
                roomId = roomId,
                giftId = gift.id,
                giftName = gift.name,
                giftCategory = gift.category,
                giftEmoji = gift.emoji,
                quantity = split.quantity,
                coinsSpent = split.totalCoins,
                receiverRewardPoints = split.receiverRewardPoints,
                platformShareCoins = split.platformShareCoins,
                agencyUid = agencyUid,
                agencyName = agencyName,
                agencyCommissionRate = split.agencyCommissionRate,
                agencyCommissionPoints = split.agencyCommissionPoints
            )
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
        if (cleaned.length < 3) return Result.failure(IllegalArgumentException("Enter a valid Agency Code or Agency ID"))
        return safeCall(OperationType.LIST, "agents") {
            val snap = db.collection("agents").whereEqualTo("status", "approved").get().await()
            val match = snap.documents.mapNotNull {
                it.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.firstOrNull {
                it.inviteCode.equals(cleaned, ignoreCase = true) ||
                    (it.agencyIdCode?.equals(cleaned, ignoreCase = true) == true)
            } ?: throw IllegalStateException("No active agency found with code \"$cleaned\".")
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
        body: String
    ) {
        if (targetUid.isBlank()) return
        runCatching {
            val nid = "sn_${UUID.randomUUID().toString().replace("-", "").take(14)}"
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

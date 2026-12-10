package com.example.data.virtualstore

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.data.UserProfile
import com.example.data.WalletEconomyCalculator
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class VirtualStoreRepository(context: Context) {

    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val mediaRepo = FirebaseMediaRepository(appContext)

    private fun parseVirtualItem(doc: DocumentSnapshot): VirtualItem? {
        if (!doc.exists()) return null
        return runCatching {
            val base = doc.toObject(VirtualItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return null
            @Suppress("UNCHECKED_CAST")
            val rawOptions = (doc.get("durationOptions") as? List<*>)
                ?.mapNotNull { it as? Map<*, *> }
                ?.map { VirtualItemDurationOption.fromMap(it) }
                ?: base.durationOptions
            base.copy(
                id = doc.id,
                itemId = base.itemId.ifBlank { doc.id },
                durationOptions = rawOptions
            )
        }.getOrNull()
    }

    fun observeAllVirtualItems(): Flow<List<VirtualItem>> = callbackFlow {
        val reg = db.collection(VIRTUAL_ITEMS_COL)
            .limit(250)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeAllVirtualItems error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { parseVirtualItem(it) }.orEmpty()
                trySend(VirtualStoreEngine.sortStoreItems(list))
            }
        awaitClose { reg.remove() }
    }

    fun observePublishedStoreItems(): Flow<List<VirtualItem>> = callbackFlow {
        val reg = db.collection(VIRTUAL_ITEMS_COL)
            .whereEqualTo("published", true)
            .whereEqualTo("archived", false)
            .limit(250)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observePublishedStoreItems error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { parseVirtualItem(it) }
                    .orEmpty()
                trySend(VirtualStoreEngine.filterActiveStoreItems(list))
            }
        awaitClose { reg.remove() }
    }

    fun observeUserVirtualItems(userId: String): Flow<List<UserVirtualItem>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection(USER_VIRTUAL_ITEMS_COL)
            .whereEqualTo("userId", userId)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeUserVirtualItems error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(UserVirtualItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(id = doc.id)
                    }.getOrNull()
                }.orEmpty().sortedByDescending { it.assignedAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllAssignments(): Flow<List<UserVirtualItem>> = callbackFlow {
        val reg = db.collection(USER_VIRTUAL_ITEMS_COL)
            .orderBy("assignedAtMillis", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "observeAllAssignments error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(UserVirtualItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(id = doc.id)
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    private fun folderForType(type: VirtualItemType): MediaFolder = when (type) {
        VirtualItemType.PROFILE_FRAME, VirtualItemType.ID_FRAME, VirtualItemType.LIVE_FRAME -> MediaFolder.OFFICIAL_FRAME
        VirtualItemType.ENTRY_ANIMATION -> MediaFolder.OFFICIAL_ENTRY_ANIMATION
        VirtualItemType.BADGE -> MediaFolder.OFFICIAL_BADGE
        VirtualItemType.EFFECT -> MediaFolder.OFFICIAL_EFFECT
        VirtualItemType.NAME_DECORATION,
        VirtualItemType.CHAT_BUBBLE,
        VirtualItemType.ROOM_DECORATION,
        VirtualItemType.VIP_DECORATION,
        VirtualItemType.GIFT,
        VirtualItemType.BAG,
        VirtualItemType.UNIQUE_ID,
        VirtualItemType.CUSTOM -> MediaFolder.OFFICIAL_VIRTUAL_ITEM
    }

    /**
     * Uploads a custom transparent PNG/GIF/WebP asset, allocates an atomic unique prefixed ID
     * (FRAME-000001, IDFRAME-000001, LIVEFRAME-000001, ENTRY-000001, BADGE-000001, EFFECT-000001),
     * saves it into `virtual_items`, and writes an immutable `admin_audit_logs` record.
     */
    suspend fun createVirtualItem(
        actorUid: String,
        actorName: String,
        name: String,
        description: String,
        type: VirtualItemType,
        category: VirtualStoreCategory,
        pickedUri: Uri?,
        directAssetUrl: String?,
        displayPositions: List<String>,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        animationDurationMs: Int,
        visibilityDurationMs: Int,
        entryPosition: String,
        textEffect: String,
        showUserId: Boolean,
        showNickname: Boolean,
        soundEnabled: Boolean,
        applicableRoles: List<String>,
        applicableRoomTypes: List<String>,
        durationOptions: List<VirtualItemDurationOption>,
        featured: Boolean,
        limitedEdition: Boolean,
        newArrival: Boolean,
        popular: Boolean,
        published: Boolean,
        displayOrder: Int = 100,
        minVipTier: Int = 0,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<VirtualItem> = runCatching {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Item name is required." }
        val validOptions = VirtualStoreEngine.validateDurationOptions(durationOptions).getOrThrow()

        var assetUrl = directAssetUrl?.trim().orEmpty()
        var storagePath = ""
        var fileFormat = "png"

        if (pickedUri != null) {
            val uploaded = mediaRepo.uploadPickedImage(
                uri = pickedUri,
                folder = folderForType(type),
                ownerUidOverride = actorUid,
                linkedCollection = VIRTUAL_ITEMS_COL,
                linkedField = "assetUrl",
                onProgress = onUploadProgress
            ).getOrThrow()
            assetUrl = uploaded.record.downloadUrl
            storagePath = uploaded.record.storagePath
            fileFormat = VirtualStoreEngine.detectFileFormat(uploaded.record.contentType, assetUrl)
        } else {
            require(assetUrl.startsWith("https://") || assetUrl.startsWith("data:image/")) {
                "Please upload a transparent PNG, GIF, or WebP file."
            }
            fileFormat = VirtualStoreEngine.detectFileFormat(null, assetUrl)
        }

        val counterRef = db.collection(COUNTERS_COL).document(type.idPrefix)
        val nowMs = System.currentTimeMillis()
        val resolvedPositions = displayPositions.ifEmpty { VirtualDisplayPosition.defaultsFor(type) }

        val generatedItemId = db.runTransaction { tx ->
            val counterSnap = tx.get(counterRef)
            val nextSeq = (counterSnap.getLong("nextSeq") ?: 0L) + 1L
            val itemId = VirtualStoreEngine.generatePrefixedItemId(type, nextSeq)
            val itemRef = db.collection(VIRTUAL_ITEMS_COL).document(itemId)

            tx.set(
                counterRef,
                mapOf(
                    "prefix" to type.idPrefix,
                    "nextSeq" to nextSeq,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                itemRef,
                mapOf(
                    "itemId" to itemId,
                    "name" to cleanName,
                    "description" to description.trim().take(240),
                    "itemType" to type.code,
                    "category" to category.code,
                    "assetUrl" to assetUrl,
                    "previewUrl" to assetUrl,
                    "fileFormat" to fileFormat,
                    "storagePath" to storagePath.take(240),
                    "displayPositions" to resolvedPositions.take(16),
                    "scale" to scale.coerceIn(0.8f, 2.0f),
                    "offsetX" to offsetX.coerceIn(-40f, 40f),
                    "offsetY" to offsetY.coerceIn(-40f, 40f),
                    "animationDurationMs" to animationDurationMs.coerceIn(1500, 12000),
                    "visibilityDurationMs" to visibilityDurationMs.coerceIn(1500, 12000),
                    "entryPosition" to entryPosition.ifBlank { "top" },
                    "textEffect" to textEffect.ifBlank { "gold_shimmer" },
                    "showUserId" to showUserId,
                    "showNickname" to showNickname,
                    "soundEnabled" to soundEnabled,
                    "applicableRoles" to applicableRoles.ifEmpty { listOf("all") }.take(16),
                    "applicableRoomTypes" to applicableRoomTypes.ifEmpty { listOf("video", "audio", "party") }.take(16),
                    "durationOptions" to validOptions.map { it.toFirestoreMap() },
                    "featured" to featured,
                    "limitedEdition" to limitedEdition,
                    "newArrival" to newArrival,
                    "popular" to popular,
                    "published" to published,
                    "archived" to false,
                    "status" to if (published) VirtualItemStatus.ACTIVE else VirtualItemStatus.INACTIVE,
                    "displayOrder" to displayOrder.coerceIn(0, 100_000),
                    "minVipTier" to minVipTier.coerceIn(0, 10),
                    "purchaseCount" to 0L,
                    "createdByUid" to actorUid,
                    "createdByName" to actorName.take(60),
                    "createdAtMillis" to nowMs,
                    "updatedAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            itemId
        }.await()

        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = "virtual_item_create",
            affectedUserId = "",
            targetResourceId = generatedItemId,
            financialOperation = false,
            previousValue = "none",
            newValue = "id=$generatedItemId, type=${type.code}, published=$published, options=${validOptions.size}",
            summary = "Created custom ${type.label} '$cleanName' ($generatedItemId, $fileFormat)"
        )

        VirtualItem(
            id = generatedItemId,
            itemId = generatedItemId,
            name = cleanName,
            description = description.trim().take(240),
            itemType = type.code,
            category = category.code,
            assetUrl = assetUrl,
            previewUrl = assetUrl,
            fileFormat = fileFormat,
            storagePath = storagePath,
            displayPositions = resolvedPositions,
            scale = scale,
            durationOptions = validOptions,
            featured = featured,
            limitedEdition = limitedEdition,
            newArrival = newArrival,
            popular = popular,
            published = published,
            archived = false,
            displayOrder = displayOrder.coerceIn(0, 100_000),
            status = if (published) VirtualItemStatus.ACTIVE else VirtualItemStatus.INACTIVE,
            minVipTier = minVipTier.coerceIn(0, 10),
            createdByUid = actorUid,
            createdByName = actorName,
            createdAtMillis = nowMs,
            updatedAtMillis = nowMs
        )
    }

    suspend fun updateVirtualItem(
        actorUid: String,
        actorName: String,
        existing: VirtualItem,
        newName: String = existing.name,
        newDescription: String = existing.description,
        newCategory: String = existing.category,
        newScale: Float = existing.scale,
        newDisplayPositions: List<String> = existing.displayPositions,
        newEntryPosition: String = existing.entryPosition,
        newAnimationDurationMs: Int = existing.animationDurationMs,
        newVisibilityDurationMs: Int = existing.visibilityDurationMs,
        newTextEffect: String = existing.textEffect,
        newShowUserId: Boolean = existing.showUserId,
        newShowNickname: Boolean = existing.showNickname,
        newSoundEnabled: Boolean = existing.soundEnabled,
        newDurationOptions: List<VirtualItemDurationOption> = existing.durationOptions,
        newFeatured: Boolean = existing.featured,
        newLimitedEdition: Boolean = existing.limitedEdition,
        newNewArrival: Boolean = existing.newArrival,
        newPopular: Boolean = existing.popular,
        newPublished: Boolean = existing.published,
        newArchived: Boolean = existing.archived,
        newDisplayOrder: Int = existing.displayOrder,
        newMinVipTier: Int = existing.minVipTier,
        replacementImageUri: Uri? = null,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<Unit> = runCatching {
        val validOptions = VirtualStoreEngine.validateDurationOptions(newDurationOptions).getOrThrow()
        var nextUrl = existing.assetUrl
        var nextStoragePath = existing.storagePath
        var nextFormat = existing.fileFormat

        if (replacementImageUri != null) {
            val uploaded = mediaRepo.uploadPickedImage(
                uri = replacementImageUri,
                folder = folderForType(existing.resolvedType()),
                ownerUidOverride = actorUid,
                linkedCollection = VIRTUAL_ITEMS_COL,
                linkedDocId = existing.itemId,
                linkedField = "assetUrl",
                onProgress = onUploadProgress
            ).getOrThrow()
            nextUrl = uploaded.record.downloadUrl
            nextStoragePath = uploaded.record.storagePath
            nextFormat = VirtualStoreEngine.detectFileFormat(uploaded.record.contentType, nextUrl)
        }

        val nowMs = System.currentTimeMillis()
        db.collection(VIRTUAL_ITEMS_COL).document(existing.itemId).update(
            mapOf(
                "name" to newName.trim().take(80).ifBlank { existing.name },
                "description" to newDescription.trim().take(240),
                "category" to newCategory,
                "assetUrl" to nextUrl,
                "previewUrl" to nextUrl,
                "fileFormat" to nextFormat,
                "storagePath" to nextStoragePath.take(240),
                "scale" to newScale.coerceIn(0.8f, 2.0f),
                "displayPositions" to newDisplayPositions.take(16),
                "entryPosition" to newEntryPosition,
                "animationDurationMs" to newAnimationDurationMs.coerceIn(1500, 12000),
                "visibilityDurationMs" to newVisibilityDurationMs.coerceIn(1500, 12000),
                "textEffect" to newTextEffect,
                "showUserId" to newShowUserId,
                "showNickname" to newShowNickname,
                "soundEnabled" to newSoundEnabled,
                "durationOptions" to validOptions.map { it.toFirestoreMap() },
                "featured" to newFeatured,
                "limitedEdition" to newLimitedEdition,
                "newArrival" to newNewArrival,
                "popular" to newPopular,
                "published" to newPublished,
                "archived" to newArchived,
                "status" to when {
                    newArchived -> VirtualItemStatus.REMOVED
                    newPublished -> VirtualItemStatus.ACTIVE
                    else -> VirtualItemStatus.INACTIVE
                },
                "displayOrder" to newDisplayOrder.coerceIn(0, 100_000),
                "minVipTier" to newMinVipTier.coerceIn(0, 10),
                "updatedAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = "virtual_item_update",
            affectedUserId = "",
            targetResourceId = existing.itemId,
            financialOperation = false,
            previousValue = "name=${existing.name}, published=${existing.published}, archived=${existing.archived}, order=${existing.displayOrder}",
            newValue = "name=$newName, published=$newPublished, archived=$newArchived, order=$newDisplayOrder, options=${validOptions.size}",
            summary = "Updated virtual item ${existing.itemId} ('$newName')"
        )
    }

    /**
     * Activates, deactivates, or soft-removes a store item.
     * Removing sets status='removed', published=false, archived=true so it disappears immediately
     * from new purchases while preserving all existing user_virtual_items inventory records.
     */
    suspend fun setVirtualItemStatus(
        actorUid: String,
        actorName: String,
        existing: VirtualItem,
        newStatus: String
    ): Result<Unit> = runCatching {
        val cleanStatus = newStatus.trim().lowercase()
        require(cleanStatus in VirtualItemStatus.validStatuses) { "Invalid item status '$newStatus'." }
        val nextPublished = cleanStatus == VirtualItemStatus.ACTIVE
        val nextArchived = cleanStatus == VirtualItemStatus.REMOVED
        val nowMs = System.currentTimeMillis()
        db.collection(VIRTUAL_ITEMS_COL).document(existing.itemId).update(
            mapOf(
                "status" to cleanStatus,
                "published" to nextPublished,
                "archived" to nextArchived,
                "updatedAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = "virtual_item_status_$cleanStatus",
            affectedUserId = "",
            targetResourceId = existing.itemId,
            financialOperation = false,
            previousValue = "status=${existing.resolvedStatus()}",
            newValue = "status=$cleanStatus, published=$nextPublished, archived=$nextArchived",
            summary = "Set ${existing.name} (${existing.itemId}) status to $cleanStatus"
        )
    }

    /**
     * Atomic Store Purchase:
     * 1. Reads authoritative `virtual_items/{itemId}` inside the transaction (never trusts client price).
     * 2. Validates published, non-archived, active option, and sufficient user coin balance.
     * 3. Atomically deducts `users/{uid}.coinsBalance`, creates `user_virtual_items/{PUR-...}`,
     *    and writes `walletTransactions/{PUR-...}`.
     */
    suspend fun purchaseVirtualItem(
        buyer: UserProfile,
        itemId: String,
        optionId: String
    ): Result<UserVirtualItem> = runCatching {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Please sign in to purchase items.")
        require(uid == buyer.userId) { "Authenticated user mismatch." }

        val purchaseId = VirtualStoreEngine.generateAssignmentId(
            isPurchase = true,
            randomHex = UUID.randomUUID().toString().replace("-", "").take(10)
        )
        val itemRef = db.collection(VIRTUAL_ITEMS_COL).document(itemId)
        val userRef = db.collection("users").document(uid)
        val assignmentRef = db.collection(USER_VIRTUAL_ITEMS_COL).document(purchaseId)
        val ledgerRef = db.collection("users").document(uid).collection("walletTransactions").document(purchaseId)
        val economyLedgerRef = db.collection("coinEconomyLedger").document(purchaseId)
        val nowMs = System.currentTimeMillis()

        val createdItem = db.runTransaction { tx ->
            val itemSnap = tx.get(itemRef)
            val liveItem = parseVirtualItem(itemSnap)
                ?: throw IllegalStateException("Store item $itemId was not found.")
            val userSnap = tx.get(userRef)
            com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                snap = userSnap,
                operation = com.example.data.security.FinancialOperationType.STORE_PURCHASE
            )
            val serverVipTier = (userSnap.getLong("vipTier") ?: 0L).toInt()
            val option = VirtualStoreEngine.resolveAuthoritativePrice(
                item = liveItem,
                optionId = optionId,
                buyerVipTier = serverVipTier
            ).getOrThrow()

            val currentCoins = userSnap.getLong("coinsBalance") ?: 0L
            if (currentCoins < option.priceCoins) {
                throw IllegalStateException("Insufficient coins. Need ${option.priceCoins}, available $currentCoins.")
            }
            val nextCoins = currentCoins - option.priceCoins
            val expiresAt = VirtualStoreEngine.computeExpirationMillis(nowMs, option.durationDays)

            tx.update(
                userRef,
                mapOf(
                    "coinsBalance" to nextCoins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                assignmentRef,
                mapOf(
                    "assignmentId" to purchaseId,
                    "userId" to uid,
                    "userLalaId" to buyer.lalaId.take(24),
                    "userName" to buyer.displayName.take(60),
                    "itemId" to liveItem.itemId,
                    "itemName" to liveItem.name.take(80),
                    "itemType" to liveItem.itemType,
                    "category" to liveItem.category,
                    "assetUrl" to liveItem.assetUrl,
                    "previewUrl" to liveItem.resolvedPreviewUrl(),
                    "fileFormat" to liveItem.fileFormat,
                    "scale" to liveItem.scale,
                    "entryPosition" to liveItem.entryPosition,
                    "animationDurationMs" to liveItem.animationDurationMs,
                    "visibilityDurationMs" to liveItem.visibilityDurationMs,
                    "textEffect" to liveItem.textEffect,
                    "showUserId" to liveItem.showUserId,
                    "showNickname" to liveItem.showNickname,
                    "soundEnabled" to liveItem.soundEnabled,
                    "minVipTier" to liveItem.minVipTier.coerceIn(0, 10),
                    "source" to "store_purchase",
                    "durationLabel" to option.label.take(40),
                    "durationDays" to option.durationDays,
                    "coinsPaid" to option.priceCoins,
                    "permanent" to option.isPermanent,
                    "active" to true,
                    "equipped" to false,
                    "revoked" to false,
                    "assignedByUid" to uid,
                    "assignedByName" to "Virtual Store",
                    "assignedAtMillis" to nowMs,
                    "expiresAtMillis" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                ledgerRef,
                mapOf(
                    "userId" to uid,
                    "type" to "store_purchase",
                    "direction" to "expense",
                    "title" to "Store: ${liveItem.name} (${option.label})".take(120),
                    "accountType" to "Coins account",
                    "targetId" to liveItem.itemId,
                    "amount" to option.priceCoins,
                    "balanceAfter" to nextCoins,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                economyLedgerRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = purchaseId,
                    senderUid = uid,
                    senderName = buyer.displayName,
                    receiverUid = "platform_store",
                    receiverName = "Lala Virtual Store",
                    transactionType = "store_purchase",
                    coinAmount = option.priceCoins,
                    platformShareCoins = option.priceCoins,
                    previousBalance = currentCoins,
                    newBalance = nextCoins,
                    currency = "COINS",
                    status = "completed",
                    note = "Purchased ${liveItem.name} (${option.label})",
                    createdAtMillis = nowMs,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )

            UserVirtualItem(
                id = purchaseId,
                assignmentId = purchaseId,
                userId = uid,
                userLalaId = buyer.lalaId,
                userName = buyer.displayName,
                itemId = liveItem.itemId,
                itemName = liveItem.name,
                itemType = liveItem.itemType,
                category = liveItem.category,
                assetUrl = liveItem.assetUrl,
                previewUrl = liveItem.resolvedPreviewUrl(),
                fileFormat = liveItem.fileFormat,
                scale = liveItem.scale,
                source = "store_purchase",
                durationLabel = option.label,
                durationDays = option.durationDays,
                coinsPaid = option.priceCoins,
                permanent = option.isPermanent,
                active = true,
                equipped = false,
                revoked = false,
                assignedAtMillis = nowMs,
                expiresAtMillis = expiresAt
            )
        }.await()

        createdItem
    }

    /**
     * CEO Direct Assignment by User ID:
     * Supports Admin Grant (0 coins) OR Paid Assignment (deducts user coins atomically).
     * Creates `user_virtual_items/{ASN-...}`, optionally auto-equips on `users` + `publicProfiles`,
     * sends user notification, and records an immutable `admin_audit_logs` entry.
     */
    suspend fun assignVirtualItemByCeo(
        actorUid: String,
        actorName: String,
        targetUser: UserProfile,
        item: VirtualItem,
        durationLabel: String,
        durationDays: Int,
        isPaidAssignment: Boolean,
        chargeCoins: Long,
        autoEquip: Boolean
    ): Result<String> = runCatching {
        val cleanCoins = if (isPaidAssignment) chargeCoins.coerceAtLeast(1L) else 0L
        val assignmentId = VirtualStoreEngine.generateAssignmentId(
            isPurchase = false,
            randomHex = UUID.randomUUID().toString().replace("-", "").take(10)
        )
        val nowMs = System.currentTimeMillis()
        val expiresAt = VirtualStoreEngine.computeExpirationMillis(nowMs, durationDays)
        val permanent = durationDays == 0

        val userRef = db.collection("users").document(targetUser.userId)
        val pubRef = db.collection("publicProfiles").document(targetUser.userId)
        val assignRef = db.collection(USER_VIRTUAL_ITEMS_COL).document(assignmentId)
        val ledgerRef = db.collection("users").document(targetUser.userId)
            .collection("walletTransactions").document(assignmentId)

        var prevCoinsAudit = targetUser.coinsBalance
        var nextCoinsAudit = targetUser.coinsBalance

        db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)
            val currentCoins = userSnap.getLong("coinsBalance") ?: 0L
            prevCoinsAudit = currentCoins

            val userUpdates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val pubUpdates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isPaidAssignment) {
                if (currentCoins < cleanCoins) {
                    throw IllegalStateException("Target user has insufficient coins ($currentCoins < $cleanCoins).")
                }
                nextCoinsAudit = currentCoins - cleanCoins
                userUpdates["coinsBalance"] = nextCoinsAudit
            } else {
                nextCoinsAudit = currentCoins
            }

            if (autoEquip) {
                applyEquipFields(item.resolvedType(), item.itemId, item.assetUrl, item.scale, userUpdates, pubUpdates)
            }

            tx.set(
                assignRef,
                mapOf(
                    "assignmentId" to assignmentId,
                    "userId" to targetUser.userId,
                    "userLalaId" to targetUser.lalaId.take(24),
                    "userName" to targetUser.displayName.take(60),
                    "itemId" to item.itemId,
                    "itemName" to item.name.take(80),
                    "itemType" to item.itemType,
                    "category" to item.category,
                    "assetUrl" to item.assetUrl,
                    "previewUrl" to item.resolvedPreviewUrl(),
                    "fileFormat" to item.fileFormat,
                    "scale" to item.scale,
                    "entryPosition" to item.entryPosition,
                    "animationDurationMs" to item.animationDurationMs,
                    "visibilityDurationMs" to item.visibilityDurationMs,
                    "textEffect" to item.textEffect,
                    "showUserId" to item.showUserId,
                    "showNickname" to item.showNickname,
                    "soundEnabled" to item.soundEnabled,
                    "source" to if (isPaidAssignment) "admin_paid" else "admin_grant",
                    "durationLabel" to durationLabel.take(40),
                    "durationDays" to durationDays.coerceAtLeast(0),
                    "coinsPaid" to cleanCoins,
                    "permanent" to permanent,
                    "active" to true,
                    "equipped" to autoEquip,
                    "revoked" to false,
                    "assignedByUid" to actorUid,
                    "assignedByName" to actorName.take(60),
                    "assignedAtMillis" to nowMs,
                    "expiresAtMillis" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (userSnap.exists() && userUpdates.size > 1) {
                tx.update(userRef, userUpdates)
            }
            if (pubSnap.exists() && pubUpdates.size > 1) {
                tx.update(pubRef, pubUpdates)
            }
            if (isPaidAssignment) {
                tx.set(
                    ledgerRef,
                    mapOf(
                        "userId" to targetUser.userId,
                        "type" to "store_purchase",
                        "direction" to "expense",
                        "title" to "Admin Assigned: ${item.name} ($durationLabel)".take(120),
                        "accountType" to "Coins account",
                        "targetId" to item.itemId,
                        "amount" to cleanCoins,
                        "balanceAfter" to nextCoinsAudit,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            null
        }.await()

        // Notify user
        runCatching {
            db.collection("users").document(targetUser.userId)
                .collection("notifications").document("ntf_$assignmentId")
                .set(
                    mapOf(
                        "userId" to targetUser.userId,
                        "category" to "system_message",
                        "title" to "New Virtual Item Assigned!",
                        "body" to "${item.name} (${item.itemId}) • $durationLabel has been added to your My Collection.",
                        "verifiedOfficial" to true,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }

        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = if (isPaidAssignment) "virtual_item_assign_paid" else "virtual_item_assign_grant",
            affectedUserId = targetUser.userId,
            targetResourceId = assignmentId,
            financialOperation = isPaidAssignment,
            previousValue = "userCoins=$prevCoinsAudit",
            newValue = "item=${item.itemId}, duration=$durationLabel, coinsPaid=$cleanCoins, userCoins=$nextCoinsAudit",
            previousNumericValue = if (isPaidAssignment) prevCoinsAudit else null,
            newNumericValue = if (isPaidAssignment) nextCoinsAudit else null,
            deltaAmount = if (isPaidAssignment) -cleanCoins else null,
            currency = if (isPaidAssignment) "COINS" else null,
            receiptRef = assignmentId,
            summary = "Assigned ${item.name} (${item.itemId}) to ${targetUser.displayName} (ID ${targetUser.lalaId}) for $durationLabel"
        )
        assignmentId
    }

    suspend fun extendUserVirtualItem(
        actorUid: String,
        actorName: String,
        existing: UserVirtualItem,
        addDays: Int // 0 = upgrade to Permanent
    ): Result<Unit> = runCatching {
        val nowMs = System.currentTimeMillis()
        val nextExpires = VirtualStoreEngine.computeExtendedExpirationMillis(existing.expiresAtMillis, nowMs, addDays)
        val nextPermanent = addDays == 0 || existing.permanent
        val nextLabel = if (nextPermanent) "Permanent" else "+${addDays}d Extended"

        db.collection(USER_VIRTUAL_ITEMS_COL).document(existing.assignmentId).update(
            mapOf(
                "durationLabel" to nextLabel,
                "durationDays" to if (nextPermanent) 0 else (existing.durationDays + addDays),
                "permanent" to nextPermanent,
                "active" to true,
                "revoked" to false,
                "expiresAtMillis" to if (nextPermanent) 0L else nextExpires,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = "virtual_item_extend",
            affectedUserId = existing.userId,
            targetResourceId = existing.assignmentId,
            financialOperation = false,
            previousValue = "expiresAt=${existing.expiresAtMillis}, permanent=${existing.permanent}",
            newValue = "expiresAt=$nextExpires, permanent=$nextPermanent",
            summary = "Extended ${existing.itemName} (${existing.assignmentId}) for ${existing.userName} ($nextLabel)"
        )
    }

    suspend fun revokeUserVirtualItem(
        actorUid: String,
        actorName: String,
        existing: UserVirtualItem,
        reason: String
    ): Result<Unit> = runCatching {
        val assignRef = db.collection(USER_VIRTUAL_ITEMS_COL).document(existing.assignmentId)
        val userRef = db.collection("users").document(existing.userId)
        val pubRef = db.collection("publicProfiles").document(existing.userId)

        db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)

            tx.update(
                assignRef,
                mapOf(
                    "active" to false,
                    "equipped" to false,
                    "revoked" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existing.equipped && userSnap.exists()) {
                val uMap = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                val pMap = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                clearEquipFields(existing.resolvedType(), uMap, pMap)
                tx.update(userRef, uMap)
                if (pubSnap.exists()) tx.update(pubRef, pMap)
            }
            null
        }.await()

        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = "virtual_item_revoke",
            affectedUserId = existing.userId,
            targetResourceId = existing.assignmentId,
            financialOperation = false,
            previousValue = "active=${existing.active}, equipped=${existing.equipped}",
            newValue = "active=false, revoked=true, reason=${reason.ifBlank { "CEO revoke" }}",
            summary = "Revoked ${existing.itemName} (${existing.assignmentId}) from ${existing.userName}"
        )
    }

    suspend fun replaceUserVirtualItem(
        actorUid: String,
        actorName: String,
        existing: UserVirtualItem,
        replacement: VirtualItem
    ): Result<Unit> = runCatching {
        val assignRef = db.collection(USER_VIRTUAL_ITEMS_COL).document(existing.assignmentId)
        val userRef = db.collection("users").document(existing.userId)
        val pubRef = db.collection("publicProfiles").document(existing.userId)

        db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)

            tx.update(
                assignRef,
                mapOf(
                    "itemId" to replacement.itemId,
                    "itemName" to replacement.name.take(80),
                    "itemType" to replacement.itemType,
                    "category" to replacement.category,
                    "assetUrl" to replacement.assetUrl,
                    "previewUrl" to replacement.resolvedPreviewUrl(),
                    "fileFormat" to replacement.fileFormat,
                    "scale" to replacement.scale,
                    "replacedByItemId" to replacement.itemId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existing.equipped && userSnap.exists()) {
                val uMap = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                val pMap = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                applyEquipFields(replacement.resolvedType(), replacement.itemId, replacement.assetUrl, replacement.scale, uMap, pMap)
                tx.update(userRef, uMap)
                if (pubSnap.exists()) tx.update(pubRef, pMap)
            }
            null
        }.await()

        writeAdminAuditLog(
            actorUid = actorUid,
            actorName = actorName,
            actionType = "virtual_item_replace",
            affectedUserId = existing.userId,
            targetResourceId = existing.assignmentId,
            financialOperation = false,
            previousValue = "itemId=${existing.itemId}",
            newValue = "itemId=${replacement.itemId}",
            summary = "Replaced ${existing.itemId} with ${replacement.itemId} for ${existing.userName}"
        )
    }

    /**
     * User Activate / Deactivate in My Collection.
     * Strictly verifies ownership, active status, non-revoked, and non-expiration before equipping.
     */
    suspend fun setItemEquipped(
        item: UserVirtualItem,
        equip: Boolean,
        allMyItems: List<UserVirtualItem>
    ): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")
        require(item.userId == uid) { "You can only equip items in your own collection." }
        if (equip) {
            require(VirtualStoreEngine.isItemUsable(item)) {
                "This item has expired or been revoked and cannot be activated."
            }
        }

        val userRef = db.collection("users").document(uid)
        val pubRef = db.collection("publicProfiles").document(uid)
        val sameTypeOtherEquipped = allMyItems.filter {
            it.assignmentId != item.assignmentId && it.itemType == item.itemType && it.equipped
        }

        db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)
            if (equip) {
                val serverVipTier = (userSnap.getLong("vipTier") ?: 0L).toInt()
                VirtualStoreEngine.canUserEquipItem(item, serverVipTier).getOrThrow()
            }

            for (other in sameTypeOtherEquipped) {
                tx.update(
                    db.collection(USER_VIRTUAL_ITEMS_COL).document(other.assignmentId),
                    mapOf("equipped" to false, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            tx.update(
                db.collection(USER_VIRTUAL_ITEMS_COL).document(item.assignmentId),
                mapOf("equipped" to equip, "updatedAt" to FieldValue.serverTimestamp())
            )

            val uMap = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            val pMap = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (equip) {
                applyEquipFields(item.resolvedType(), item.itemId, item.assetUrl, item.scale, uMap, pMap)
            } else {
                clearEquipFields(item.resolvedType(), uMap, pMap)
            }

            if (userSnap.exists()) tx.update(userRef, uMap)
            if (pubSnap.exists()) tx.update(pubRef, pMap)
            null
        }.await()
    }

    private fun applyEquipFields(
        type: VirtualItemType,
        itemId: String,
        assetUrl: String,
        scale: Float,
        userUpdates: MutableMap<String, Any>,
        pubUpdates: MutableMap<String, Any>
    ) {
        when (type) {
            VirtualItemType.PROFILE_FRAME -> {
                userUpdates["equippedFrameId"] = itemId
                userUpdates["equippedFrameUrl"] = assetUrl
                userUpdates["equippedFrameScale"] = scale
                pubUpdates["equippedFrameId"] = itemId
                pubUpdates["equippedFrameUrl"] = assetUrl
                pubUpdates["equippedFrameScale"] = scale
            }
            VirtualItemType.ID_FRAME -> {
                userUpdates["equippedIdFrameId"] = itemId
                userUpdates["equippedIdFrameUrl"] = assetUrl
                userUpdates["equippedIdFrameScale"] = scale
                pubUpdates["equippedIdFrameId"] = itemId
                pubUpdates["equippedIdFrameUrl"] = assetUrl
                pubUpdates["equippedIdFrameScale"] = scale
            }
            VirtualItemType.LIVE_FRAME -> {
                userUpdates["equippedLiveFrameId"] = itemId
                userUpdates["equippedLiveFrameUrl"] = assetUrl
                pubUpdates["equippedLiveFrameId"] = itemId
                pubUpdates["equippedLiveFrameUrl"] = assetUrl
            }
            VirtualItemType.ENTRY_ANIMATION -> {
                userUpdates["equippedEntryEffectId"] = itemId
                userUpdates["equippedEntryEffectUrl"] = assetUrl
                pubUpdates["equippedEntryEffectId"] = itemId
                pubUpdates["equippedEntryEffectUrl"] = assetUrl
            }
            VirtualItemType.NAME_DECORATION -> {
                userUpdates["equippedNameDecorationId"] = itemId
                userUpdates["equippedNameDecorationUrl"] = assetUrl
                pubUpdates["equippedNameDecorationId"] = itemId
                pubUpdates["equippedNameDecorationUrl"] = assetUrl
            }
            VirtualItemType.BADGE -> {
                userUpdates["equippedBadgeId"] = itemId
                userUpdates["equippedBadgeUrl"] = assetUrl
                pubUpdates["equippedBadgeId"] = itemId
                pubUpdates["equippedBadgeUrl"] = assetUrl
            }
            VirtualItemType.CHAT_BUBBLE -> {
                userUpdates["equippedChatBubbleId"] = itemId
                userUpdates["equippedChatBubbleUrl"] = assetUrl
                pubUpdates["equippedChatBubbleId"] = itemId
                pubUpdates["equippedChatBubbleUrl"] = assetUrl
            }
            VirtualItemType.ROOM_DECORATION -> {
                userUpdates["equippedRoomDecorationId"] = itemId
                userUpdates["equippedRoomDecorationUrl"] = assetUrl
                pubUpdates["equippedRoomDecorationId"] = itemId
                pubUpdates["equippedRoomDecorationUrl"] = assetUrl
            }
            VirtualItemType.EFFECT -> {
                userUpdates["equippedSpecialEffectId"] = itemId
                userUpdates["equippedSpecialEffectUrl"] = assetUrl
                pubUpdates["equippedSpecialEffectId"] = itemId
                pubUpdates["equippedSpecialEffectUrl"] = assetUrl
            }
            VirtualItemType.VIP_DECORATION -> {
                userUpdates["equippedVipDecorationId"] = itemId
                userUpdates["equippedVipDecorationUrl"] = assetUrl
                pubUpdates["equippedVipDecorationId"] = itemId
                pubUpdates["equippedVipDecorationUrl"] = assetUrl
            }
            else -> Unit
        }
    }

    private fun clearEquipFields(
        type: VirtualItemType,
        userUpdates: MutableMap<String, Any>,
        pubUpdates: MutableMap<String, Any>
    ) {
        when (type) {
            VirtualItemType.PROFILE_FRAME -> {
                userUpdates["equippedFrameId"] = ""
                userUpdates["equippedFrameUrl"] = ""
                pubUpdates["equippedFrameId"] = ""
                pubUpdates["equippedFrameUrl"] = ""
            }
            VirtualItemType.ID_FRAME -> {
                userUpdates["equippedIdFrameId"] = ""
                userUpdates["equippedIdFrameUrl"] = ""
                pubUpdates["equippedIdFrameId"] = ""
                pubUpdates["equippedIdFrameUrl"] = ""
            }
            VirtualItemType.LIVE_FRAME -> {
                userUpdates["equippedLiveFrameId"] = ""
                userUpdates["equippedLiveFrameUrl"] = ""
                pubUpdates["equippedLiveFrameId"] = ""
                pubUpdates["equippedLiveFrameUrl"] = ""
            }
            VirtualItemType.ENTRY_ANIMATION -> {
                userUpdates["equippedEntryEffectId"] = ""
                userUpdates["equippedEntryEffectUrl"] = ""
                pubUpdates["equippedEntryEffectId"] = ""
                pubUpdates["equippedEntryEffectUrl"] = ""
            }
            VirtualItemType.NAME_DECORATION -> {
                userUpdates["equippedNameDecorationId"] = ""
                userUpdates["equippedNameDecorationUrl"] = ""
                pubUpdates["equippedNameDecorationId"] = ""
                pubUpdates["equippedNameDecorationUrl"] = ""
            }
            VirtualItemType.BADGE -> {
                userUpdates["equippedBadgeId"] = ""
                userUpdates["equippedBadgeUrl"] = ""
                pubUpdates["equippedBadgeId"] = ""
                pubUpdates["equippedBadgeUrl"] = ""
            }
            VirtualItemType.CHAT_BUBBLE -> {
                userUpdates["equippedChatBubbleId"] = ""
                userUpdates["equippedChatBubbleUrl"] = ""
                pubUpdates["equippedChatBubbleId"] = ""
                pubUpdates["equippedChatBubbleUrl"] = ""
            }
            VirtualItemType.ROOM_DECORATION -> {
                userUpdates["equippedRoomDecorationId"] = ""
                userUpdates["equippedRoomDecorationUrl"] = ""
                pubUpdates["equippedRoomDecorationId"] = ""
                pubUpdates["equippedRoomDecorationUrl"] = ""
            }
            VirtualItemType.EFFECT -> {
                userUpdates["equippedSpecialEffectId"] = ""
                userUpdates["equippedSpecialEffectUrl"] = ""
                pubUpdates["equippedSpecialEffectId"] = ""
                pubUpdates["equippedSpecialEffectUrl"] = ""
            }
            VirtualItemType.VIP_DECORATION -> {
                userUpdates["equippedVipDecorationId"] = ""
                userUpdates["equippedVipDecorationUrl"] = ""
                pubUpdates["equippedVipDecorationId"] = ""
                pubUpdates["equippedVipDecorationUrl"] = ""
            }
            else -> Unit
        }
    }

    private suspend fun writeAdminAuditLog(
        actorUid: String,
        actorName: String,
        actionType: String,
        affectedUserId: String,
        targetResourceId: String,
        financialOperation: Boolean,
        previousValue: String,
        newValue: String,
        summary: String,
        previousNumericValue: Long? = null,
        newNumericValue: Long? = null,
        deltaAmount: Long? = null,
        currency: String? = null,
        receiptRef: String? = null
    ) {
        val logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = mutableMapOf<String, Any>(
            "adminUid" to actorUid,
            "adminName" to actorName.take(60),
            "adminRole" to "ceo",
            "actionType" to actionType.take(64),
            "affectedUserId" to affectedUserId.take(128),
            "targetResourceId" to targetResourceId.take(128),
            "financialOperation" to financialOperation,
            "previousValue" to previousValue.take(400),
            "newValue" to newValue.take(400),
            "summary" to summary.take(400),
            "timestamp" to FieldValue.serverTimestamp(),
            "createdAtMillis" to System.currentTimeMillis()
        )
        previousNumericValue?.let { payload["previousNumericValue"] = it }
        newNumericValue?.let { payload["newNumericValue"] = it }
        deltaAmount?.let { payload["deltaAmount"] = it }
        currency?.let { payload["currency"] = it }
        receiptRef?.let { payload["receiptRef"] = it }
        runCatching {
            db.collection("admin_audit_logs").document(logId).set(payload).await()
        }.onFailure { err ->
            Log.w(TAG, "admin_audit_logs write warning: ${err.message}")
        }
    }

    companion object {
        private const val TAG = "VirtualStoreRepository"
        const val VIRTUAL_ITEMS_COL = "virtual_items"
        const val COUNTERS_COL = "virtual_item_counters"
        const val USER_VIRTUAL_ITEMS_COL = "user_virtual_items"
    }
}

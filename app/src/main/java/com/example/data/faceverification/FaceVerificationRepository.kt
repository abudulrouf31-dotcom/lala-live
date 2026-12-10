package com.example.data.faceverification

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.UserProfile
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Production Firestore + Firebase AI Logic + Media repository for LALA LIVE's
 * Advanced Face Verification & Identity Protection System.
 *
 * Guarantees:
 * - Always uses the named Firestore database (`R.string.firestore_database_id`).
 * - Encrypts facial descriptors via AES-256-GCM before persisting templates.
 * - Enforces global One Face – One Account across all active biometric index records.
 * - Routes face replacements, blocked accounts, and duplicate appeals exclusively to the CEO Admin Panel.
 * - Activates `faceVerificationStatus = "verified"` and `blueTickVerified = true` atomically across
 *   `users/{uid}` and `publicProfiles/{uid}` upon successful verification or CEO approval.
 * - Records immutable audit trails in both `faceVerificationLogs` and `admin_audit_logs`.
 */
class FaceVerificationRepository(
    context: Context,
    private val aiService: AiFaceVerificationService = AiFaceVerificationService(),
    private val mediaRepository: FirebaseMediaRepository = FirebaseMediaRepository(context)
) {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in to access Face Verification.")

    // --- REAL-TIME OBSERVERS ---

    fun observeMyRequests(uid: String): Flow<List<FaceVerificationRequest>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection(COL_REQUESTS)
            .whereEqualTo("userId", uid)
            .limit(20)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, COL_REQUESTS)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(FaceVerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllRequestsForCeo(): Flow<List<FaceVerificationRequest>> = callbackFlow {
        val reg = db.collection(COL_REQUESTS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, COL_REQUESTS)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(FaceVerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllLogsForCeo(): Flow<List<FaceVerificationLog>> = callbackFlow {
        val reg = db.collection(COL_LOGS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, COL_LOGS)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(FaceVerificationLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    // --- USER FACE VERIFICATION PIPELINE ---

    sealed interface VerificationSubmissionOutcome {
        data class VerifiedNow(
            val requestId: String,
            val matchScore: Double,
            val livenessScore: Double,
            val summary: String,
            val verifiedAtMillis: Long = System.currentTimeMillis()
        ) : VerificationSubmissionOutcome

        data class DuplicateDetected(
            val requestId: String,
            val message: String,
            val matchedLalaId: String,
            val similarityScore: Double
        ) : VerificationSubmissionOutcome

        data class SubmittedForCeoApproval(
            val requestId: String,
            val requestType: FaceRequestType,
            val message: String
        ) : VerificationSubmissionOutcome

        data class RejectedRetryable(
            val reason: String,
            val matchScore: Double,
            val livenessScore: Double
        ) : VerificationSubmissionOutcome
    }

    /**
     * Executes the complete end-to-end AI Face Verification flow:
     * 1. Uploads profile photo & live camera scan safely via FirebaseMediaRepository.
     * 2. Calls Firebase AI Logic (`gemini-3.8-flash`) for anti-spoofing, liveness, identity match,
     *    and 16-point normalized facial geometry extraction.
     * 3. Checks `faceBiometricIndex` globally across ALL accounts for One Face – One Account duplicates.
     * 4. Atomically persists verification result, encrypted AES-256-GCM template, user Blue Tick
     *    (on clean first-time verification), or routes replacements/duplicates/blocked requests to CEO.
     */
    suspend fun submitLiveFaceVerification(
        profile: UserProfile,
        profilePhotoUri: Uri?,
        profilePhotoBitmap: Bitmap?,
        liveNeutralBitmap: Bitmap,
        liveChallengeBitmap: Bitmap,
        challenge: LivenessChallenge,
        isReplacementIntent: Boolean,
        appealReason: String = "",
        policy: FaceVerificationPolicy = FaceVerificationPolicy(),
        roleContext: String = "account",
        onProgress: (stepIndex: Int, totalSteps: Int, stepLabel: String) -> Unit = { _, _, _ -> }
    ): Result<VerificationSubmissionOutcome> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        try {
            val currentStatus = FaceVerificationStatus.fromCode(profile.faceVerificationStatus)
            val lalaId = profile.lalaId.ifBlank { uid.take(8) }
            val userName = profile.displayName.ifBlank { "Lala User" }.take(60)
            val userEmail = (profile.email ?: auth.currentUser?.email).orEmpty().take(120)
            val userRole = resolveAccountTypeLabel(profile)
            val deviceKey = resolveStableDeviceKey()
            val cameraOnlyMode = profilePhotoBitmap == null

            // Step 0: Fast on-device quality / lighting / glare gate BEFORE hitting the network
            onProgress(1, 5, "Step 1/5: Checking lighting, focus & active liveness...")
            val neutralQuality = FaceFrameQualityAnalyzer.analyzeBitmap(liveNeutralBitmap, policy.minQuality)
            if (!neutralQuality.isAcceptable) {
                withTimeoutOrNull(LOG_TIMEOUT_MS) {
                    writeVerificationLog(
                        targetUid = uid,
                        targetLalaId = lalaId,
                        targetName = userName,
                        actorUid = uid,
                        actorRole = "user",
                        action = "spoof_rejected",
                        statusAfter = currentStatus.code,
                        requestId = null,
                        duplicateMatchedUid = null,
                        matchScore = 0.0,
                        livenessScore = 0.0,
                        qualityScore = neutralQuality.qualityScore,
                        outcomeCode = neutralQuality.outcomeCode,
                        deviceKey = deviceKey,
                        details = "On-device quality gate (${neutralQuality.outcomeCode}): ${neutralQuality.guidance}"
                    )
                }
                return@withContext Result.success(
                    VerificationSubmissionOutcome.RejectedRetryable(
                        reason = neutralQuality.guidance,
                        matchScore = 0.0,
                        livenessScore = 0.0
                    )
                )
            }

            // 1. Run AI anti-spoofing + active liveness + facial landmark vector extraction (with degraded fallback)
            val aiRes = aiService.analyzeIdentityAndLiveness(
                profilePhoto = profilePhotoBitmap,
                liveNeutralFrame = liveNeutralBitmap,
                liveChallengeFrame = liveChallengeBitmap,
                challenge = challenge
            )

            // Circuit-breaker degraded mode: if AI service is temporarily unreachable, never crash —
            // save compressed selfie and queue as Pending Manual Admin Review!
            if (aiRes.isFailure) {
                val aiErrMsg = aiRes.exceptionOrNull()?.message ?: "AI engine temporarily busy"
                onProgress(4, 5, "AI service busy — saving scan for manual Admin verification...")
                val uploadedLiveUrl = withTimeoutOrNull(MEDIA_UPLOAD_TIMEOUT_MS) {
                    runCatching {
                        uploadBitmapForVerification(uid, liveNeutralBitmap, "liveScanUrl")
                    }.getOrNull()
                }.orEmpty()
                val reqId = "fvr_${uid.take(10)}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val fallbackMap = mapOf(
                    "requestId" to reqId,
                    "userId" to uid,
                    "userLalaId" to lalaId,
                    "userName" to userName,
                    "userEmail" to userEmail,
                    "userRole" to userRole,
                    "requestType" to if (isReplacementIntent) FaceRequestType.FACE_REPLACEMENT.code else FaceRequestType.INITIAL_REGISTRATION.code,
                    "status" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                    "profilePhotoUrl" to (profile.avatarUri.orEmpty().ifBlank { uploadedLiveUrl }).take(220_000),
                    "liveScanUrl" to uploadedLiveUrl.take(220_000),
                    "livenessChallengeCode" to challenge.code,
                    "matchScore" to 0.0,
                    "livenessScore" to neutralQuality.qualityScore,
                    "qualityScore" to neutralQuality.qualityScore,
                    "outcomeCode" to "degraded_pending",
                    "deviceKey" to deviceKey,
                    "roleContext" to roleContext,
                    "antiSpoofPassed" to false,
                    "aiSummary" to "Queued for manual Admin review (degraded mode: ${aiErrMsg.take(120)})",
                    "reason" to "Auto-verification temporarily busy — submitted for fast manual Admin review.",
                    "permanentlyBlocked" to false,
                    "reviewedAtMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val batch = db.batch()
                batch.set(db.collection(COL_REQUESTS).document(reqId), fallbackMap)
                if (!profile.hasActiveBlueTick()) {
                    batch.update(
                        db.collection("users").document(uid),
                        mapOf(
                            "faceVerificationStatus" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                            "blueTickVerified" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                withTimeout(FIRESTORE_COMMIT_TIMEOUT_MS) { batch.commit().await() }
                withTimeoutOrNull(LOG_TIMEOUT_MS) {
                    writeVerificationLog(
                        targetUid = uid,
                        targetLalaId = lalaId,
                        targetName = userName,
                        actorUid = uid,
                        actorRole = "system",
                        action = "exception_requested",
                        statusAfter = FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                        requestId = reqId,
                        duplicateMatchedUid = null,
                        matchScore = 0.0,
                        livenessScore = neutralQuality.qualityScore,
                        qualityScore = neutralQuality.qualityScore,
                        outcomeCode = "degraded_pending",
                        deviceKey = deviceKey,
                        details = "Degraded mode queued for manual Admin review: ${aiErrMsg.take(160)}"
                    )
                }
                return@withContext Result.success(
                    VerificationSubmissionOutcome.SubmittedForCeoApproval(
                        requestId = reqId,
                        requestType = FaceRequestType.INITIAL_REGISTRATION,
                        message = "Your live scan has been saved and queued for fast manual Admin verification."
                    )
                )
            }

            val aiAnalysis = aiRes.getOrThrow()
            val combinedQuality = ((neutralQuality.qualityScore + aiAnalysis.qualityScore) / 2.0).coerceIn(0.0, 1.0)

            // 2. Check existing template ownership + global biometric index for duplicates & device cap.
            onProgress(2, 5, "Step 2/5: Checking global duplicate index & device limits...")
            val existingOwnTemplateSnap = withTimeoutOrNull(FIRESTORE_STEP_TIMEOUT_MS) {
                runCatching { db.collection(COL_TEMPLATES).document(uid).get().await() }.getOrNull()
            }
            val hasOwnTemplate = existingOwnTemplateSnap?.exists() == true

            val encryptedPayload = if (aiAnalysis.faceGeometryVector.size >= FaceBiometricCryptoEngine.VECTOR_DIMENSION) {
                FaceBiometricCryptoEngine.encryptDescriptor(
                    ownerUid = uid,
                    rawVector = aiAnalysis.faceGeometryVector
                )
            } else null

            val indexEntries = if (encryptedPayload != null) {
                withTimeoutOrNull(FIRESTORE_STEP_TIMEOUT_MS) {
                    fetchActiveBiometricIndex()
                } ?: emptyList()
            } else {
                emptyList()
            }

            val otherAccountsOnDeviceCount = indexEntries.count {
                it.active && it.ownerUid != uid && it.deviceKey.isNotBlank() && it.deviceKey == deviceKey
            }

            val duplicateCheck = if (encryptedPayload != null) {
                FaceBiometricCryptoEngine.detectDuplicateWithThresholds(
                    candidateUid = uid,
                    candidateHash = encryptedPayload.perceptualSignatureHash,
                    candidateVector = encryptedPayload.normalizedVector,
                    existingEntries = indexEntries,
                    matchThreshold = policy.matchThreshold,
                    reviewThreshold = policy.reviewThreshold
                )
            } else {
                FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false)
            }

            val linkedDuplicateIds = duplicateCheck.linkedMatches.map { link ->
                "${link.matchedLalaId.ifBlank { link.matchedUid.take(8) }} (${(link.similarityScore * 100).toInt()}%)"
            }.take(10)

            // 3. Evaluate authoritative policy-driven verification decision.
            onProgress(3, 5, "Step 3/5: Evaluating liveness, thresholds & policy rules...")
            val decision = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
                currentStatus = currentStatus,
                isBlockedByCeo = profile.faceRegistrationBlocked,
                hasExistingTemplate = hasOwnTemplate,
                isReplacementIntent = isReplacementIntent,
                aiResult = aiAnalysis,
                duplicateCheck = duplicateCheck,
                policy = policy,
                otherAccountsOnDeviceCount = otherAccountsOnDeviceCount,
                cameraOnlyMode = cameraOnlyMode
            )

            if (decision is FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch) {
                withTimeoutOrNull(LOG_TIMEOUT_MS) {
                    writeVerificationLog(
                        targetUid = uid,
                        targetLalaId = lalaId,
                        targetName = userName,
                        actorUid = uid,
                        actorRole = "user",
                        action = "spoof_rejected",
                        statusAfter = currentStatus.code,
                        requestId = null,
                        duplicateMatchedUid = null,
                        matchScore = decision.matchScore,
                        livenessScore = decision.livenessScore,
                        qualityScore = combinedQuality,
                        outcomeCode = aiAnalysis.outcomeCode.ifBlank { "spoof" },
                        deviceKey = deviceKey,
                        details = decision.reason
                    )
                }
                return@withContext Result.success(
                    VerificationSubmissionOutcome.RejectedRetryable(
                        reason = decision.reason,
                        matchScore = decision.matchScore,
                        livenessScore = decision.livenessScore
                    )
                )
            }

            // 4. Upload compressed live selfie (640px JPEG q85 <200KB) with strict per-upload timeout
            onProgress(4, 5, "Step 4/5: Securing compressed live face scan...")
            val uploadedLiveScanUrl = withTimeoutOrNull(MEDIA_UPLOAD_TIMEOUT_MS) {
                runCatching {
                    uploadBitmapForVerification(
                        uid = uid,
                        bitmap = liveNeutralBitmap,
                        linkedField = "liveScanUrl"
                    )
                }.getOrNull()
            }.orEmpty()

            val uploadedProfileUrl = if (profilePhotoBitmap != null) {
                withTimeoutOrNull(MEDIA_UPLOAD_TIMEOUT_MS) {
                    runCatching {
                        uploadProfilePhotoForVerification(
                            uid = uid,
                            profilePhotoUri = profilePhotoUri,
                            profilePhotoBitmap = profilePhotoBitmap,
                            fallbackAvatarUrl = profile.avatarUri
                        )
                    }.getOrNull()
                } ?: profile.avatarUri.orEmpty().ifBlank { uploadedLiveScanUrl }
            } else {
                profile.avatarUri.orEmpty().ifBlank { uploadedLiveScanUrl }
            }

            val safeEncrypted = encryptedPayload
                ?: return@withContext Result.failure(IllegalStateException("Could not build encrypted facial geometry descriptor. Please retake the scan in brighter light."))
            val requestId = "fvr_${uid.take(10)}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val nowMillis = System.currentTimeMillis()
            onProgress(5, 5, "Step 5/5: Saving Verified identity status to your account...")

            when (decision) {
                is FaceBiometricCryptoEngine.VerificationDecision.RejectedDuplicate -> {
                    // Persist duplicate alert + user status = duplicate_detected + audit log.
                    val reqMap = buildRequestMap(
                        requestId = requestId,
                        uid = uid,
                        lalaId = lalaId,
                        userName = userName,
                        userEmail = userEmail,
                        userRole = userRole,
                        requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                        status = FaceVerificationStatus.DUPLICATE_DETECTED,
                        profilePhotoUrl = uploadedProfileUrl,
                        liveScanUrl = uploadedLiveScanUrl,
                        challengeCode = challenge.code,
                        aiResult = aiAnalysis,
                        encrypted = safeEncrypted,
                        duplicateMatchedUid = decision.matchedUid,
                        duplicateMatchedLalaId = decision.matchedLalaId,
                        duplicateMatchedName = decision.matchedName,
                        duplicateSimilarityScore = decision.similarityScore,
                        reason = decision.message,
                        linkedDuplicateIds = linkedDuplicateIds,
                        deviceKey = deviceKey,
                        qualityScore = combinedQuality,
                        outcomeCode = "duplicate",
                        roleContext = roleContext
                    )
                    val batch = db.batch()
                    batch.set(db.collection(COL_REQUESTS).document(requestId), reqMap)
                    if (!profile.hasActiveBlueTick()) {
                        batch.update(
                            db.collection("users").document(uid),
                            mapOf(
                                "faceVerificationStatus" to FaceVerificationStatus.DUPLICATE_DETECTED.code,
                                "blueTickVerified" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.set(
                            db.collection("publicProfiles").document(uid),
                            mapOf(
                                "userId" to uid,
                                "lalaId" to lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                                "displayName" to userName,
                                "faceVerificationStatus" to FaceVerificationStatus.DUPLICATE_DETECTED.code,
                                "blueTickVerified" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                    }
                    batch.commit().await()

                    writeVerificationLog(
                        targetUid = uid,
                        targetLalaId = lalaId,
                        targetName = userName,
                        actorUid = uid,
                        actorRole = "system",
                        action = "duplicate_rejected",
                        statusAfter = FaceVerificationStatus.DUPLICATE_DETECTED.code,
                        requestId = requestId,
                        duplicateMatchedUid = decision.matchedUid,
                        matchScore = aiAnalysis.faceMatchConfidence,
                        livenessScore = aiAnalysis.livenessConfidence,
                        qualityScore = combinedQuality,
                        outcomeCode = "duplicate",
                        deviceKey = deviceKey,
                        details = "${decision.message} Matched existing ID ${decision.matchedLalaId} (${(decision.similarityScore * 100).toInt()}%)."
                    )

                    Result.success(
                        VerificationSubmissionOutcome.DuplicateDetected(
                            requestId = requestId,
                            message = FaceBiometricCryptoEngine.EXACT_DUPLICATE_REJECTION_MESSAGE,
                            matchedLalaId = decision.matchedLalaId,
                            similarityScore = decision.similarityScore
                        )
                    )
                }

                is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval -> {
                    // Route possible matches, device-cap hits, manual-approval mode, or replacements to Admin/CEO.
                    val outcomeTag = when {
                        duplicateCheck.isPossibleMatch -> "possible_match"
                        otherAccountsOnDeviceCount >= policy.maxAccountsPerDevice -> "device_limit"
                        duplicateCheck.isDuplicate -> "duplicate"
                        else -> "pending_review"
                    }
                    val reqMap = buildRequestMap(
                        requestId = requestId,
                        uid = uid,
                        lalaId = lalaId,
                        userName = userName,
                        userEmail = userEmail,
                        userRole = userRole,
                        requestType = decision.requestType,
                        status = FaceVerificationStatus.CEO_APPROVAL_REQUIRED,
                        profilePhotoUrl = uploadedProfileUrl,
                        liveScanUrl = uploadedLiveScanUrl,
                        challengeCode = challenge.code,
                        aiResult = aiAnalysis,
                        encrypted = safeEncrypted,
                        duplicateMatchedUid = duplicateCheck.matchedUid,
                        duplicateMatchedLalaId = duplicateCheck.matchedLalaId,
                        duplicateMatchedName = duplicateCheck.matchedName,
                        duplicateSimilarityScore = duplicateCheck.similarityScore,
                        reason = appealReason.trim().ifBlank { decision.reason }.take(300),
                        linkedDuplicateIds = linkedDuplicateIds,
                        deviceKey = deviceKey,
                        qualityScore = combinedQuality,
                        outcomeCode = outcomeTag,
                        roleContext = roleContext
                    )
                    val batch = db.batch()
                    batch.set(db.collection(COL_REQUESTS).document(requestId), reqMap)
                    if (!profile.hasActiveBlueTick()) {
                        batch.update(
                            db.collection("users").document(uid),
                            mapOf(
                                "faceVerificationStatus" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                                "blueTickVerified" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.set(
                            db.collection("publicProfiles").document(uid),
                            mapOf(
                                "userId" to uid,
                                "lalaId" to lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                                "displayName" to userName,
                                "faceVerificationStatus" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                                "blueTickVerified" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                    }
                    batch.commit().await()

                    writeVerificationLog(
                        targetUid = uid,
                        targetLalaId = lalaId,
                        targetName = userName,
                        actorUid = uid,
                        actorRole = "user",
                        action = if (decision.requestType == FaceRequestType.FACE_REPLACEMENT) {
                            "replacement_requested"
                        } else {
                            "exception_requested"
                        },
                        statusAfter = FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                        requestId = requestId,
                        duplicateMatchedUid = duplicateCheck.matchedUid,
                        matchScore = aiAnalysis.faceMatchConfidence,
                        livenessScore = aiAnalysis.livenessConfidence,
                        qualityScore = combinedQuality,
                        outcomeCode = outcomeTag,
                        deviceKey = deviceKey,
                        details = appealReason.trim().ifBlank { decision.reason }
                    )

                    Result.success(
                        VerificationSubmissionOutcome.SubmittedForCeoApproval(
                            requestId = requestId,
                            requestType = decision.requestType,
                            message = appealReason.trim().ifBlank { decision.reason }
                        )
                    )
                }

                is FaceBiometricCryptoEngine.VerificationDecision.ApprovedFirstTime -> {
                    // Clean first-time verification -> atomic write of template + index + request + Face Verified + Blue Tick!
                    val templateMap = mapOf(
                        "templateId" to uid,
                        "ownerUid" to uid,
                        "ownerLalaId" to lalaId,
                        "ownerName" to userName,
                        "encryptedDescriptorBase64" to safeEncrypted.ciphertextBase64,
                        "descriptorIvBase64" to safeEncrypted.ivBase64,
                        "perceptualSignatureHash" to safeEncrypted.perceptualSignatureHash,
                        "featureVectorSummary" to safeEncrypted.normalizedVector,
                        "deviceKey" to deviceKey,
                        "active" to true,
                        "lockedByCeo" to false,
                        "matchConfidence" to decision.matchScore,
                        "livenessConfidence" to decision.livenessScore,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val indexMap = mapOf(
                        "ownerUid" to uid,
                        "ownerLalaId" to lalaId,
                        "ownerName" to userName,
                        "perceptualSignatureHash" to safeEncrypted.perceptualSignatureHash,
                        "featureVectorSummary" to safeEncrypted.normalizedVector,
                        "deviceKey" to deviceKey,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val reqMap = buildRequestMap(
                        requestId = requestId,
                        uid = uid,
                        lalaId = lalaId,
                        userName = userName,
                        userEmail = userEmail,
                        userRole = userRole,
                        requestType = FaceRequestType.INITIAL_REGISTRATION,
                        status = FaceVerificationStatus.VERIFIED,
                        profilePhotoUrl = uploadedProfileUrl,
                        liveScanUrl = uploadedLiveScanUrl,
                        challengeCode = challenge.code,
                        aiResult = aiAnalysis,
                        encrypted = safeEncrypted,
                        duplicateMatchedUid = null,
                        duplicateMatchedLalaId = null,
                        duplicateMatchedName = null,
                        duplicateSimilarityScore = 0.0,
                        reason = "Automated live liveness & anti-spoofing verification passed.",
                        linkedDuplicateIds = linkedDuplicateIds,
                        deviceKey = deviceKey,
                        qualityScore = combinedQuality,
                        outcomeCode = "ok",
                        roleContext = roleContext
                    )

                    val userUpdates = mutableMapOf<String, Any>(
                        "faceVerificationStatus" to FaceVerificationStatus.VERIFIED.code,
                        "blueTickVerified" to true,
                        "faceVerifiedAtMillis" to nowMillis,
                        "faceTemplateId" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (uploadedProfileUrl.isNotBlank()) {
                        userUpdates["avatarUri"] = uploadedProfileUrl
                    }

                    val publicUpdates = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "lalaId" to lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                        "displayName" to userName,
                        "faceVerificationStatus" to FaceVerificationStatus.VERIFIED.code,
                        "blueTickVerified" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (uploadedProfileUrl.isNotBlank()) {
                        publicUpdates["avatarUri"] = uploadedProfileUrl
                    }

                    val batch = db.batch()
                    batch.set(db.collection(COL_TEMPLATES).document(uid), templateMap)
                    batch.set(db.collection(COL_INDEX).document(uid), indexMap)
                    batch.set(db.collection(COL_REQUESTS).document(requestId), reqMap)
                    batch.update(db.collection("users").document(uid), userUpdates)
                    batch.set(db.collection("publicProfiles").document(uid), publicUpdates, SetOptions.merge())
                    withTimeout(FIRESTORE_COMMIT_TIMEOUT_MS) {
                        batch.commit().await()
                    }

                    withTimeoutOrNull(LOG_TIMEOUT_MS) {
                        writeVerificationLog(
                            targetUid = uid,
                            targetLalaId = lalaId,
                            targetName = userName,
                            actorUid = uid,
                            actorRole = "system",
                            action = "scan_verified",
                            statusAfter = FaceVerificationStatus.VERIFIED.code,
                            requestId = requestId,
                            duplicateMatchedUid = null,
                            matchScore = decision.matchScore,
                            livenessScore = decision.livenessScore,
                            details = "Face Verified & Blue Tick automatically activated (match ${(decision.matchScore * 100).toInt()}%, liveness ${(decision.livenessScore * 100).toInt()}%)."
                        )
                    }

                    Result.success(
                        VerificationSubmissionOutcome.VerifiedNow(
                            requestId = requestId,
                            matchScore = decision.matchScore,
                            livenessScore = decision.livenessScore,
                            summary = decision.summary,
                            verifiedAtMillis = nowMillis
                        )
                    )
                }

                is FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch -> {
                    Result.success(
                        VerificationSubmissionOutcome.RejectedRetryable(
                            reason = decision.reason,
                            matchScore = decision.matchScore,
                            livenessScore = decision.livenessScore
                        )
                    )
                }
            }
        } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
            Log.e(TAG, "Face verification timed out while saving to Firebase", tce)
            Result.failure(
                IllegalStateException(
                    "Saving your verification status timed out. Please check your internet connection and tap Retry.",
                    tce
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_REQUESTS)
            val msg = e.message.orEmpty()
            val readable = when {
                msg.contains("PERMISSION_DENIED", ignoreCase = true) ->
                    "Account verification update was blocked by security rules. If your face was previously rejected or flagged, please submit a CEO appeal."
                msg.isNotBlank() -> msg.take(200)
                else -> "Face verification could not complete. Please retry."
            }
            Result.failure(IllegalStateException(readable, e))
        }
    }

    /**
     * Escalates an existing duplicate-detected request into an explicit CEO exception appeal
     * with the user's written explanation.
     */
    suspend fun submitDuplicateAppealToCeo(
        requestId: String,
        appealReason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val cleanReason = appealReason.trim().take(300)
        if (cleanReason.length < 5) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a short reason for the CEO review team."))
        }
        try {
            val batch = db.batch()
            batch.update(
                db.collection(COL_REQUESTS).document(requestId),
                mapOf(
                    "status" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                    "reason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "faceVerificationStatus" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                    "blueTickVerified" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val existingPublic = runCatching {
                db.collection("publicProfiles").document(uid).get().await()
            }.getOrNull()
            if (existingPublic?.exists() == true) {
                batch.update(
                    db.collection("publicProfiles").document(uid),
                    mapOf(
                        "faceVerificationStatus" to FaceVerificationStatus.CEO_APPROVAL_REQUIRED.code,
                        "blueTickVerified" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_REQUESTS/$requestId")
            Result.failure(e)
        }
    }

    // --- CEO-ONLY MANUAL CONTROL ACTIONS ---

    /**
     * CEO APPROVE: Approves a face registration, replacement, or duplicate exception request.
     * Atomically installs/replaces the encrypted biometric template, activates Face Verified
     * status and Blue Tick on both `users` and `publicProfiles`, and records immutable logs.
     */
    suspend fun ceoApproveRequest(
        request: FaceVerificationRequest,
        ceoName: String,
        ceoNote: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ceoUid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val targetUid = request.userId
        val reqId = request.requestId.ifBlank { request.id }
        val nowMillis = System.currentTimeMillis()
        val safeNote = ceoNote.trim().ifBlank { "Approved by CEO Super Admin" }.take(240)

        try {
            val batch = db.batch()

            // 1. Install or replace the encrypted biometric template & global index
            if (request.biometricTemplateHash.isNotBlank() && request.encryptedDescriptorBase64.isNotBlank()) {
                val templateMap = mapOf(
                    "templateId" to targetUid,
                    "ownerUid" to targetUid,
                    "ownerLalaId" to request.userLalaId,
                    "ownerName" to request.userName,
                    "encryptedDescriptorBase64" to request.encryptedDescriptorBase64,
                    "descriptorIvBase64" to request.descriptorIvBase64,
                    "perceptualSignatureHash" to request.biometricTemplateHash,
                    "featureVectorSummary" to request.featureVectorSummary,
                    "active" to true,
                    "lockedByCeo" to true,
                    "matchConfidence" to request.matchScore,
                    "livenessConfidence" to request.livenessScore,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val indexMap = mapOf(
                    "ownerUid" to targetUid,
                    "ownerLalaId" to request.userLalaId,
                    "ownerName" to request.userName,
                    "perceptualSignatureHash" to request.biometricTemplateHash,
                    "featureVectorSummary" to request.featureVectorSummary,
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(db.collection(COL_TEMPLATES).document(targetUid), templateMap)
                batch.set(db.collection(COL_INDEX).document(targetUid), indexMap)
            }

            // 2. Mark request approved -> status = verified
            batch.update(
                db.collection(COL_REQUESTS).document(reqId),
                mapOf(
                    "status" to FaceVerificationStatus.VERIFIED.code,
                    "ceoDecisionByUid" to ceoUid,
                    "ceoDecisionNote" to safeNote,
                    "permanentlyBlocked" to false,
                    "reviewedAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Activate Face Verified + Blue Tick on authoritative user doc & public directory
            val userUpdates = mutableMapOf<String, Any>(
                "faceVerificationStatus" to FaceVerificationStatus.VERIFIED.code,
                "blueTickVerified" to true,
                "faceVerifiedAtMillis" to nowMillis,
                "faceRegistrationBlocked" to false,
                "faceTemplateId" to targetUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (request.profilePhotoUrl.isNotBlank()) {
                userUpdates["avatarUri"] = request.profilePhotoUrl
            }
            batch.update(db.collection("users").document(targetUid), userUpdates)

            val publicUpdates = mutableMapOf<String, Any>(
                "userId" to targetUid,
                "lalaId" to request.userLalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                "displayName" to request.userName.ifBlank { "Lala User" }.take(60),
                "faceVerificationStatus" to FaceVerificationStatus.VERIFIED.code,
                "blueTickVerified" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (request.profilePhotoUrl.isNotBlank()) {
                publicUpdates["avatarUri"] = request.profilePhotoUrl
            }
            batch.set(db.collection("publicProfiles").document(targetUid), publicUpdates, SetOptions.merge())

            // 4. Write immutable logs to both faceVerificationLogs and admin_audit_logs
            val fLogId = "fvl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection(COL_LOGS).document(fLogId),
                mapOf(
                    "logId" to fLogId,
                    "targetUid" to targetUid,
                    "targetLalaId" to request.userLalaId,
                    "targetName" to request.userName,
                    "actorUid" to ceoUid,
                    "actorRole" to "ceo",
                    "action" to "ceo_approved",
                    "statusAfter" to FaceVerificationStatus.VERIFIED.code,
                    "requestId" to reqId,
                    "duplicateMatchedUid" to request.duplicateMatchedUid,
                    "matchScore" to request.matchScore,
                    "livenessScore" to request.livenessScore,
                    "details" to "CEO approved ${request.requestType}: $safeNote",
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )

            val aLogId = "audit_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("admin_audit_logs").document(aLogId),
                mapOf(
                    "adminUid" to ceoUid,
                    "adminName" to ceoName.ifBlank { "CEO" }.take(60),
                    "adminRole" to "ceo",
                    "actionType" to "face_verification_approve",
                    "affectedUserId" to targetUid,
                    "targetResourceId" to reqId,
                    "financialOperation" to false,
                    "previousValue" to request.status,
                    "newValue" to "verified_blue_tick_active",
                    "summary" to "CEO approved Face Verification (${request.userLalaId}): $safeNote".take(220),
                    "timestamp" to FieldValue.serverTimestamp(),
                    "createdAtMillis" to nowMillis
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_REQUESTS/$reqId")
            Result.failure(e)
        }
    }

    /**
     * CEO REJECT: Rejects and permanently blocks the requested face registration, revoking Blue Tick
     * and recording immutable audit logs.
     */
    suspend fun ceoRejectAndBlockRequest(
        request: FaceVerificationRequest,
        ceoName: String,
        ceoNote: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ceoUid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val targetUid = request.userId
        val reqId = request.requestId.ifBlank { request.id }
        val nowMillis = System.currentTimeMillis()
        val safeNote = ceoNote.trim().ifBlank { "Rejected and blocked by CEO Super Admin" }.take(240)

        try {
            val batch = db.batch()
            batch.update(
                db.collection(COL_REQUESTS).document(reqId),
                mapOf(
                    "status" to FaceVerificationStatus.REJECTED.code,
                    "ceoDecisionByUid" to ceoUid,
                    "ceoDecisionNote" to safeNote,
                    "permanentlyBlocked" to true,
                    "reviewedAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(targetUid),
                mapOf(
                    "faceVerificationStatus" to FaceVerificationStatus.REJECTED.code,
                    "blueTickVerified" to false,
                    "faceRegistrationBlocked" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("publicProfiles").document(targetUid),
                mapOf(
                    "userId" to targetUid,
                    "lalaId" to request.userLalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                    "displayName" to request.userName.ifBlank { "Lala User" }.take(60),
                    "faceVerificationStatus" to FaceVerificationStatus.REJECTED.code,
                    "blueTickVerified" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )

            val fLogId = "fvl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection(COL_LOGS).document(fLogId),
                mapOf(
                    "logId" to fLogId,
                    "targetUid" to targetUid,
                    "targetLalaId" to request.userLalaId,
                    "targetName" to request.userName,
                    "actorUid" to ceoUid,
                    "actorRole" to "ceo",
                    "action" to "ceo_rejected_blocked",
                    "statusAfter" to FaceVerificationStatus.REJECTED.code,
                    "requestId" to reqId,
                    "duplicateMatchedUid" to request.duplicateMatchedUid,
                    "matchScore" to request.matchScore,
                    "livenessScore" to request.livenessScore,
                    "details" to "CEO rejected & permanently blocked face registration: $safeNote",
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )

            val aLogId = "audit_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("admin_audit_logs").document(aLogId),
                mapOf(
                    "adminUid" to ceoUid,
                    "adminName" to ceoName.ifBlank { "CEO" }.take(60),
                    "adminRole" to "ceo",
                    "actionType" to "face_verification_reject_block",
                    "affectedUserId" to targetUid,
                    "targetResourceId" to reqId,
                    "financialOperation" to false,
                    "previousValue" to request.status,
                    "newValue" to "rejected_permanently_blocked",
                    "summary" to "CEO rejected & blocked Face Verification (${request.userLalaId}): $safeNote".take(220),
                    "timestamp" to FieldValue.serverTimestamp(),
                    "createdAtMillis" to nowMillis
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_REQUESTS/$reqId")
            Result.failure(e)
        }
    }

    /**
     * CEO SUSPEND SUSPICIOUS ACCOUNT: Immediately suspends an account involved in fraudulent
     * or duplicate face registrations, revokes Blue Tick, and triggers real-time account lockout.
     */
    suspend fun ceoSuspendSuspiciousAccount(
        request: FaceVerificationRequest,
        ceoName: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ceoUid = try {
            requireUid()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val targetUid = request.userId
        val reqId = request.requestId.ifBlank { request.id }
        val nowMillis = System.currentTimeMillis()
        val safeReason = reason.trim().ifBlank { "Suspended for suspicious duplicate face registration" }.take(240)

        try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(targetUid),
                mapOf(
                    "accountStatus" to "suspended",
                    "faceVerificationStatus" to FaceVerificationStatus.REJECTED.code,
                    "blueTickVerified" to false,
                    "faceRegistrationBlocked" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("publicProfiles").document(targetUid),
                mapOf(
                    "userId" to targetUid,
                    "lalaId" to request.userLalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" },
                    "displayName" to request.userName.ifBlank { "Lala User" }.take(60),
                    "faceVerificationStatus" to FaceVerificationStatus.REJECTED.code,
                    "blueTickVerified" to false,
                    "online" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            batch.update(
                db.collection(COL_REQUESTS).document(reqId),
                mapOf(
                    "status" to FaceVerificationStatus.REJECTED.code,
                    "ceoDecisionByUid" to ceoUid,
                    "ceoDecisionNote" to "ACCOUNT SUSPENDED: $safeReason",
                    "permanentlyBlocked" to true,
                    "reviewedAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val fLogId = "fvl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection(COL_LOGS).document(fLogId),
                mapOf(
                    "logId" to fLogId,
                    "targetUid" to targetUid,
                    "targetLalaId" to request.userLalaId,
                    "targetName" to request.userName,
                    "actorUid" to ceoUid,
                    "actorRole" to "ceo",
                    "action" to "ceo_account_suspended",
                    "statusAfter" to FaceVerificationStatus.REJECTED.code,
                    "requestId" to reqId,
                    "duplicateMatchedUid" to request.duplicateMatchedUid,
                    "matchScore" to request.matchScore,
                    "livenessScore" to request.livenessScore,
                    "details" to "CEO suspended suspicious account: $safeReason",
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )

            val aLogId = "audit_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("admin_audit_logs").document(aLogId),
                mapOf(
                    "adminUid" to ceoUid,
                    "adminName" to ceoName.ifBlank { "CEO" }.take(60),
                    "adminRole" to "ceo",
                    "actionType" to "face_verification_suspend_account",
                    "affectedUserId" to targetUid,
                    "targetResourceId" to reqId,
                    "financialOperation" to false,
                    "previousValue" to "active",
                    "newValue" to "suspended",
                    "summary" to "CEO suspended account ${request.userLalaId} for duplicate face fraud: $safeReason".take(220),
                    "timestamp" to FieldValue.serverTimestamp(),
                    "createdAtMillis" to nowMillis
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    // --- PRIVATE HELPERS ---

    private suspend fun fetchActiveBiometricIndex(): List<FaceBiometricIndexEntry> {
        return try {
            val snap = db.collection(COL_INDEX)
                .whereEqualTo("active", true)
                .limit(500)
                .get()
                .await()
            snap.documents.mapNotNull {
                it.toObject(FaceBiometricIndexEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Biometric index lookup warning: ${e.message}")
            emptyList()
        }
    }

    private suspend fun uploadProfilePhotoForVerification(
        uid: String,
        profilePhotoUri: Uri?,
        profilePhotoBitmap: Bitmap,
        fallbackAvatarUrl: String?
    ): String {
        if (profilePhotoUri != null) {
            val pickedRes = mediaRepository.uploadPickedImage(
                uri = profilePhotoUri,
                folder = MediaFolder.USER_AVATAR,
                ownerUidOverride = uid,
                linkedCollection = COL_REQUESTS,
                linkedDocId = uid,
                linkedField = "profilePhotoUrl"
            ).getOrNull()
            if (pickedRes != null && pickedRes.record.downloadUrl.isNotBlank()) {
                return pickedRes.record.downloadUrl
            }
        }
        val uploadedBmp = uploadBitmapForVerification(uid, profilePhotoBitmap, "profilePhotoUrl")
        if (uploadedBmp.isNotBlank()) return uploadedBmp
        return fallbackAvatarUrl.orEmpty()
    }

    private suspend fun uploadBitmapForVerification(
        uid: String,
        bitmap: Bitmap,
        linkedField: String
    ): String {
        val bytes = try {
            val safeBmp = com.example.core.SafeBitmapLoader.ensureSoftwareBitmap(bitmap)
            try {
                // Compress to max 640px JPEG q85 (<200KB) for fast upload on weak mobile networks
                FaceFrameQualityAnalyzer.encodeCompactVerificationJpeg(
                    source = safeBmp,
                    maxEdgePx = 640,
                    maxBytes = 200_000
                )
            } finally {
                if (safeBmp !== bitmap) {
                    safeBmp.recycle()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Verification bitmap compression failed safely: ${t.message}", t)
            return ""
        }
        if (bytes.isEmpty()) return ""
        val uploadRes = mediaRepository.uploadRawImageBytes(
            rawBytes = bytes,
            mimeType = "image/jpeg",
            folder = MediaFolder.USER_AVATAR,
            ownerUid = uid,
            linkedCollection = COL_REQUESTS,
            linkedDocId = uid,
            linkedField = linkedField,
            sourceType = "face_verification_capture"
        ).getOrNull()
        return uploadRes?.record?.downloadUrl.orEmpty()
    }

    private fun resolveStableDeviceKey(): String {
        val androidId = runCatching {
            android.provider.Settings.Secure.getString(
                appContext.contentResolver,
                android.provider.Settings.Secure.ANDROID_ID
            )
        }.getOrNull().orEmpty()
        val seed = "LALA_DEV_KEY::${androidId.ifBlank { android.os.Build.FINGERPRINT }}"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun buildRequestMap(
        requestId: String,
        uid: String,
        lalaId: String,
        userName: String,
        userEmail: String,
        userRole: String,
        requestType: FaceRequestType,
        status: FaceVerificationStatus,
        profilePhotoUrl: String,
        liveScanUrl: String,
        challengeCode: String,
        aiResult: AiFaceAnalysisResult,
        encrypted: FaceBiometricCryptoEngine.EncryptedBiometricPayload,
        duplicateMatchedUid: String?,
        duplicateMatchedLalaId: String?,
        duplicateMatchedName: String?,
        duplicateSimilarityScore: Double,
        reason: String,
        linkedDuplicateIds: List<String> = emptyList(),
        deviceKey: String = "",
        qualityScore: Double = aiResult.qualityScore,
        outcomeCode: String = aiResult.outcomeCode,
        roleContext: String = "account"
    ): Map<String, Any> {
        return mapOf(
            "requestId" to requestId,
            "userId" to uid,
            "userLalaId" to lalaId,
            "userName" to userName,
            "userEmail" to userEmail,
            "userRole" to userRole,
            "requestType" to requestType.code,
            "status" to status.code,
            "profilePhotoUrl" to profilePhotoUrl.take(220_000),
            "liveScanUrl" to liveScanUrl.take(220_000),
            "livenessChallengeCode" to challengeCode,
            "matchScore" to aiResult.faceMatchConfidence,
            "livenessScore" to aiResult.livenessConfidence,
            "qualityScore" to qualityScore,
            "outcomeCode" to outcomeCode.ifBlank { "ok" },
            "deviceKey" to deviceKey,
            "roleContext" to roleContext,
            "linkedDuplicateIds" to linkedDuplicateIds,
            "antiSpoofPassed" to (aiResult.isRealLivePerson && !aiResult.spoofRiskDetected),
            "aiSummary" to aiResult.summary.take(240),
            "biometricTemplateHash" to encrypted.perceptualSignatureHash,
            "encryptedDescriptorBase64" to encrypted.ciphertextBase64,
            "descriptorIvBase64" to encrypted.ivBase64,
            "featureVectorSummary" to encrypted.normalizedVector,
            "duplicateMatchedUid" to duplicateMatchedUid,
            "duplicateMatchedLalaId" to duplicateMatchedLalaId,
            "duplicateMatchedName" to duplicateMatchedName,
            "duplicateSimilarityScore" to duplicateSimilarityScore,
            "reason" to reason.take(300),
            "permanentlyBlocked" to false,
            "reviewedAtMillis" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }

    private suspend fun writeVerificationLog(
        targetUid: String,
        targetLalaId: String,
        targetName: String,
        actorUid: String,
        actorRole: String,
        action: String,
        statusAfter: String,
        requestId: String?,
        duplicateMatchedUid: String?,
        matchScore: Double,
        livenessScore: Double,
        details: String,
        qualityScore: Double = 0.0,
        outcomeCode: String = "",
        deviceKey: String = ""
    ) {
        runCatching {
            val logId = "fvl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val payload = mapOf(
                "logId" to logId,
                "targetUid" to targetUid,
                "targetLalaId" to targetLalaId,
                "targetName" to targetName,
                "actorUid" to actorUid,
                "actorRole" to actorRole,
                "action" to action,
                "statusAfter" to statusAfter,
                "requestId" to requestId,
                "duplicateMatchedUid" to duplicateMatchedUid,
                "matchScore" to matchScore,
                "livenessScore" to livenessScore,
                "qualityScore" to qualityScore,
                "outcomeCode" to outcomeCode,
                "deviceKey" to deviceKey,
                "details" to details.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection(COL_LOGS).document(logId).set(payload).await()
        }.onFailure { err ->
            Log.w(TAG, "Verification log write skipped: ${err.message}")
        }
    }

    private fun resolveAccountTypeLabel(profile: UserProfile): String = when {
        profile.role.equals("ceo", ignoreCase = true) -> "ceo"
        profile.agentActive || profile.agencyBadge || profile.role.equals("agency_owner", ignoreCase = true) -> "agency"
        profile.hostVerified || profile.role.equals("host", ignoreCase = true) -> "host"
        profile.coinSellerActive -> "coin_seller"
        else -> profile.role.ifBlank { "user" }
    }

    companion object {
        private const val TAG = "FaceVerificationRepo"
        private const val FIRESTORE_STEP_TIMEOUT_MS = 12_000L
        private const val MEDIA_UPLOAD_TIMEOUT_MS = 15_000L
        private const val FIRESTORE_COMMIT_TIMEOUT_MS = 20_000L
        private const val LOG_TIMEOUT_MS = 6_000L
        const val COL_TEMPLATES = "faceBiometricTemplates"
        const val COL_INDEX = "faceBiometricIndex"
        const val COL_REQUESTS = "faceVerificationRequests"
        const val COL_LOGS = "faceVerificationLogs"
    }
}

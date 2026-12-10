package com.example.data.faceverification

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure JVM-testable cryptographic & biometric matching engine for LALA LIVE's
 * One Face – One Account policy.
 *
 * Security design:
 * - Encrypts raw facial geometry descriptors using AES-256-GCM with a random 96-bit IV per write.
 * - Derives deterministic salted SHA-256 perceptual signature hashes over quantized facial ratios.
 * - Detects duplicate identities globally across all active biometric templates using combined
 *   perceptual hash equality, cosine similarity, and normalized Euclidean distance.
 */
object FaceBiometricCryptoEngine {

    const val EXACT_DUPLICATE_REJECTION_MESSAGE =
        "This face is already registered with another account."

    const val VECTOR_DIMENSION = 16
    const val MIN_FACE_MATCH_CONFIDENCE = 0.78
    const val MIN_LIVENESS_CONFIDENCE = 0.75
    const val DUPLICATE_COSINE_THRESHOLD = 0.965
    const val DUPLICATE_EUCLIDEAN_MAX = 0.19

    private const val SALT_DOMAIN = "LALA_LIVE_BIOMETRIC_V1::ONE_FACE_ONE_ACCOUNT::"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    data class EncryptedBiometricPayload(
        val ciphertextBase64: String,
        val ivBase64: String,
        val perceptualSignatureHash: String,
        val normalizedVector: List<Double>
    )

    data class MatchedFaceLink(
        val matchedUid: String,
        val matchedLalaId: String,
        val matchedName: String,
        val similarityScore: Double
    )

    data class DuplicateCheckResult(
        val isDuplicate: Boolean,
        val isPossibleMatch: Boolean = false,
        val matchedUid: String? = null,
        val matchedLalaId: String? = null,
        val matchedName: String? = null,
        val similarityScore: Double = 0.0,
        val reason: String = "",
        val linkedMatches: List<MatchedFaceLink> = emptyList()
    )

    sealed interface VerificationDecision {
        data class ApprovedFirstTime(
            val matchScore: Double,
            val livenessScore: Double,
            val summary: String
        ) : VerificationDecision

        data class RejectedSpoofOrMismatch(
            val reason: String,
            val matchScore: Double,
            val livenessScore: Double
        ) : VerificationDecision

        data class RejectedDuplicate(
            val message: String,
            val matchedUid: String,
            val matchedLalaId: String,
            val matchedName: String,
            val similarityScore: Double
        ) : VerificationDecision

        data class RequiresCeoApproval(
            val requestType: FaceRequestType,
            val reason: String
        ) : VerificationDecision
    }

    /**
     * Normalizes an AI-produced facial geometry ratio vector into a fixed 16-element bounded
     * representation (`[0.0, 1.0]`) rounded to 4 decimal places for deterministic stability.
     */
    fun normalizeGeometryVector(raw: List<Double>): List<Double> {
        if (raw.isEmpty()) return emptyList()
        val padded = List(VECTOR_DIMENSION) { idx ->
            val v = raw.getOrElse(idx) { 0.5 }
            val safe = if (v.isNaN() || v.isInfinite()) 0.5 else v.coerceIn(0.0, 1.0)
            (safe * 10_000.0).roundToInt() / 10_000.0
        }
        return padded
    }

    /**
     * Produces a salted SHA-256 perceptual signature hash over coarse-quantized facial ratios
     * (bucket step = 0.05) so near-identical facial geometry yields a collision-resistant lookup key
     * without exposing raw biometric data.
     */
    fun computePerceptualSignatureHash(normalizedVector: List<Double>): String {
        val quantized = normalizedVector.joinToString(",") { value ->
            val bucket = (value.coerceIn(0.0, 1.0) * 20.0).roundToInt().coerceIn(0, 20)
            bucket.toString()
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT_DOMAIN + quantized).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Encrypts the biometric descriptor payload with AES-256-GCM using a key derived from
     * the owner scope and application domain salt (never storing plaintext descriptors).
     */
    fun encryptDescriptor(
        ownerUid: String,
        rawVector: List<Double>,
        metadataTag: String = "v1"
    ): EncryptedBiometricPayload {
        val normalized = normalizeGeometryVector(rawVector)
        require(normalized.size == VECTOR_DIMENSION) {
            "Valid 16-point facial geometry vector is required for biometric encryption."
        }
        val signatureHash = computePerceptualSignatureHash(normalized)
        val plaintext = buildString {
            append("ver=").append(metadataTag)
            append("|uid=").append(ownerUid)
            append("|sig=").append(signatureHash)
            append("|vec=").append(normalized.joinToString(","))
        }.toByteArray(Charsets.UTF_8)

        val keyBytes = deriveAes256Key(ownerUid)
        val iv = ByteArray(GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext)

        return EncryptedBiometricPayload(
            ciphertextBase64 = encodeBase64(encrypted),
            ivBase64 = encodeBase64(iv),
            perceptualSignatureHash = signatureHash,
            normalizedVector = normalized
        )
    }

    /**
     * Decrypts an AES-256-GCM biometric payload (used in integrity verification and unit tests).
     */
    fun decryptDescriptor(ownerUid: String, ciphertextBase64: String, ivBase64: String): String {
        val ciphertext = decodeBase64(ciphertextBase64)
        val iv = decodeBase64(ivBase64)
        val keyBytes = deriveAes256Key(ownerUid)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(ciphertext)
        return String(plain, Charsets.UTF_8)
    }

    private const val B64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun encodeBase64(bytes: ByteArray): String {
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_CHARS[(triple ushr 18) and 0x3F])
            out.append(B64_CHARS[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) B64_CHARS[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) B64_CHARS[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun decodeBase64(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val pad = clean.takeLastWhile { it == '=' }.length
        val outLen = (clean.length * 3) / 4 - pad
        val out = ByteArray(outLen.coerceAtLeast(0))
        var outIdx = 0
        var i = 0
        while (i + 3 < clean.length) {
            val c0 = B64_CHARS.indexOf(clean[i]).coerceAtLeast(0)
            val c1 = B64_CHARS.indexOf(clean[i + 1]).coerceAtLeast(0)
            val c2 = if (clean[i + 2] == '=') 0 else B64_CHARS.indexOf(clean[i + 2]).coerceAtLeast(0)
            val c3 = if (clean[i + 3] == '=') 0 else B64_CHARS.indexOf(clean[i + 3]).coerceAtLeast(0)
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            if (outIdx < out.size) out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (outIdx < out.size) out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            if (outIdx < out.size) out[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun deriveAes256Key(ownerUid: String): ByteArray {
        val seed = "${SALT_DOMAIN}AES256_GCM_KEY::$ownerUid"
        return MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
    }

    /**
     * Computes cosine similarity in [0.0, 1.0] between two normalized facial geometry vectors.
     */
    fun cosineSimilarity(a: List<Double>, b: List<Double>): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0.0
        var magA = 0.0
        var magB = 0.0
        for (i in a.indices) {
            val va = a[i]
            val vb = b[i]
            dot += va * vb
            magA += va * va
            magB += vb * vb
        }
        if (magA <= 1e-12 || magB <= 1e-12) return 0.0
        return (dot / (sqrt(magA) * sqrt(magB))).coerceIn(0.0, 1.0)
    }

    /**
     * Computes Euclidean distance between two normalized facial geometry vectors.
     */
    fun euclideanDistance(a: List<Double>, b: List<Double>): Double {
        if (a.size != b.size || a.isEmpty()) return Double.MAX_VALUE
        var sumSq = 0.0
        for (i in a.indices) {
            val diff = a[i] - b[i]
            sumSq += diff * diff
        }
        return sqrt(sumSq)
    }

    /**
     * Enforces the One Face – One Account policy by checking a candidate biometric signature
     * and geometry vector against every active template belonging to a DIFFERENT account.
     */
    fun detectDuplicateAcrossAccounts(
        candidateUid: String,
        candidateHash: String,
        candidateVector: List<Double>,
        existingEntries: List<FaceBiometricIndexEntry>
    ): DuplicateCheckResult = detectDuplicateWithThresholds(
        candidateUid = candidateUid,
        candidateHash = candidateHash,
        candidateVector = candidateVector,
        existingEntries = existingEntries,
        matchThreshold = 0.90,
        reviewThreshold = 0.80
    )

    /**
     * Two-threshold global duplicate & possible-match detector:
     *  - `combinedScore >= matchThreshold` (or exact perceptual hash) -> Definite Duplicate
     *  - `reviewThreshold <= combinedScore < matchThreshold` -> Possible Match (held pending Admin review)
     *  - Returns ALL matched account links (`linkedMatches`) for Admin Duplicate Group display.
     */
    fun detectDuplicateWithThresholds(
        candidateUid: String,
        candidateHash: String,
        candidateVector: List<Double>,
        existingEntries: List<FaceBiometricIndexEntry>,
        matchThreshold: Double = 0.90,
        reviewThreshold: Double = 0.80
    ): DuplicateCheckResult {
        val safeMatch = matchThreshold.coerceIn(0.45, 0.99)
        val safeReview = reviewThreshold.coerceIn(0.35, safeMatch)
        val duplicateLinks = mutableListOf<MatchedFaceLink>()
        val possibleLinks = mutableListOf<MatchedFaceLink>()
        var bestDuplicateReason = ""
        var bestPossibleReason = ""

        for (entry in existingEntries) {
            if (!entry.active) continue
            if (entry.ownerUid.isBlank() || entry.ownerUid == candidateUid) continue

            if (candidateHash.isNotBlank() && entry.perceptualSignatureHash == candidateHash) {
                duplicateLinks += MatchedFaceLink(
                    matchedUid = entry.ownerUid,
                    matchedLalaId = entry.ownerLalaId,
                    matchedName = entry.ownerName,
                    similarityScore = 0.995
                )
                if (bestDuplicateReason.isBlank()) {
                    bestDuplicateReason = "Exact perceptual biometric signature match with account ID ${entry.ownerLalaId}."
                }
                continue
            }

            if (candidateVector.size == VECTOR_DIMENSION && entry.featureVectorSummary.size == VECTOR_DIMENSION) {
                val cos = cosineSimilarity(candidateVector, entry.featureVectorSummary)
                val dist = euclideanDistance(candidateVector, entry.featureVectorSummary)
                val maxComponentDiff = candidateVector.indices.maxOf { i ->
                    abs(candidateVector[i] - entry.featureVectorSummary[i])
                }
                val combinedScore = (cos * 0.7 + (1.0 - (dist / 1.5).coerceIn(0.0, 1.0)) * 0.3)
                    .coerceIn(0.0, 1.0)

                val isStrictMatch = (cos >= DUPLICATE_COSINE_THRESHOLD && dist <= DUPLICATE_EUCLIDEAN_MAX) ||
                    (dist <= 0.14 && maxComponentDiff <= 0.075) ||
                    combinedScore >= safeMatch

                if (isStrictMatch) {
                    duplicateLinks += MatchedFaceLink(
                        matchedUid = entry.ownerUid,
                        matchedLalaId = entry.ownerLalaId,
                        matchedName = entry.ownerName,
                        similarityScore = combinedScore
                    )
                    if (bestDuplicateReason.isBlank()) {
                        bestDuplicateReason = "Facial geometry match (${(combinedScore * 100).roundToInt()}% similarity, dist=${"%.3f".format(dist)}) with account ID ${entry.ownerLalaId}."
                    }
                } else if (combinedScore >= safeReview && dist <= 0.32) {
                    possibleLinks += MatchedFaceLink(
                        matchedUid = entry.ownerUid,
                        matchedLalaId = entry.ownerLalaId,
                        matchedName = entry.ownerName,
                        similarityScore = combinedScore
                    )
                    if (bestPossibleReason.isBlank()) {
                        bestPossibleReason = "Possible face match (${(combinedScore * 100).roundToInt()}% similarity) with account ID ${entry.ownerLalaId} — routed to manual Admin review."
                    }
                }
            }
        }

        val sortedDuplicates = duplicateLinks.sortedByDescending { it.similarityScore }
        val sortedPossible = possibleLinks.sortedByDescending { it.similarityScore }
        val allLinks = (sortedDuplicates + sortedPossible).distinctBy { it.matchedUid }

        return when {
            sortedDuplicates.isNotEmpty() -> {
                val top = sortedDuplicates.first()
                DuplicateCheckResult(
                    isDuplicate = true,
                    isPossibleMatch = false,
                    matchedUid = top.matchedUid,
                    matchedLalaId = top.matchedLalaId,
                    matchedName = top.matchedName,
                    similarityScore = top.similarityScore,
                    reason = bestDuplicateReason,
                    linkedMatches = allLinks
                )
            }
            sortedPossible.isNotEmpty() -> {
                val top = sortedPossible.first()
                DuplicateCheckResult(
                    isDuplicate = false,
                    isPossibleMatch = true,
                    matchedUid = top.matchedUid,
                    matchedLalaId = top.matchedLalaId,
                    matchedName = top.matchedName,
                    similarityScore = top.similarityScore,
                    reason = bestPossibleReason,
                    linkedMatches = allLinks
                )
            }
            else -> DuplicateCheckResult(isDuplicate = false, isPossibleMatch = false)
        }
    }

    /**
     * Evaluates AI analysis, anti-spoofing, duplicate scan, and account state to produce the
     * authoritative verification outcome.
     */
    fun evaluateVerification(
        currentStatus: FaceVerificationStatus,
        isBlockedByCeo: Boolean,
        hasExistingTemplate: Boolean,
        isReplacementIntent: Boolean,
        aiResult: AiFaceAnalysisResult,
        duplicateCheck: DuplicateCheckResult
    ): VerificationDecision {
        // 1. Anti-spoof & liveness gate ALWAYS runs first so spoofed images never reach approval.
        if (!aiResult.isRealLivePerson || aiResult.spoofRiskDetected) {
            val detail = aiResult.spoofReason.ifBlank {
                "Spoofing or non-live photo/video replay detected. Please scan your real face in good lighting."
            }
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = detail,
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }
        if (!aiResult.livenessChallengePassed || aiResult.livenessConfidence < MIN_LIVENESS_CONFIDENCE) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Live liveness check did not pass (${(aiResult.livenessConfidence * 100).roundToInt()}%). Please follow the on-screen movement prompt clearly.",
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }
        if (!aiResult.samePersonMatch || aiResult.faceMatchConfidence < MIN_FACE_MATCH_CONFIDENCE) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Uploaded profile photo does not match the live camera scan (${(aiResult.faceMatchConfidence * 100).roundToInt()}% confidence). Please upload a clear real photo of yourself.",
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }
        if (aiResult.faceGeometryVector.size < VECTOR_DIMENSION) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Could not extract complete facial landmarks. Ensure your face is centered and evenly lit.",
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }

        // 2. One Face – One Account global duplicate check across all accounts.
        if (duplicateCheck.isDuplicate && !duplicateCheck.matchedUid.isNullOrBlank()) {
            return VerificationDecision.RejectedDuplicate(
                message = EXACT_DUPLICATE_REJECTION_MESSAGE,
                matchedUid = duplicateCheck.matchedUid,
                matchedLalaId = duplicateCheck.matchedLalaId.orEmpty(),
                matchedName = duplicateCheck.matchedName.orEmpty(),
                similarityScore = duplicateCheck.similarityScore
            )
        }

        // 3. Previously blocked or already-registered accounts MUST obtain CEO approval.
        if (isBlockedByCeo || currentStatus == FaceVerificationStatus.REJECTED) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                reason = "Account requires authorized CEO review before face verification can be re-enabled."
            )
        }
        if (hasExistingTemplate || isReplacementIntent || currentStatus == FaceVerificationStatus.VERIFIED) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.FACE_REPLACEMENT,
                reason = "Replacing an already registered face identity requires direct CEO approval."
            )
        }

        // 4. Clean, verified first-time registration!
        return VerificationDecision.ApprovedFirstTime(
            matchScore = aiResult.faceMatchConfidence,
            livenessScore = aiResult.livenessConfidence,
            summary = aiResult.summary.ifBlank { "Live face and profile photo matched with high confidence." }
        )
    }

    /**
     * Policy-aware evaluator enforcing dynamic Admin Face Verification settings:
     *  - Camera-only liveness & anti-spoof checks (`no_face`, `multi_face`, `spoof`, `low_quality`)
     *  - Device account cap (`maxAccountsPerDevice`) & Roles-per-face cap (`maxRolesPerFace`)
     *  - Two-threshold duplicate & possible-match routing (`matchThreshold`, `reviewThreshold`, `duplicateCanApply`)
     *  - Auto-approve vs Manual Admin Review (`autoApprove`)
     */
    fun evaluateVerificationWithPolicy(
        currentStatus: FaceVerificationStatus,
        isBlockedByCeo: Boolean,
        hasExistingTemplate: Boolean,
        isReplacementIntent: Boolean,
        aiResult: AiFaceAnalysisResult,
        duplicateCheck: DuplicateCheckResult,
        policy: FaceVerificationPolicy,
        otherAccountsOnDeviceCount: Int = 0,
        cameraOnlyMode: Boolean = true
    ): VerificationDecision {
        // 1. Face count & anti-spoof liveness gates
        if (aiResult.faceCount == 0) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "No face detected in the camera frame. Please center your face in clear lighting.",
                matchScore = 0.0,
                livenessScore = 0.0
            )
        }
        if (aiResult.faceCount > 1) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Multiple faces detected. Only one person may be in the frame during verification.",
                matchScore = 0.0,
                livenessScore = 0.0
            )
        }
        if (!aiResult.isRealLivePerson || aiResult.spoofRiskDetected) {
            val detail = aiResult.spoofReason.ifBlank {
                "Spoofing or non-live photo/screen replay detected. Please scan your real face directly."
            }
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = detail,
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }
        if (!aiResult.livenessChallengePassed || aiResult.livenessConfidence < MIN_LIVENESS_CONFIDENCE) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Liveness movement check did not pass (${(aiResult.livenessConfidence * 100).roundToInt()}%). Please blink and turn your head slightly as prompted.",
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }
        if (!cameraOnlyMode && (!aiResult.samePersonMatch || aiResult.faceMatchConfidence < MIN_FACE_MATCH_CONFIDENCE)) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Profile photo does not match your live camera scan (${(aiResult.faceMatchConfidence * 100).roundToInt()}%).",
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }
        if (aiResult.faceGeometryVector.size < VECTOR_DIMENSION) {
            return VerificationDecision.RejectedSpoofOrMismatch(
                reason = "Could not extract complete facial landmarks. Ensure your face is centered and evenly lit.",
                matchScore = aiResult.faceMatchConfidence,
                livenessScore = aiResult.livenessConfidence
            )
        }

        // 2. Device account cap (`maxAccountsPerDevice`)
        val maxDeviceAccounts = policy.maxAccountsPerDevice.coerceAtLeast(1)
        if (!hasExistingTemplate && otherAccountsOnDeviceCount >= maxDeviceAccounts) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                reason = "Device limit reached ($otherAccountsOnDeviceCount/$maxDeviceAccounts verified accounts on this device). Routed for Admin/CEO review."
            )
        }

        // 3. Duplicate & Roles-per-face cap check
        val maxFaces = policy.maxRolesPerFace.coerceAtLeast(1)
        val existingMatchedFaceCount = maxOf(
            if (duplicateCheck.isDuplicate) 1 else 0,
            duplicateCheck.linkedMatches.count { it.similarityScore >= policy.matchThreshold }
        )
        if (duplicateCheck.isDuplicate && !duplicateCheck.matchedUid.isNullOrBlank()) {
            if (existingMatchedFaceCount >= maxFaces) {
                if (policy.duplicateCanApply) {
                    return VerificationDecision.RequiresCeoApproval(
                        requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                        reason = "Duplicate face detected (matches ID ${duplicateCheck.matchedLalaId}, ${(duplicateCheck.similarityScore * 100).roundToInt()}%) — flagged for manual Admin review."
                    )
                }
                return VerificationDecision.RejectedDuplicate(
                    message = EXACT_DUPLICATE_REJECTION_MESSAGE,
                    matchedUid = duplicateCheck.matchedUid,
                    matchedLalaId = duplicateCheck.matchedLalaId.orEmpty(),
                    matchedName = duplicateCheck.matchedName.orEmpty(),
                    similarityScore = duplicateCheck.similarityScore
                )
            }
        }

        // 4. Possible Match zone (between reviewThreshold and matchThreshold) -> Pending manual Admin review
        if (duplicateCheck.isPossibleMatch && !duplicateCheck.matchedUid.isNullOrBlank()) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                reason = "Possible face match with ID ${duplicateCheck.matchedLalaId} (${(duplicateCheck.similarityScore * 100).roundToInt()}% similarity). Held for manual Admin review."
            )
        }

        // 5. Blocked or replacement account requires CEO/Admin review
        if (isBlockedByCeo || currentStatus == FaceVerificationStatus.REJECTED) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                reason = "Account requires authorized CEO review before face verification can be re-enabled."
            )
        }
        if (hasExistingTemplate || isReplacementIntent || currentStatus == FaceVerificationStatus.VERIFIED) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.FACE_REPLACEMENT,
                reason = "Replacing an already registered face identity requires direct CEO approval."
            )
        }

        // 6. Auto-approve toggle (`face.autoApprove`)
        if (!policy.autoApprove) {
            return VerificationDecision.RequiresCeoApproval(
                requestType = FaceRequestType.INITIAL_REGISTRATION,
                reason = "Live liveness passed (${(aiResult.livenessConfidence * 100).roundToInt()}%). Manual Admin approval is enabled — queued for review."
            )
        }

        return VerificationDecision.ApprovedFirstTime(
            matchScore = aiResult.faceMatchConfidence.coerceAtLeast(aiResult.livenessConfidence),
            livenessScore = aiResult.livenessConfidence,
            summary = aiResult.summary.ifBlank { "Live camera liveness and anti-spoofing verification passed." }
        )
    }

    /**
     * Authoritative Blue Tick visibility rule: ONLY active when BOTH flags agree.
     */
    fun isBlueTickActive(blueTickVerified: Boolean, statusCode: String?): Boolean {
        return blueTickVerified && FaceVerificationStatus.fromCode(statusCode) == FaceVerificationStatus.VERIFIED
    }
}

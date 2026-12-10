package com.example.data.faceverification

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Canonical Face Verification statuses displayed across user profiles, ID cards,
 * host/agency views, and the CEO Face Verification Management panel.
 */
enum class FaceVerificationStatus(val code: String, val displayLabel: String) {
    PENDING_VERIFICATION("pending_verification", "Pending Verification"),
    PROCESSING("processing", "Face Verification Processing"),
    VERIFIED("verified", "Face Verified"),
    REJECTED("rejected", "Face Rejected"),
    DUPLICATE_DETECTED("duplicate_detected", "Duplicate Face Detected"),
    CEO_APPROVAL_REQUIRED("ceo_approval_required", "CEO Approval Required");

    companion object {
        fun fromCode(code: String?): FaceVerificationStatus {
            val normalized = code?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == normalized } ?: PENDING_VERIFICATION
        }
    }
}

/**
 * Type of face verification submission routed through the verification pipeline.
 */
enum class FaceRequestType(val code: String, val displayLabel: String) {
    INITIAL_REGISTRATION("initial_registration", "Initial Face Registration"),
    FACE_REPLACEMENT("face_replacement", "Face Replacement Request"),
    DUPLICATE_EXCEPTION("duplicate_exception", "Duplicate Exception Appeal");

    companion object {
        fun fromCode(code: String?): FaceRequestType {
            val normalized = code?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == normalized } ?: INITIAL_REGISTRATION
        }
    }
}

/**
 * Live liveness challenge prompts executed during CameraX scanning to prevent
 * static photo, print-out, or pre-recorded video spoofing attacks.
 */
enum class LivenessChallenge(val code: String, val instruction: String, val aiPromptDetail: String) {
    BLINK_AND_TURN(
        code = "blink_turn",
        instruction = "Blink naturally and turn your head slightly to one side",
        aiPromptDetail = "a natural eye blink or slight horizontal head turn showing clear 3D perspective change and live eye/face motion compared to the neutral frame"
    ),
    SMILE_NATURALLY(
        code = "smile",
        instruction = "Smile naturally while looking at the camera",
        aiPromptDetail = "a natural genuine smile showing facial muscle movement compared to the neutral frame"
    ),
    TURN_SLIGHTLY_LEFT(
        code = "turn_left",
        instruction = "Turn your head slightly to the left",
        aiPromptDetail = "a slight horizontal head turn to the user's left showing natural 3D perspective shift compared to the neutral frame"
    ),
    TURN_SLIGHTLY_RIGHT(
        code = "turn_right",
        instruction = "Turn your head slightly to the right",
        aiPromptDetail = "a slight horizontal head turn to the user's right showing natural 3D perspective shift compared to the neutral frame"
    ),
    TILT_AND_SMILE(
        code = "tilt_smile",
        instruction = "Tilt your head slightly and smile",
        aiPromptDetail = "a gentle head tilt combined with a natural smile confirming real-time 3D presence"
    )
}

/**
 * Dynamic, data-driven Face Verification settings controlled from the Admin Panel
 * (stored on `appSettings/global` — zero hardcoded rules).
 */
@Keep
@IgnoreExtraProperties
data class FaceVerificationPolicy(
    val faceEnabled: Boolean = true,
    val requireForAllAccounts: Boolean = true,
    val requireForHostApply: Boolean = true,
    val requireForAgentApply: Boolean = true,
    val requireForLive: Boolean = true,
    val autoApprove: Boolean = true,
    val matchThreshold: Double = 0.90,
    val reviewThreshold: Double = 0.80,
    val maxRolesPerFace: Int = 1,
    val maxAccountsPerDevice: Int = 2,
    val duplicateCanApply: Boolean = false,
    val reuseVerified: Boolean = true,
    val minQuality: Double = 0.45,
    val uplineCanToggle: Boolean = false,
    val parentApproveWithoutAdmin: Boolean = false,
    val approveNowAllowed: Boolean = true,
    val visibilityRoleIds: List<String> = listOf("ceo")
) {
    fun canRoleViewFaceImages(isCeo: Boolean, staffRoleCode: String?): Boolean {
        if (isCeo) return true
        val normalized = staffRoleCode?.trim()?.lowercase().orEmpty()
        if (normalized.isBlank()) return false
        return visibilityRoleIds.any { it.trim().equals(normalized, ignoreCase = true) }
    }
}

/**
 * Structured response parsed from Firebase AI Logic (`gemini-3.8-flash`) multimodal
 * facial recognition + liveness + anti-spoofing analysis.
 */
data class AiFaceAnalysisResult(
    val isRealLivePerson: Boolean = false,
    val spoofRiskDetected: Boolean = true,
    val spoofReason: String = "",
    val livenessChallengePassed: Boolean = false,
    val livenessConfidence: Double = 0.0,
    val samePersonMatch: Boolean = false,
    val faceMatchConfidence: Double = 0.0,
    val faceCount: Int = 1,
    val qualityScore: Double = 0.0,
    val outcomeCode: String = "ok",
    val faceGeometryVector: List<Double> = emptyList(),
    val summary: String = ""
)

/**
 * Encrypted biometric template stored in `faceBiometricTemplates/{ownerUid}`.
 * Strictly isolated: readable only by owner (own template) and verified CEO.
 * Raw face geometry is AES-256-GCM encrypted before persistence.
 */
@Keep
@IgnoreExtraProperties
data class FaceBiometricTemplate(
    @DocumentId val id: String = "",
    val templateId: String = "",
    val ownerUid: String = "",
    val ownerLalaId: String = "",
    val ownerName: String = "",
    val encryptedDescriptorBase64: String = "",
    val descriptorIvBase64: String = "",
    val perceptualSignatureHash: String = "",
    val featureVectorSummary: List<Double> = emptyList(),
    val active: Boolean = true,
    val lockedByCeo: Boolean = false,
    val matchConfidence: Double = 0.0,
    val livenessConfidence: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Privacy-preserving cross-account duplicate-detection index (`faceBiometricIndex/{ownerUid}`).
 * Contains NO raw images, NO email/phone PII, and NO decryptable biometric payload —
 * only salted perceptual signature hashes + quantized facial proportion ratios to enforce
 * the global One Face – One Account policy across the entire platform.
 */
@Keep
@IgnoreExtraProperties
data class FaceBiometricIndexEntry(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerLalaId: String = "",
    val ownerName: String = "",
    val perceptualSignatureHash: String = "",
    val featureVectorSummary: List<Double> = emptyList(),
    val deviceKey: String = "",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Face verification submission & CEO review document (`faceVerificationRequests/{requestId}`).
 */
@Keep
@IgnoreExtraProperties
data class FaceVerificationRequest(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val userId: String = "",
    val userLalaId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val userRole: String = "user",
    val requestType: String = FaceRequestType.INITIAL_REGISTRATION.code,
    val status: String = FaceVerificationStatus.PENDING_VERIFICATION.code,
    val profilePhotoUrl: String = "",
    val liveScanUrl: String = "",
    val livenessChallengeCode: String = "",
    val matchScore: Double = 0.0,
    val livenessScore: Double = 0.0,
    val antiSpoofPassed: Boolean = false,
    val aiSummary: String = "",
    val biometricTemplateHash: String = "",
    val encryptedDescriptorBase64: String = "",
    val descriptorIvBase64: String = "",
    val featureVectorSummary: List<Double> = emptyList(),
    val duplicateMatchedUid: String? = null,
    val duplicateMatchedLalaId: String? = null,
    val duplicateMatchedName: String? = null,
    val duplicateSimilarityScore: Double = 0.0,
    val linkedDuplicateIds: List<String> = emptyList(),
    val deviceKey: String = "",
    val qualityScore: Double = 0.0,
    val outcomeCode: String = "",
    val roleContext: String = "account",
    val reason: String = "",
    val ceoDecisionByUid: String? = null,
    val ceoDecisionNote: String? = null,
    val permanentlyBlocked: Boolean = false,
    val reviewedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Immutable audit trail entry (`faceVerificationLogs/{logId}`) recording every scan,
 * duplicate detection, CEO approval, CEO rejection, replacement, and suspicious account suspension.
 */
@Keep
@IgnoreExtraProperties
data class FaceVerificationLog(
    @DocumentId val id: String = "",
    val logId: String = "",
    val targetUid: String = "",
    val targetLalaId: String = "",
    val targetName: String = "",
    val actorUid: String = "",
    val actorRole: String = "user", // user, ceo, system
    val action: String = "", // scan_verified, duplicate_rejected, replacement_requested, exception_requested, ceo_approved, ceo_rejected_blocked, ceo_account_suspended, spoof_rejected
    val statusAfter: String = "",
    val requestId: String? = null,
    val duplicateMatchedUid: String? = null,
    val matchScore: Double = 0.0,
    val livenessScore: Double = 0.0,
    val qualityScore: Double = 0.0,
    val outcomeCode: String = "",
    val deviceKey: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

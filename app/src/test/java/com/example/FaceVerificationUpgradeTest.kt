package com.example

import com.example.data.faceverification.AiFaceAnalysisResult
import com.example.data.faceverification.FaceBiometricCryptoEngine
import com.example.data.faceverification.FaceBiometricIndexEntry
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated verification for Section 1 (Face Verification Upgrade):
 * - API-24-compatible AES-256-GCM + RFC 4648 Base64 encryption/decryption round-trip
 * - Clean first-time live scan reaches ApprovedFirstTime -> Verified
 * - Photo/screen spoofing & failed liveness are rejected with explicit reason
 * - Duplicate face across different accounts is blocked
 * - Already-verified account face change requires CEO approval (prevents bypass)
 */
class FaceVerificationUpgradeTest {

    private val sampleVector = listOf(
        0.42, 0.51, 0.37, 0.63, 0.48, 0.55, 0.44, 0.61,
        0.39, 0.52, 0.47, 0.58, 0.41, 0.54, 0.49, 0.57
    )

    @Test
    fun aes256GcmAndApi24Base64RoundTripSucceeds() {
        val uid = "user_pk_verified_001"
        val encrypted = FaceBiometricCryptoEngine.encryptDescriptor(uid, sampleVector)
        assertTrue(encrypted.ciphertextBase64.isNotBlank())
        assertTrue(encrypted.ivBase64.isNotBlank())
        assertEquals(64, encrypted.perceptualSignatureHash.length)

        val decrypted = FaceBiometricCryptoEngine.decryptDescriptor(
            ownerUid = uid,
            ciphertextBase64 = encrypted.ciphertextBase64,
            ivBase64 = encrypted.ivBase64
        )
        assertTrue(decrypted.contains("uid=$uid"))
        assertTrue(decrypted.contains("sig=${encrypted.perceptualSignatureHash}"))
    }

    @Test
    fun cleanFirstTimeScanReachesApprovedVerifiedDecision() {
        val ai = AiFaceAnalysisResult(
            samePersonMatch = true,
            faceMatchConfidence = 0.94,
            isRealLivePerson = true,
            livenessChallengePassed = true,
            livenessConfidence = 0.91,
            spoofRiskDetected = false,
            faceGeometryVector = sampleVector,
            summary = "Live face matched profile photo."
        )
        val decision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = ai,
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false)
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.ApprovedFirstTime)
        assertTrue(FaceBiometricCryptoEngine.isBlueTickActive(true, FaceVerificationStatus.VERIFIED.code))
        assertFalse(FaceBiometricCryptoEngine.isBlueTickActive(true, FaceVerificationStatus.PENDING_VERIFICATION.code))
    }

    @Test
    fun spoofOrPhotoReplayIsRejectedWithExplicitReason() {
        val spoofed = AiFaceAnalysisResult(
            samePersonMatch = true,
            faceMatchConfidence = 0.95,
            isRealLivePerson = false,
            livenessChallengePassed = false,
            livenessConfidence = 0.25,
            spoofRiskDetected = true,
            spoofReason = "Printed photo or phone screen glare detected.",
            faceGeometryVector = sampleVector
        )
        val decision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = spoofed,
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false)
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch)
        val rej = decision as FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch
        assertTrue(rej.reason.contains("screen", ignoreCase = true))
    }

    @Test
    fun duplicateFaceOnAnotherAccountIsBlocked() {
        val normalized = FaceBiometricCryptoEngine.normalizeGeometryVector(sampleVector)
        val hash = FaceBiometricCryptoEngine.computePerceptualSignatureHash(normalized)
        val existing = listOf(
            FaceBiometricIndexEntry(
                ownerUid = "owner_original_uid",
                ownerLalaId = "888111",
                ownerName = "Original Host",
                perceptualSignatureHash = hash,
                featureVectorSummary = normalized,
                active = true
            )
        )
        val dup = FaceBiometricCryptoEngine.detectDuplicateAcrossAccounts(
            candidateUid = "second_account_uid",
            candidateHash = hash,
            candidateVector = normalized,
            existingEntries = existing
        )
        assertTrue(dup.isDuplicate)
        assertEquals("owner_original_uid", dup.matchedUid)

        val ai = AiFaceAnalysisResult(
            samePersonMatch = true,
            faceMatchConfidence = 0.92,
            isRealLivePerson = true,
            livenessChallengePassed = true,
            livenessConfidence = 0.90,
            spoofRiskDetected = false,
            faceGeometryVector = sampleVector
        )
        val decision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = ai,
            duplicateCheck = dup
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RejectedDuplicate)
    }

    @Test
    fun alreadyVerifiedUserCannotBypassReplacementWithoutCeoApproval() {
        val ai = AiFaceAnalysisResult(
            samePersonMatch = true,
            faceMatchConfidence = 0.93,
            isRealLivePerson = true,
            livenessChallengePassed = true,
            livenessConfidence = 0.92,
            spoofRiskDetected = false,
            faceGeometryVector = sampleVector
        )
        val decision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.VERIFIED,
            isBlockedByCeo = false,
            hasExistingTemplate = true,
            isReplacementIntent = true,
            aiResult = ai,
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false)
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval)
        assertEquals(
            FaceRequestType.FACE_REPLACEMENT,
            (decision as FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval).requestType
        )
    }
}

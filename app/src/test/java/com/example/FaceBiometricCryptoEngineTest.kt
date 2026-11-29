package com.example

import com.example.data.faceverification.AiFaceAnalysisResult
import com.example.data.faceverification.FaceBiometricCryptoEngine
import com.example.data.faceverification.FaceBiometricIndexEntry
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceBiometricCryptoEngineTest {

    private val personAVector = listOf(
        0.42, 0.18, 0.18, 0.31, 0.24, 0.15, 0.34, 0.21,
        0.26, 0.11, 0.72, 0.78, 0.44, 0.46, 0.29, 0.52
    )

    private val personANearMatchVector = listOf(
        0.425, 0.178, 0.182, 0.312, 0.238, 0.153, 0.344, 0.208,
        0.258, 0.112, 0.718, 0.782, 0.443, 0.459, 0.291, 0.518
    )

    private val personBVector = listOf(
        0.58, 0.24, 0.25, 0.44, 0.38, 0.26, 0.49, 0.12,
        0.16, 0.19, 0.55, 0.61, 0.65, 0.62, 0.41, 0.34
    )

    @Test
    fun aes256GcmEncryptAndDecryptRoundTripSucceedsAndRejectsWrongOwner() {
        val encrypted = FaceBiometricCryptoEngine.encryptDescriptor("uid_alice", personAVector)
        assertEquals(64, encrypted.perceptualSignatureHash.length)
        assertTrue(encrypted.ciphertextBase64.isNotBlank())
        assertTrue(encrypted.ivBase64.isNotBlank())

        val decrypted = FaceBiometricCryptoEngine.decryptDescriptor(
            ownerUid = "uid_alice",
            ciphertextBase64 = encrypted.ciphertextBase64,
            ivBase64 = encrypted.ivBase64
        )
        assertTrue(decrypted.contains("uid=uid_alice"))
        assertTrue(decrypted.contains("sig=${encrypted.perceptualSignatureHash}"))

        // Attempting to decrypt with a different account UID MUST fail authentication tag verification
        val wrongOwnerResult = runCatching {
            FaceBiometricCryptoEngine.decryptDescriptor(
                ownerUid = "uid_attacker",
                ciphertextBase64 = encrypted.ciphertextBase64,
                ivBase64 = encrypted.ivBase64
            )
        }
        assertTrue(wrongOwnerResult.isFailure)
    }

    @Test
    fun oneFaceOneAccountDetectsDuplicateAcrossDifferentAccounts() {
        val aliceEncrypted = FaceBiometricCryptoEngine.encryptDescriptor("uid_alice", personAVector)
        val index = listOf(
            FaceBiometricIndexEntry(
                ownerUid = "uid_alice",
                ownerLalaId = "88001122",
                ownerName = "Alice",
                perceptualSignatureHash = aliceEncrypted.perceptualSignatureHash,
                featureVectorSummary = aliceEncrypted.normalizedVector,
                active = true
            )
        )

        // Same person trying to register a second account (`uid_alice_alt`) MUST be detected as duplicate
        val altEncrypted = FaceBiometricCryptoEngine.encryptDescriptor("uid_alice_alt", personANearMatchVector)
        val dupResult = FaceBiometricCryptoEngine.detectDuplicateAcrossAccounts(
            candidateUid = "uid_alice_alt",
            candidateHash = altEncrypted.perceptualSignatureHash,
            candidateVector = altEncrypted.normalizedVector,
            existingEntries = index
        )
        assertTrue(dupResult.isDuplicate)
        assertEquals("uid_alice", dupResult.matchedUid)
        assertEquals("88001122", dupResult.matchedLalaId)

        // Different person (`uid_bob`) MUST NOT be flagged as duplicate
        val bobEncrypted = FaceBiometricCryptoEngine.encryptDescriptor("uid_bob", personBVector)
        assertNotEquals(aliceEncrypted.perceptualSignatureHash, bobEncrypted.perceptualSignatureHash)
        val bobCheck = FaceBiometricCryptoEngine.detectDuplicateAcrossAccounts(
            candidateUid = "uid_bob",
            candidateHash = bobEncrypted.perceptualSignatureHash,
            candidateVector = bobEncrypted.normalizedVector,
            existingEntries = index
        )
        assertFalse(bobCheck.isDuplicate)
    }

    @Test
    fun duplicateDecisionReturnsExactRequiredMessageAndBlocksSelfApproval() {
        val aiOk = AiFaceAnalysisResult(
            isRealLivePerson = true,
            spoofRiskDetected = false,
            livenessChallengePassed = true,
            livenessConfidence = 0.94,
            samePersonMatch = true,
            faceMatchConfidence = 0.92,
            faceGeometryVector = personANearMatchVector,
            summary = "Live person verified."
        )
        val dup = FaceBiometricCryptoEngine.DuplicateCheckResult(
            isDuplicate = true,
            matchedUid = "uid_alice",
            matchedLalaId = "88001122",
            matchedName = "Alice",
            similarityScore = 0.98
        )
        val decision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = aiOk,
            duplicateCheck = dup
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RejectedDuplicate)
        val rejected = decision as FaceBiometricCryptoEngine.VerificationDecision.RejectedDuplicate
        assertEquals(
            "This face is already registered with another account.",
            rejected.message
        )
    }

    @Test
    fun faceReplacementAndBlockedAccountsRequireCeoApproval() {
        val aiOk = AiFaceAnalysisResult(
            isRealLivePerson = true,
            spoofRiskDetected = false,
            livenessChallengePassed = true,
            livenessConfidence = 0.95,
            samePersonMatch = true,
            faceMatchConfidence = 0.93,
            faceGeometryVector = personBVector,
            summary = "Valid live scan."
        )
        val cleanNoDup = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false)

        val replacementDecision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.VERIFIED,
            isBlockedByCeo = false,
            hasExistingTemplate = true,
            isReplacementIntent = true,
            aiResult = aiOk,
            duplicateCheck = cleanNoDup
        )
        assertTrue(replacementDecision is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval)
        assertEquals(
            FaceRequestType.FACE_REPLACEMENT,
            (replacementDecision as FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval).requestType
        )

        val blockedDecision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.REJECTED,
            isBlockedByCeo = true,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = aiOk,
            duplicateCheck = cleanNoDup
        )
        assertTrue(blockedDecision is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval)
        assertEquals(
            FaceRequestType.DUPLICATE_EXCEPTION,
            (blockedDecision as FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval).requestType
        )
    }

    @Test
    fun spoofDetectionRejectsFakePhotosAndBlueTickRequiresVerifiedStatus() {
        val spoofedAi = AiFaceAnalysisResult(
            isRealLivePerson = false,
            spoofRiskDetected = true,
            spoofReason = "Phone screen glare and bezel detected.",
            livenessChallengePassed = false,
            livenessConfidence = 0.12,
            samePersonMatch = true,
            faceMatchConfidence = 0.85,
            faceGeometryVector = personAVector
        )
        val decision = FaceBiometricCryptoEngine.evaluateVerification(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = spoofedAi,
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false)
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch)

        assertTrue(FaceBiometricCryptoEngine.isBlueTickActive(true, "verified"))
        assertFalse(FaceBiometricCryptoEngine.isBlueTickActive(true, "pending_verification"))
        assertFalse(FaceBiometricCryptoEngine.isBlueTickActive(true, "duplicate_detected"))
        assertFalse(FaceBiometricCryptoEngine.isBlueTickActive(false, "verified"))
    }
}

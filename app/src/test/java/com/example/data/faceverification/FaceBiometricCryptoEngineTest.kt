package com.example.data.faceverification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceBiometricCryptoEngineTest {

    private val baseVector = listOf(
        0.52, 0.48, 0.61, 0.39,
        0.70, 0.44, 0.55, 0.62,
        0.49, 0.58, 0.41, 0.66,
        0.53, 0.47, 0.59, 0.45
    )

    private val distinctVector = listOf(
        0.12, 0.88, 0.15, 0.85,
        0.20, 0.90, 0.10, 0.82,
        0.91, 0.14, 0.87, 0.11,
        0.84, 0.18, 0.22, 0.89
    )

    private fun cleanAiResult(
        vector: List<Double> = baseVector,
        faceCount: Int = 1,
        isLive: Boolean = true,
        spoof: Boolean = false
    ) = AiFaceAnalysisResult(
        samePersonMatch = true,
        faceMatchConfidence = 0.95,
        isRealLivePerson = isLive,
        livenessConfidence = 0.94,
        livenessChallengePassed = true,
        spoofRiskDetected = spoof,
        spoofReason = if (spoof) "Screen glare detected" else "",
        faceGeometryVector = vector,
        summary = "Clean live scan",
        faceCount = faceCount,
        qualityScore = 0.88,
        outcomeCode = "ok"
    )

    @Test
    fun `camera-only clean scan with autoApprove true approves immediately`() {
        val policy = FaceVerificationPolicy(autoApprove = true)
        val decision = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(),
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false),
            policy = policy,
            otherAccountsOnDeviceCount = 0,
            cameraOnlyMode = true
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.ApprovedFirstTime)
    }

    @Test
    fun `clean scan with autoApprove false routes to manual admin review`() {
        val policy = FaceVerificationPolicy(autoApprove = false)
        val decision = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(),
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false),
            policy = policy,
            otherAccountsOnDeviceCount = 0,
            cameraOnlyMode = true
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval)
    }

    @Test
    fun `two-threshold duplicate detection distinguishes definite duplicate vs possible match vs distinct`() {
        val normalizedBase = FaceBiometricCryptoEngine.normalizeGeometryVector(baseVector)
        val existing = listOf(
            FaceBiometricIndexEntry(
                id = "uid_existing",
                ownerUid = "uid_existing",
                ownerLalaId = "10042",
                ownerName = "Ali",
                perceptualSignatureHash = FaceBiometricCryptoEngine.computePerceptualSignatureHash(normalizedBase),
                featureVectorSummary = normalizedBase,
                active = true
            )
        )

        // Exact duplicate -> isDuplicate = true
        val dupRes = FaceBiometricCryptoEngine.detectDuplicateWithThresholds(
            candidateUid = "uid_new",
            candidateHash = FaceBiometricCryptoEngine.computePerceptualSignatureHash(normalizedBase),
            candidateVector = normalizedBase,
            existingEntries = existing,
            matchThreshold = 0.90,
            reviewThreshold = 0.80
        )
        assertTrue(dupRes.isDuplicate)
        assertEquals("10042", dupRes.matchedLalaId)
        assertTrue(dupRes.linkedMatches.isNotEmpty())

        // Distinct person -> neither duplicate nor possible match
        val normDistinct = FaceBiometricCryptoEngine.normalizeGeometryVector(distinctVector)
        val distinctRes = FaceBiometricCryptoEngine.detectDuplicateWithThresholds(
            candidateUid = "uid_other",
            candidateHash = FaceBiometricCryptoEngine.computePerceptualSignatureHash(normDistinct),
            candidateVector = normDistinct,
            existingEntries = existing,
            matchThreshold = 0.90,
            reviewThreshold = 0.80
        )
        assertFalse(distinctRes.isDuplicate)
        assertFalse(distinctRes.isPossibleMatch)
    }

    @Test
    fun `duplicateCanApply false blocks duplicate while true flags for admin review`() {
        val dupCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(
            isDuplicate = true,
            matchedUid = "uid_existing",
            matchedLalaId = "10042",
            matchedName = "Ali",
            similarityScore = 0.96,
            linkedMatches = listOf(
                FaceBiometricCryptoEngine.MatchedFaceLink("uid_existing", "10042", "Ali", 0.96)
            )
        )

        val blocked = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(),
            duplicateCheck = dupCheck,
            policy = FaceVerificationPolicy(duplicateCanApply = false, maxRolesPerFace = 1),
            otherAccountsOnDeviceCount = 0
        )
        assertTrue(blocked is FaceBiometricCryptoEngine.VerificationDecision.RejectedDuplicate)

        val flagged = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(),
            duplicateCheck = dupCheck,
            policy = FaceVerificationPolicy(duplicateCanApply = true, maxRolesPerFace = 1),
            otherAccountsOnDeviceCount = 0
        )
        assertTrue(flagged is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval)
    }

    @Test
    fun `device cap routes excess accounts on same device to admin review`() {
        val decision = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(),
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false),
            policy = FaceVerificationPolicy(maxAccountsPerDevice = 2),
            otherAccountsOnDeviceCount = 2
        )
        assertTrue(decision is FaceBiometricCryptoEngine.VerificationDecision.RequiresCeoApproval)
    }

    @Test
    fun `multi-face and spoof attempts are always rejected`() {
        val multiFace = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(faceCount = 2),
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false),
            policy = FaceVerificationPolicy()
        )
        assertTrue(multiFace is FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch)

        val spoof = FaceBiometricCryptoEngine.evaluateVerificationWithPolicy(
            currentStatus = FaceVerificationStatus.PENDING_VERIFICATION,
            isBlockedByCeo = false,
            hasExistingTemplate = false,
            isReplacementIntent = false,
            aiResult = cleanAiResult(isLive = false, spoof = true),
            duplicateCheck = FaceBiometricCryptoEngine.DuplicateCheckResult(isDuplicate = false),
            policy = FaceVerificationPolicy()
        )
        assertTrue(spoof is FaceBiometricCryptoEngine.VerificationDecision.RejectedSpoofOrMismatch)
    }

    @Test
    fun `visibility policy always allows CEO and restricts unauthorized roles`() {
        val policy = FaceVerificationPolicy(visibilityRoleIds = listOf("ceo", "super_admin"))
        assertTrue(policy.canRoleViewFaceImages(isCeo = true, staffRoleCode = null))
        assertTrue(policy.canRoleViewFaceImages(isCeo = false, staffRoleCode = "super_admin"))
        assertFalse(policy.canRoleViewFaceImages(isCeo = false, staffRoleCode = "moderator"))
        assertFalse(policy.canRoleViewFaceImages(isCeo = false, staffRoleCode = null))
    }
}

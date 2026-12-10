package com.example.data.live

import com.example.data.UserProfile
import com.example.ui.components.formatVideoDurationMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoLiveReadinessGateTest {

    private fun baseProfile(
        blueTickVerified: Boolean = false,
        faceVerificationStatus: String = "pending_verification",
        avatarUri: String? = null,
        coverUri: String? = null
    ) = UserProfile(
        id = "host_1",
        userId = "host_1",
        displayName = "Host One",
        blueTickVerified = blueTickVerified,
        faceVerificationStatus = faceVerificationStatus,
        avatarUri = avatarUri,
        coverUri = coverUri
    )

    @Test
    fun allowsNewlyRegisteredUserToGoLiveByDefault() {
        val freshUser = baseProfile(
            blueTickVerified = false,
            faceVerificationStatus = "none",
            avatarUri = null,
            coverUri = null
        )
        val result = GoLiveReadinessGate.evaluate(profile = freshUser, selectedCoverUri = null)
        assertTrue(result.canGoLive)
        assertEquals(0, result.requiredCount)
        assertTrue(result.missingRequirements.isEmpty())
        assertNull(result.blockingMessage)
    }

    @Test
    fun blocksWhenProfileIsNullAndAdminRequirementsEnabled() {
        val result = GoLiveReadinessGate.evaluate(
            profile = null,
            selectedCoverUri = null,
            requireFaceVerification = true,
            requireProfileAndCover = true,
            requireCoverPhoto = true
        )
        assertFalse(result.canGoLive)
        assertEquals(0, result.completedCount)
        assertEquals(listOf("Face Verification", "Profile Photo", "Live Cover Photo"), result.missingRequirements)
        assertNotNull(result.blockingMessage)
    }

    @Test
    fun blocksWhenFaceVerificationMissingEvenIfPhotosPresent() {
        val profile = baseProfile(
            blueTickVerified = false,
            faceVerificationStatus = "pending",
            avatarUri = "https://example.com/avatar.jpg",
            coverUri = "https://example.com/cover.jpg"
        )
        val result = GoLiveReadinessGate.evaluate(
            profile = profile,
            selectedCoverUri = profile.coverUri,
            requireFaceVerification = true,
            requireProfileAndCover = true,
            requireCoverPhoto = true
        )
        assertFalse(result.canGoLive)
        assertFalse(result.hasFaceVerification)
        assertTrue(result.hasProfilePhoto)
        assertTrue(result.hasCoverPhoto)
        assertEquals(2, result.completedCount)
        assertEquals(listOf("Face Verification"), result.missingRequirements)
    }

    @Test
    fun blocksWhenProfilePhotoMissingEvenIfFaceAndCoverPresent() {
        val profile = baseProfile(
            blueTickVerified = true,
            faceVerificationStatus = "verified",
            avatarUri = "   ",
            coverUri = "https://example.com/cover.jpg"
        )
        val result = GoLiveReadinessGate.evaluate(
            profile = profile,
            selectedCoverUri = profile.coverUri,
            requireFaceVerification = true,
            requireProfileAndCover = true,
            requireCoverPhoto = true
        )
        assertFalse(result.canGoLive)
        assertTrue(result.hasFaceVerification)
        assertFalse(result.hasProfilePhoto)
        assertTrue(result.hasCoverPhoto)
        assertEquals(listOf("Profile Photo"), result.missingRequirements)
    }

    @Test
    fun blocksWhenCoverPhotoMissingEvenIfFaceAndAvatarPresent() {
        val profile = baseProfile(
            blueTickVerified = true,
            faceVerificationStatus = "verified",
            avatarUri = "https://example.com/avatar.jpg",
            coverUri = null
        )
        val result = GoLiveReadinessGate.evaluate(
            profile = profile,
            selectedCoverUri = "",
            requireFaceVerification = true,
            requireProfileAndCover = true,
            requireCoverPhoto = true
        )
        assertFalse(result.canGoLive)
        assertTrue(result.hasFaceVerification)
        assertTrue(result.hasProfilePhoto)
        assertFalse(result.hasCoverPhoto)
        assertEquals(listOf("Live Cover Photo"), result.missingRequirements)
    }

    @Test
    fun allowsGoLiveWhenAllThreeRequirementsAreSatisfied() {
        val profile = baseProfile(
            blueTickVerified = true,
            faceVerificationStatus = "verified",
            avatarUri = "https://example.com/avatar.jpg",
            coverUri = null
        )
        val result = GoLiveReadinessGate.evaluate(
            profile = profile,
            selectedCoverUri = "https://example.com/live_cover.jpg",
            requireFaceVerification = true,
            requireProfileAndCover = true,
            requireCoverPhoto = true
        )
        assertTrue(result.canGoLive)
        assertEquals(3, result.completedCount)
        assertTrue(result.missingRequirements.isEmpty())
        assertNull(result.blockingMessage)
    }

    @Test
    fun formatsVideoDurationCorrectly() {
        assertEquals("", formatVideoDurationMs(0L))
        assertEquals("0:09", formatVideoDurationMs(9_000L))
        assertEquals("1:05", formatVideoDurationMs(65_000L))
        assertEquals("62:03", formatVideoDurationMs(3_723_000L))
    }
}

package com.example.data.live

import com.example.data.UserProfile

/**
 * Dynamic, Admin-controlled pre-broadcast readiness gate for LALA LIVE.
 *
 * Both Face Verification and Profile/Cover requirements are controlled live from the
 * Admin Panel (`appSettings/global`). When turned OFF (default), hosts can turn Live ON
 * directly without being blocked by face verification.
 */
data class GoLiveReadinessResult(
    val hasFaceVerification: Boolean,
    val hasProfilePhoto: Boolean,
    val hasCoverPhoto: Boolean,
    val faceVerificationRequired: Boolean = false,
    val profileAndCoverRequired: Boolean = false,
    val coverPhotoRequired: Boolean = false
) {
    val effectiveCoverRequired: Boolean
        get() = coverPhotoRequired || profileAndCoverRequired

    val canGoLive: Boolean
        get() = (!faceVerificationRequired || hasFaceVerification) &&
            (!profileAndCoverRequired || hasProfilePhoto) &&
            (!effectiveCoverRequired || hasCoverPhoto)

    val requiredCount: Int
        get() = (if (faceVerificationRequired) 1 else 0) +
            (if (profileAndCoverRequired) 1 else 0) +
            (if (effectiveCoverRequired) 1 else 0)

    val completedCount: Int
        get() = (if (faceVerificationRequired && hasFaceVerification) 1 else 0) +
            (if (profileAndCoverRequired && hasProfilePhoto) 1 else 0) +
            (if (effectiveCoverRequired && hasCoverPhoto) 1 else 0)

    val missingRequirements: List<String>
        get() = buildList {
            if (faceVerificationRequired && !hasFaceVerification) add("Face Verification")
            if (profileAndCoverRequired && !hasProfilePhoto) add("Profile Photo")
            if (effectiveCoverRequired && !hasCoverPhoto) add("Live Cover Photo")
        }

    val blockingMessage: String?
        get() = when {
            canGoLive -> null
            missingRequirements.size == 1 && missingRequirements.first() == "Live Cover Photo" ->
                "Please upload or select a Live Cover Photo before starting your live stream."
            else -> "Complete required setup before going live: ${missingRequirements.joinToString(", ")}."
        }
}

object GoLiveReadinessGate {
    /**
     * Evaluates whether [profile] with [selectedCoverUri] satisfies the currently active
     * Go Live requirements (mandatory cover photo plus any Admin-configured requirements).
     */
    fun evaluate(
        profile: UserProfile?,
        selectedCoverUri: String?,
        requireFaceVerification: Boolean = false,
        requireProfileAndCover: Boolean = false,
        requireCoverPhoto: Boolean = false
    ): GoLiveReadinessResult {
        val hasFace = profile?.hasActiveBlueTick() == true
        val hasAvatar = !profile?.avatarUri.isNullOrBlank()
        val hasCover = !selectedCoverUri.isNullOrBlank() || !profile?.coverUri.isNullOrBlank()
        return GoLiveReadinessResult(
            hasFaceVerification = hasFace,
            hasProfilePhoto = hasAvatar,
            hasCoverPhoto = hasCover,
            faceVerificationRequired = requireFaceVerification,
            profileAndCoverRequired = requireProfileAndCover,
            coverPhotoRequired = requireCoverPhoto
        )
    }
}

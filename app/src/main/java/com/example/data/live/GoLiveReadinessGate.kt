package com.example.data.live

import com.example.data.UserProfile

/**
 * Mandatory pre-broadcast verification gate for LALA LIVE.
 *
 * No user can turn ON Live Video or Party Live until ALL 3 requirements are satisfied:
 * 1. Face Verification is completed (active Face Verified + Blue Tick).
 * 2. Profile Photo (avatar) is uploaded.
 * 3. Live Cover Photo is uploaded/selected.
 */
data class GoLiveReadinessResult(
    val hasFaceVerification: Boolean,
    val hasProfilePhoto: Boolean,
    val hasCoverPhoto: Boolean
) {
    val canGoLive: Boolean
        get() = hasFaceVerification && hasProfilePhoto && hasCoverPhoto

    val completedCount: Int
        get() = listOf(hasFaceVerification, hasProfilePhoto, hasCoverPhoto).count { it }

    val missingRequirements: List<String>
        get() = buildList {
            if (!hasFaceVerification) add("Face Verification")
            if (!hasProfilePhoto) add("Profile Photo")
            if (!hasCoverPhoto) add("Live Cover Photo")
        }

    val blockingMessage: String?
        get() = if (canGoLive) {
            null
        } else {
            "Complete required setup before going live: ${missingRequirements.joinToString(", ")}."
        }
}

object GoLiveReadinessGate {
    /**
     * Evaluates whether [profile] with the currently selected [selectedCoverUri] meets all
     * mandatory Go Live requirements.
     *
     * Note: [selectedCoverUri] must be a dedicated cover image (or existing `profile.coverUri`),
     * NOT an empty/blank string and NOT silently substituted by `avatarUri`.
     */
    fun evaluate(profile: UserProfile?, selectedCoverUri: String?): GoLiveReadinessResult {
        val hasFace = profile?.hasActiveBlueTick() == true
        val hasAvatar = !profile?.avatarUri.isNullOrBlank()
        val hasCover = !selectedCoverUri.isNullOrBlank() || !profile?.coverUri.isNullOrBlank()
        return GoLiveReadinessResult(
            hasFaceVerification = hasFace,
            hasProfilePhoto = hasAvatar,
            hasCoverPhoto = hasCover
        )
    }
}

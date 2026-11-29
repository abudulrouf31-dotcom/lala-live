package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.faceverification.FaceBiometricCryptoEngine
import com.example.data.faceverification.FaceVerificationStatus

object FaceVerificationPalette {
    val VerifiedBlue = Color(0xFF1D9BF0)
    val VerifiedBlueDeep = Color(0xFF0C63E4)
    val VerifiedBlueSurface = Color(0xFFEAF5FF)
    val EmeraldOk = Color(0xFF10B981)
    val WarningAmber = Color(0xFFF59E0B)
    val DangerRed = Color(0xFFEF4444)
    val CeoGold = Color(0xFFD4AF37)
    val NeutralSlate = Color(0xFF64748B)
}

/**
 * Official Blue Tick Verification Badge displayed next to verified user names & IDs
 * across profiles, host cards, agency directories, search results, and live rooms.
 * Automatically visible ONLY when both `blueTickVerified == true` AND `faceVerificationStatus == "verified"`.
 */
@Composable
fun BlueTickBadge(
    blueTickVerified: Boolean,
    faceVerificationStatus: String?,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    showLabel: Boolean = false
) {
    if (!FaceBiometricCryptoEngine.isBlueTickActive(blueTickVerified, faceVerificationStatus)) return

    if (showLabel) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = FaceVerificationPalette.VerifiedBlue.copy(alpha = 0.14f),
            border = BorderStroke(0.9.dp, FaceVerificationPalette.VerifiedBlue.copy(alpha = 0.55f)),
            modifier = modifier.testTag("blue_tick_verified_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = "Face Verified Blue Tick",
                    tint = FaceVerificationPalette.VerifiedBlue,
                    modifier = Modifier.size(size)
                )
                Text(
                    text = FaceVerificationStatus.VERIFIED.displayLabel,
                    color = FaceVerificationPalette.VerifiedBlueDeep,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    } else {
        Icon(
            imageVector = Icons.Default.Verified,
            contentDescription = "Face Verified Blue Tick",
            tint = FaceVerificationPalette.VerifiedBlue,
            modifier = modifier
                .size(size)
                .testTag("blue_tick_verified_icon")
        )
    }
}

/**
 * Compact status chip displaying the exact canonical Face Verification Status on a User ID.
 */
@Composable
fun FaceVerificationStatusChip(
    statusCode: String?,
    blueTickVerified: Boolean = false,
    darkSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    val status = FaceVerificationStatus.fromCode(statusCode)
    val (accent, icon) = when (status) {
        FaceVerificationStatus.VERIFIED ->
            if (blueTickVerified) FaceVerificationPalette.VerifiedBlue to Icons.Default.Verified
            else FaceVerificationPalette.EmeraldOk to Icons.Default.Verified
        FaceVerificationStatus.PROCESSING ->
            Color(0xFF7C3AED) to Icons.Default.HourglassTop
        FaceVerificationStatus.CEO_APPROVAL_REQUIRED ->
            FaceVerificationPalette.CeoGold to Icons.Default.Security
        FaceVerificationStatus.DUPLICATE_DETECTED ->
            FaceVerificationPalette.DangerRed to Icons.Default.WarningAmber
        FaceVerificationStatus.REJECTED ->
            FaceVerificationPalette.DangerRed to Icons.Default.GppBad
        FaceVerificationStatus.PENDING_VERIFICATION ->
            FaceVerificationPalette.WarningAmber to Icons.Default.FaceRetouchingNatural
    }

    val containerColor = if (darkSurface) accent.copy(alpha = 0.16f) else accent.copy(alpha = 0.12f)
    val textColor = if (darkSurface) {
        if (status == FaceVerificationStatus.VERIFIED) Color(0xFF7DD3FC) else accent
    } else {
        when (status) {
            FaceVerificationStatus.VERIFIED -> FaceVerificationPalette.VerifiedBlueDeep
            FaceVerificationStatus.CEO_APPROVAL_REQUIRED -> Color(0xFF92690A)
            FaceVerificationStatus.PENDING_VERIFICATION -> Color(0xFFB45309)
            else -> accent
        }
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(0.9.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier.testTag("face_verification_status_chip_${status.code}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.displayLabel,
                tint = textColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = status.displayLabel,
                color = textColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Prominent Face Verification & Blue Tick Identity Strip rendered on the user's Profile screen.
 * Shows the current exact verification status and opens the live AI Face Verification screen.
 */
@Composable
fun FaceVerificationProfileBanner(
    statusCode: String?,
    blueTickVerified: Boolean,
    faceRegistrationBlocked: Boolean,
    onOpenFaceVerification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = FaceVerificationStatus.fromCode(statusCode)
    val isVerified = FaceBiometricCryptoEngine.isBlueTickActive(blueTickVerified, statusCode)

    val (accent, subtitle, ctaLabel) = when {
        isVerified -> Triple(
            FaceVerificationPalette.VerifiedBlue,
            "Blue Tick active on your profile & ID • One Face – One Account protected",
            "Manage"
        )
        faceRegistrationBlocked || status == FaceVerificationStatus.REJECTED -> Triple(
            FaceVerificationPalette.DangerRed,
            "Face registration rejected by CEO • Appeal requires CEO approval",
            "Review"
        )
        status == FaceVerificationStatus.DUPLICATE_DETECTED -> Triple(
            FaceVerificationPalette.DangerRed,
            "This face is already registered with another account.",
            "Details"
        )
        status == FaceVerificationStatus.CEO_APPROVAL_REQUIRED -> Triple(
            FaceVerificationPalette.CeoGold,
            "Submitted to CEO Admin Panel — awaiting manual decision",
            "Status"
        )
        status == FaceVerificationStatus.PROCESSING -> Triple(
            Color(0xFF7C3AED),
            "AI liveness & facial match check in progress",
            "View"
        )
        else -> Triple(
            FaceVerificationPalette.VerifiedBlue,
            "Upload your real photo & complete live face scan to unlock your Blue Tick",
            "Verify Now"
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenFaceVerification)
            .testTag("profile_face_verification_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.08f), Color.White)
                    )
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVerified) Icons.Default.Verified else Icons.Default.FaceRetouchingNatural,
                    contentDescription = status.displayLabel,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Identity Verification",
                        color = LalaLuxuryColors.InkPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    FaceVerificationStatusChip(
                        statusCode = status.code,
                        blueTickVerified = blueTickVerified
                    )
                }
                Text(
                    text = subtitle,
                    color = LalaLuxuryColors.InkMuted,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accent,
                modifier = Modifier.testTag("profile_face_verification_cta")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = ctaLabel,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

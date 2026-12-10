package com.example.data.level

import kotlin.math.min

/**
 * LALA LIVE — Dedicated Streaming Level System (Level 1–25).
 *
 * Strictly SEPARATE from User Level (1–100) and Paid VIP (1–10):
 * - Advances ONLY from verified, active, heartbeat-confirmed live streaming activity.
 * - Rejects fake streaming time, background-only abuse, disconnected sessions, and duplicate session claims.
 * - Never mutates user coins, points, or agency commission formulas.
 *
 * Visual Tiers:
 * - Level 1–5: Soft Pastel Mint & Pearl
 * - Level 6–10: Electric Blue & Cyan
 * - Level 11–15: Royal Purple & Violet
 * - Level 16–20: Radiant Gold & Amber Orange
 * - Level 21–25: Diamond, Ruby & Legendary Obsidian
 */

const val MIN_STREAMING_LEVEL = 1
const val MAX_STREAMING_LEVEL = 25

enum class StreamingLevelTier(
    val id: String,
    val displayName: String,
    val minLevel: Int,
    val maxLevel: Int,
    val primaryHex: Long,
    val secondaryHex: Long,
    val borderHex: Long,
    val accentHex: Long
) {
    SOFT_START(
        id = "soft_start",
        displayName = "Rising Broadcaster",
        minLevel = 1,
        maxLevel = 5,
        primaryHex = 0xFF64748B,
        secondaryHex = 0xFF94A3B8,
        borderHex = 0xFFE2E8F0,
        accentHex = 0xFFCBD5E1
    ),
    BLUE_CYAN(
        id = "blue_cyan",
        displayName = "Azure Streamer",
        minLevel = 6,
        maxLevel = 10,
        primaryHex = 0xFF0284C7,
        secondaryHex = 0xFF22D3EE,
        borderHex = 0xFFBAE6FD,
        accentHex = 0xFF38BDF8
    ),
    PURPLE_VIOLET(
        id = "purple_violet",
        displayName = "Violet Virtuoso",
        minLevel = 11,
        maxLevel = 15,
        primaryHex = 0xFF6D28D9,
        secondaryHex = 0xFFA855F7,
        borderHex = 0xFFE9D5FF,
        accentHex = 0xFFC084FC
    ),
    GOLD_ORANGE(
        id = "gold_orange",
        displayName = "Solar Headliner",
        minLevel = 16,
        maxLevel = 20,
        primaryHex = 0xFFD97706,
        secondaryHex = 0xFFFB923C,
        borderHex = 0xFFFEF08A,
        accentHex = 0xFFFACC15
    ),
    DIAMOND_RUBY_LEGEND(
        id = "diamond_ruby_legend",
        displayName = "Diamond Ruby Legend",
        minLevel = 21,
        maxLevel = 25,
        primaryHex = 0xFF881337,
        secondaryHex = 0xFF06B6D4,
        borderHex = 0xFFFFD700,
        accentHex = 0xFFF43F5E
    )
}

data class StreamingLevelSnapshot(
    val level: Int,
    val streamingXp: Long,
    val currentLevelThresholdXp: Long,
    val nextLevelThresholdXp: Long?,
    val remainingXpToNext: Long,
    val progressFraction: Float,
    val isMaxLevel: Boolean,
    val tier: StreamingLevelTier,
    val badgeTitle: String
)

data class StreamingSessionXpEvaluation(
    val accepted: Boolean,
    val awardedXp: Long,
    val validMinutesCredited: Int,
    val reason: String,
    val previousLevel: Int,
    val newLevel: Int,
    val leveledUp: Boolean,
    val newTotalXp: Long
)

object StreamingLevelEngine {

    /** Minimum active verified broadcast duration (seconds) required to earn Streaming XP. */
    const val MIN_VALID_SESSION_SECONDS = 60

    /** Hard cap per single session to prevent fake-duration or AFK clock manipulation. */
    const val MAX_CREDITABLE_SECONDS_PER_SESSION = 6 * 3600 // 6 hours max per continuous session

    /** XP awarded per verified active streaming minute. */
    const val XP_PER_ACTIVE_MINUTE = 10L

    /** Bonus XP per 100 verified live room gift points received (capped per session). */
    const val MAX_ENGAGEMENT_BONUS_XP_PER_SESSION = 1_500L

    /** Monotonic 25-level Streaming XP curve: 150 * (level - 1)^2 */
    fun thresholdForLevel(level: Int): Long {
        val clamped = level.coerceIn(MIN_STREAMING_LEVEL, MAX_STREAMING_LEVEL)
        val delta = (clamped - 1).toLong()
        return 150L * delta * delta
    }

    val allThresholds: List<Long> = (MIN_STREAMING_LEVEL..MAX_STREAMING_LEVEL).map { thresholdForLevel(it) }

    fun tierForLevel(level: Int): StreamingLevelTier {
        val clamped = level.coerceIn(MIN_STREAMING_LEVEL, MAX_STREAMING_LEVEL)
        return StreamingLevelTier.entries.first { clamped in it.minLevel..it.maxLevel }
    }

    fun badgeTitleForLevel(level: Int): String {
        val clamped = level.coerceIn(MIN_STREAMING_LEVEL, MAX_STREAMING_LEVEL)
        val tier = tierForLevel(clamped)
        if (clamped == 25) return "Supreme Stage Legend 25"
        val sub = clamped - tier.minLevel + 1
        val roman = listOf("I", "II", "III", "IV", "V").getOrElse(sub - 1) { "$sub" }
        return "${tier.displayName} $roman"
    }

    fun calculateProgress(streamingXp: Long): StreamingLevelSnapshot {
        val safeXp = streamingXp.coerceAtLeast(0L)
        var lvl = MIN_STREAMING_LEVEL
        for (i in allThresholds.indices) {
            if (safeXp >= allThresholds[i]) lvl = i + 1 else break
        }
        val isMax = lvl >= MAX_STREAMING_LEVEL
        val cur = allThresholds[lvl - 1]
        val next = if (isMax) null else allThresholds[lvl]
        val remaining = if (next == null) 0L else (next - safeXp).coerceAtLeast(0L)
        val progress = if (next == null) {
            1f
        } else {
            ((safeXp - cur).toDouble() / (next - cur).coerceAtLeast(1L).toDouble())
                .toFloat()
                .coerceIn(0f, 1f)
        }
        return StreamingLevelSnapshot(
            level = lvl,
            streamingXp = safeXp,
            currentLevelThresholdXp = cur,
            nextLevelThresholdXp = next,
            remainingXpToNext = remaining,
            progressFraction = progress,
            isMaxLevel = isMax,
            tier = tierForLevel(lvl),
            badgeTitle = badgeTitleForLevel(lvl)
        )
    }

    /**
     * Evaluates a completed live session for verified Streaming XP.
     *
     * Anti-abuse protections:
     * - Rejects blank or already-claimed sessionId (prevents replay/duplicate rewards).
     * - Rejects disconnected/abrupt sessions under 60 seconds.
     * - Rejects sessions with fewer heartbeats than expected for their claimed duration
     *   (prevents background-frozen or tampered local timers!).
     * - Caps per-session duration & engagement bonus.
     */
    fun evaluateCompletedLiveSession(
        currentStreamingXp: Long,
        processedSessionIds: Set<String>,
        sessionId: String,
        durationSeconds: Int,
        verifiedHeartbeatsCount: Int,
        peakViewers: Int,
        giftPointsReceived: Int,
        wasBackgroundedOnly: Boolean = false
    ): StreamingSessionXpEvaluation {
        val before = calculateProgress(currentStreamingXp)
        if (sessionId.isBlank()) {
            return StreamingSessionXpEvaluation(false, 0L, 0, "Missing broadcast session ID", before.level, before.level, false, before.streamingXp)
        }
        if (sessionId in processedSessionIds) {
            return StreamingSessionXpEvaluation(false, 0L, 0, "Session $sessionId already credited", before.level, before.level, false, before.streamingXp)
        }
        if (wasBackgroundedOnly) {
            return StreamingSessionXpEvaluation(false, 0L, 0, "Background-only sessions do not qualify for Streaming XP", before.level, before.level, false, before.streamingXp)
        }
        if (durationSeconds < MIN_VALID_SESSION_SECONDS) {
            return StreamingSessionXpEvaluation(false, 0L, 0, "Stream must last at least 1 minute to earn Streaming XP", before.level, before.level, false, before.streamingXp)
        }
        // Require at least 1 valid heartbeat per 60s of claimed duration (anti-clock-tamper)
        val minExpectedHeartbeats = (durationSeconds / 60).coerceAtLeast(1)
        if (verifiedHeartbeatsCount < minExpectedHeartbeats) {
            return StreamingSessionXpEvaluation(
                false, 0L, 0,
                "Insufficient live heartbeats ($verifiedHeartbeatsCount < $minExpectedHeartbeats) for verified streaming credit",
                before.level, before.level, false, before.streamingXp
            )
        }

        val cappedSeconds = durationSeconds.coerceIn(MIN_VALID_SESSION_SECONDS, MAX_CREDITABLE_SECONDS_PER_SESSION)
        val validMinutes = cappedSeconds / 60
        val durationXp = validMinutes.toLong() * XP_PER_ACTIVE_MINUTE
        val viewerBonusXp = min(200L, peakViewers.coerceAtLeast(0).toLong() * 5L)
        // Strict LALA LIVE rule: Gifts NEVER increase Streaming Level (only verified live broadcast activity counts).
        @Suppress("UNUSED_VARIABLE")
        val ignoredGiftPoints = giftPointsReceived
        val totalAwarded = durationXp + viewerBonusXp
        val updatedXp = before.streamingXp + totalAwarded
        val after = calculateProgress(updatedXp)

        return StreamingSessionXpEvaluation(
            accepted = true,
            awardedXp = totalAwarded,
            validMinutesCredited = validMinutes,
            reason = "Credited +$totalAwarded Streaming XP (${validMinutes}m verified live)",
            previousLevel = before.level,
            newLevel = after.level,
            leveledUp = after.level > before.level,
            newTotalXp = updatedXp
        )
    }
}

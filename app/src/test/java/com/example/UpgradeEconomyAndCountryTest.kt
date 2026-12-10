package com.example

import com.example.data.CountryCatalog
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.StreamingLevelEngine
import com.example.ui.components.PremiumLuxuryStoreCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated verification for Sections 3, 7, 10, and 11:
 * - Strict separation between Streaming Level (live hosting only) and Wealth Level (gifting only)
 * - Global CountryCatalog (All Countries + 100+ world countries, flags, country-filtered payout methods)
 * - Premium 3D Store Catalog (12 original frames + 6 original entry effects)
 */
class UpgradeEconomyAndCountryTest {

    @Test
    fun streamingLevelIgnoresGiftsAndOnlyCountsVerifiedLiveActivity() {
        val noGiftEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 0L,
            processedSessionIds = emptySet(),
            sessionId = "room_session_1",
            durationSeconds = 1200, // 20 mins
            verifiedHeartbeatsCount = 20,
            peakViewers = 10,
            giftPointsReceived = 0
        )
        val hugeGiftEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 0L,
            processedSessionIds = emptySet(),
            sessionId = "room_session_2",
            durationSeconds = 1200, // 20 mins
            verifiedHeartbeatsCount = 20,
            peakViewers = 10,
            giftPointsReceived = 500_000 // Must NEVER increase Streaming Level XP!
        )
        assertTrue(noGiftEval.accepted)
        assertTrue(hugeGiftEval.accepted)
        assertEquals(
            "Gifts must NEVER increase Streaming Level XP",
            noGiftEval.awardedXp,
            hugeGiftEval.awardedXp
        )
    }

    @Test
    fun wealthLevelIncreasesFromVerifiedGiftingOnly() {
        val thresholds = LevelProgressionEngine.generateDefaultThresholds()
        val lvStart = LevelProgressionEngine.calculateProgress(0L, thresholds)
        val lvAfterGifting = LevelProgressionEngine.calculateProgress(50_000L, thresholds)
        assertEquals(1, lvStart.level)
        assertTrue("Verified gifting coins must advance Wealth Level", lvAfterGifting.level > lvStart.level)
    }

    @Test
    fun countryCatalogSupportsAllWorldCountriesAndStrictCountryPayoutFiltering() {
        assertTrue("Catalog must contain 100+ world countries", CountryCatalog.allCountries.size >= 100)
        assertTrue(CountryCatalog.matchesFilter("PK", "ALL"))
        assertTrue(CountryCatalog.matchesFilter("Pakistan", "PK"))
        assertFalse(CountryCatalog.matchesFilter("India", "PK"))

        val pk = CountryCatalog.findByCodeOrName("Pakistan")!!
        assertEquals("PK", pk.isoCode)
        assertEquals("🇵🇰", pk.flag)
        val pkMethods = pk.defaultPayoutMethods
        assertTrue(pkMethods.any { it.contains("JazzCash", ignoreCase = true) })
        assertTrue(pkMethods.any { it.contains("EasyPaisa", ignoreCase = true) })
        assertFalse("Pakistan users must NOT see India UPI", pkMethods.any { it.contains("UPI", ignoreCase = true) })

        val indiaMethods = CountryCatalog.findByCodeOrName("IN")!!.defaultPayoutMethods
        assertTrue(indiaMethods.any { it.contains("UPI", ignoreCase = true) })
        assertFalse("India users must NOT see JazzCash", indiaMethods.any { it.contains("JazzCash", ignoreCase = true) })

        val bdMethods = CountryCatalog.findByCodeOrName("BD")!!.defaultPayoutMethods
        assertTrue(bdMethods.any { it.contains("bKash", ignoreCase = true) })
        assertTrue(bdMethods.any { it.contains("Nagad", ignoreCase = true) })
    }

    @Test
    fun premiumStoreIncludesTwelveOriginalFramesAndSixOriginalEntryEffects() {
        val builtIn = PremiumLuxuryStoreCatalog.mergeWithBuiltinLuxury(emptyList())
        val frames = PremiumLuxuryStoreCatalog.originalFrames
        val entries = PremiumLuxuryStoreCatalog.originalEntryEffects
        assertTrue("Store must include at least 12 original luxury frames", frames.size >= 12)
        assertTrue("Store must include at least 6 original 3D VIP entry effects", entries.size >= 6)
        assertTrue(
            "All built-in luxury cosmetics must use unique itemIds",
            builtIn.map { it.itemId }.toSet().size == builtIn.size
        )
    }
}

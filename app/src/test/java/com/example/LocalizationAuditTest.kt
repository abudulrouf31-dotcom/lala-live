package com.example

import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LalaLocalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated missing-translation & RTL audit for Section 12 (Complete 12-Language Localization).
 * Guarantees zero blank/untranslated keys across all 12 supported languages and exact RTL flags.
 */
class LocalizationAuditTest {

    @Test
    fun allTwelveRequiredLanguagesAreRegisteredWithCorrectRtlFlags() {
        assertEquals(12, AppLanguage.entries.size)
        val expectedCodes = setOf("en", "ur", "ar", "zh", "bn", "hi", "tr", "id", "fr", "es", "pt", "ru")
        assertEquals(expectedCodes, AppLanguage.entries.map { it.code }.toSet())

        for (lang in AppLanguage.entries) {
            if (lang == AppLanguage.URDU || lang == AppLanguage.ARABIC) {
                assertTrue("${lang.englishName} MUST have isRtl=true", lang.isRtl)
            } else {
                assertFalse("${lang.englishName} must have isRtl=false", lang.isRtl)
            }
        }
    }

    @Test
    fun zeroMissingOrBlankTranslationsAcrossAllTwelveLanguages() {
        val enMap = LalaLocalization.stringsFor(AppLanguage.ENGLISH).toKeyMap()
        assertTrue("English dictionary should contain at least 100 UI keys", enMap.size >= 100)

        for (lang in AppLanguage.entries) {
            val map = LalaLocalization.stringsFor(lang).toKeyMap()
            assertEquals("Key count mismatch for ${lang.englishName}", enMap.size, map.size)
            for ((key, value) in map) {
                assertTrue(
                    "Missing/blank translation for key '$key' in ${lang.englishName} (${lang.code})",
                    value.isNotBlank()
                )
            }
        }

        // Verify non-English languages actually translate core navigation tabs (not English fallback copy-paste)
        val ur = LalaLocalization.stringsFor(AppLanguage.URDU)
        assertEquals("لائیو", ur.tabLive)
        assertEquals("سیٹنگز", ur.settings)

        val ar = LalaLocalization.stringsFor(AppLanguage.ARABIC)
        assertEquals("مباشر", ar.tabLive)
        assertEquals("الإعدادات", ar.settings)

        val zh = LalaLocalization.stringsFor(AppLanguage.CHINESE)
        assertEquals("直播", zh.tabLive)
        assertEquals("设置", zh.settings)
    }

    @Test
    fun dynamicBackendStatusesTranslateCleanlyPerLocale() {
        val ur = LalaLocalization.stringsFor(AppLanguage.URDU)
        assertEquals(ur.verified, LalaLocalization.translateDynamicStatus("verified", ur))
        assertEquals(ur.momentGift, LalaLocalization.translateDynamicStatus("moment_gift", ur))

        val formatted = LalaLocalization.formatCurrency(1250.5, "PKR", AppLanguage.ENGLISH)
        assertTrue(formatted.startsWith("PKR "))
    }
}

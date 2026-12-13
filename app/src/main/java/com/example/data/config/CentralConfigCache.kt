package com.example.data.config

import android.content.Context
import com.example.data.AppSettings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent local configuration cache with strict version-based invalidation.
 * Ensures instant cold-start hydration while immediately invalidating stale values
 * whenever Firestore `appSettings/global.configVersion` increments or an admin triggers refresh.
 */
class CentralConfigCache(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var invalidationsCount: Int = 0

    fun cachedConfigVersion(): Long = prefs.getLong(KEY_CONFIG_VERSION, 0L)

    fun lastSyncedAtMillis(): Long = prefs.getLong(KEY_CACHED_AT_MILLIS, 0L)

    fun invalidationCount(): Int = invalidationsCount

    /**
     * Checks if remote `configVersion` is newer than our cached version.
     * If newer, invalidates cached domain snapshots so clients never serve stale prices/rules.
     */
    fun invalidateIfVersionChanged(remoteVersion: Long): Boolean {
        val localVersion = cachedConfigVersion()
        if (remoteVersion > 0L && localVersion > 0L && remoteVersion != localVersion) {
            prefs.edit()
                .remove(KEY_APP_SETTINGS_JSON)
                .remove(KEY_COIN_PACKAGES_JSON)
                .putLong(KEY_CONFIG_VERSION, remoteVersion)
                .putLong(KEY_CACHED_AT_MILLIS, System.currentTimeMillis())
                .apply()
            invalidationsCount += 1
            return true
        }
        return false
    }

    fun invalidateAll() {
        prefs.edit().clear().apply()
        invalidationsCount += 1
    }

    fun saveAppSettings(settings: AppSettings) {
        val obj = JSONObject().apply {
            put("appName", settings.appName)
            put("announcementText", settings.announcementText)
            put("maintenanceMode", settings.maintenanceMode)
            put("registrationOpen", settings.registrationOpen)
            put("twoFactorEnforced", settings.twoFactorEnforced)
            put("minWithdrawalPoints", settings.minWithdrawalPoints)
            put("defaultAgencyCommission", settings.defaultAgencyCommission)
            put("defaultHostCommission", settings.defaultHostCommission)
            put("receiverRewardPercent", settings.receiverRewardPercent)
            put("platformSharePercent", settings.platformSharePercent)
            put("pointToCoinRate", settings.pointToCoinRate)
            put("separateRewardWallet", settings.separateRewardWallet)
            put("allowMultiAgency", settings.allowMultiAgency)
            put("callsEnabled", settings.callsEnabled)
            put("audioCallsEnabled", settings.audioCallsEnabled)
            put("videoCallsEnabled", settings.videoCallsEnabled)
            put("audioCallCoinsPerMin", settings.audioCallCoinsPerMin)
            put("videoCallCoinsPerMin", settings.videoCallCoinsPerMin)
            put("callBillingMode", settings.callBillingMode)
            put("callReceiverRewardPercent", settings.callReceiverRewardPercent)
            put("callMinWealthLevel", settings.callMinWealthLevel)
            put("callMutualFriendsOnly", settings.callMutualFriendsOnly)
            put("callMaxDurationMinutes", settings.callMaxDurationMinutes)
            put("pkDefaultDurationSeconds", settings.pkDefaultDurationSeconds)
            put("pkGiftScoreMultiplier", settings.pkGiftScoreMultiplier)
            put("partyRoomsEnabled", settings.partyRoomsEnabled)
            put("requireFaceVerificationForLive", settings.requireFaceVerificationForLive)
            put("requireProfileAndCoverForLive", settings.requireProfileAndCoverForLive)
            put("faceEnabled", settings.faceEnabled)
            put("faceRequireForAllAccounts", settings.faceRequireForAllAccounts)
            put("faceRequireForHostApply", settings.faceRequireForHostApply)
            put("faceRequireForAgentApply", settings.faceRequireForAgentApply)
            put("faceAutoApprove", settings.faceAutoApprove)
            put("faceMatchThreshold", settings.faceMatchThreshold)
            put("faceReviewThreshold", settings.faceReviewThreshold)
            put("faceMaxRolesPerFace", settings.faceMaxRolesPerFace)
            put("faceMaxAccountsPerDevice", settings.faceMaxAccountsPerDevice)
            put("faceDuplicateCanApply", settings.faceDuplicateCanApply)
            put("faceReuseVerified", settings.faceReuseVerified)
            put("faceMinQuality", settings.faceMinQuality)
            put("faceUplineCanToggle", settings.faceUplineCanToggle)
            put("faceParentApproveWithoutAdmin", settings.faceParentApproveWithoutAdmin)
            put("faceApproveNowAllowed", settings.faceApproveNowAllowed)
            put("faceVisibilityRoles", settings.faceVisibilityRoles.joinToString(","))
            put("coinPackagesSummary", settings.coinPackagesSummary)
            put("vipConfigSummary", settings.vipConfigSummary)
            put("supportHours", settings.supportHours)
            put("termsVersion", settings.termsVersion)
            put("configVersion", settings.configVersion)
            put("lastChangedDomain", settings.lastChangedDomain)
            put("giftCatalogAuthoritative", settings.giftCatalogAuthoritative)
            put("updatedByUid", settings.updatedByUid)
            put("updatedByName", settings.updatedByName)
        }
        prefs.edit()
            .putString(KEY_APP_SETTINGS_JSON, obj.toString())
            .putLong(KEY_CONFIG_VERSION, settings.configVersion)
            .putLong(KEY_CACHED_AT_MILLIS, System.currentTimeMillis())
            .apply()
    }

    fun loadAppSettings(): AppSettings? {
        val raw = prefs.getString(KEY_APP_SETTINGS_JSON, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            AppSettings(
                appName = obj.optString("appName", "Lala Live"),
                announcementText = obj.optString("announcementText", ""),
                maintenanceMode = obj.optBoolean("maintenanceMode", false),
                registrationOpen = obj.optBoolean("registrationOpen", true),
                twoFactorEnforced = obj.optBoolean("twoFactorEnforced", false),
                minWithdrawalPoints = obj.optInt("minWithdrawalPoints", 10_000),
                defaultAgencyCommission = obj.optInt("defaultAgencyCommission", 4),
                defaultHostCommission = obj.optInt("defaultHostCommission", 50),
                receiverRewardPercent = obj.optInt("receiverRewardPercent", 70),
                platformSharePercent = obj.optInt("platformSharePercent", 30),
                pointToCoinRate = obj.optInt("pointToCoinRate", 100),
                separateRewardWallet = obj.optBoolean("separateRewardWallet", true),
                allowMultiAgency = obj.optBoolean("allowMultiAgency", false),
                callsEnabled = obj.optBoolean("callsEnabled", true),
                audioCallsEnabled = obj.optBoolean("audioCallsEnabled", true),
                videoCallsEnabled = obj.optBoolean("videoCallsEnabled", true),
                audioCallCoinsPerMin = obj.optInt("audioCallCoinsPerMin", 50).coerceIn(0, 100_000),
                videoCallCoinsPerMin = obj.optInt("videoCallCoinsPerMin", 100).coerceIn(0, 100_000),
                callBillingMode = obj.optString("callBillingMode", "per_minute").takeIf { it in setOf("per_minute", "per_call") } ?: "per_minute",
                callReceiverRewardPercent = obj.optInt("callReceiverRewardPercent", 50).coerceIn(0, 90),
                callMinWealthLevel = obj.optInt("callMinWealthLevel", 0).coerceIn(0, 100),
                callMutualFriendsOnly = obj.optBoolean("callMutualFriendsOnly", false),
                callMaxDurationMinutes = obj.optInt("callMaxDurationMinutes", 60).coerceIn(1, 240),
                pkDefaultDurationSeconds = obj.optInt("pkDefaultDurationSeconds", 300).coerceIn(60, 1800),
                pkGiftScoreMultiplier = obj.optDouble("pkGiftScoreMultiplier", 1.0).coerceIn(0.1, 10.0),
                partyRoomsEnabled = obj.optBoolean("partyRoomsEnabled", true),
                requireFaceVerificationForLive = obj.optBoolean("requireFaceVerificationForLive", true),
                requireProfileAndCoverForLive = obj.optBoolean("requireProfileAndCoverForLive", false),
                faceEnabled = obj.optBoolean("faceEnabled", true),
                faceRequireForAllAccounts = obj.optBoolean("faceRequireForAllAccounts", true),
                faceRequireForHostApply = obj.optBoolean("faceRequireForHostApply", true),
                faceRequireForAgentApply = obj.optBoolean("faceRequireForAgentApply", true),
                faceAutoApprove = obj.optBoolean("faceAutoApprove", true),
                faceMatchThreshold = obj.optDouble("faceMatchThreshold", 0.90),
                faceReviewThreshold = obj.optDouble("faceReviewThreshold", 0.80),
                faceMaxRolesPerFace = obj.optInt("faceMaxRolesPerFace", 1),
                faceMaxAccountsPerDevice = obj.optInt("faceMaxAccountsPerDevice", 2),
                faceDuplicateCanApply = obj.optBoolean("faceDuplicateCanApply", false),
                faceReuseVerified = obj.optBoolean("faceReuseVerified", true),
                faceMinQuality = obj.optDouble("faceMinQuality", 0.45),
                faceUplineCanToggle = obj.optBoolean("faceUplineCanToggle", false),
                faceParentApproveWithoutAdmin = obj.optBoolean("faceParentApproveWithoutAdmin", false),
                faceApproveNowAllowed = obj.optBoolean("faceApproveNowAllowed", true),
                faceVisibilityRoles = obj.optString("faceVisibilityRoles", "ceo")
                    .split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("ceo") },
                coinPackagesSummary = obj.optString("coinPackagesSummary", ""),
                vipConfigSummary = obj.optString("vipConfigSummary", ""),
                supportHours = obj.optString("supportHours", "24/7 Official Support"),
                termsVersion = obj.optString("termsVersion", "2026.1"),
                configVersion = obj.optLong("configVersion", 1L),
                lastChangedDomain = obj.optString("lastChangedDomain", "cached"),
                giftCatalogAuthoritative = obj.optBoolean("giftCatalogAuthoritative", false),
                updatedByUid = obj.optString("updatedByUid", ""),
                updatedByName = obj.optString("updatedByName", "")
            )
        }.getOrNull()
    }

    fun saveCoinPackages(packages: List<CoinPackageConfig>) {
        val arr = JSONArray()
        packages.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("label", p.label)
                put("coins", p.coins)
                put("bonusCoins", p.bonusCoins)
                put("priceUsdCents", p.priceUsdCents)
                put("priceLabel", p.priceLabel)
                put("badge", p.badge)
                put("active", p.active)
                put("sortOrder", p.sortOrder)
            })
        }
        prefs.edit()
            .putString(KEY_COIN_PACKAGES_JSON, arr.toString())
            .putLong(KEY_CACHED_AT_MILLIS, System.currentTimeMillis())
            .apply()
    }

    fun loadCoinPackages(): List<CoinPackageConfig>? {
        val raw = prefs.getString(KEY_COIN_PACKAGES_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                CoinPackageConfig(
                    id = obj.optString("id"),
                    label = obj.optString("label"),
                    coins = obj.optLong("coins", 1_000L),
                    bonusCoins = obj.optLong("bonusCoins", 0L),
                    priceUsdCents = obj.optLong("priceUsdCents", 99L),
                    priceLabel = obj.optString("priceLabel", "$0.99"),
                    badge = obj.optString("badge", ""),
                    active = obj.optBoolean("active", true),
                    sortOrder = obj.optInt("sortOrder", idx + 1)
                )
            }
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "lala_central_config_cache_v1"
        private const val KEY_CONFIG_VERSION = "config_version"
        private const val KEY_CACHED_AT_MILLIS = "cached_at_millis"
        private const val KEY_APP_SETTINGS_JSON = "app_settings_json"
        private const val KEY_COIN_PACKAGES_JSON = "coin_packages_json"
    }
}

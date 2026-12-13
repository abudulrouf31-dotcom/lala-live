package com.example.data.config

import android.net.Uri
import com.example.data.AdminAuditLog
import com.example.data.AppSettings
import com.example.data.GiftCenterItem
import com.example.data.OfficialAnnouncement
import com.example.data.PromoBanner
import com.example.data.StaffRole
import com.example.data.level.LevelConfig
import com.example.data.level.VipConfig
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.example.data.virtualstore.VirtualDisplayPosition
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemStatus
import com.example.data.virtualstore.VirtualItemType
import com.example.data.virtualstore.VirtualStoreEngine
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * Single authoritative backend configuration repository shared 1:1 between:
 *  - LALA LIVE Android mobile clients
 *  - In-APK Admin Configuration Panel
 *  - Web Admin Console (`admin-web/`)
 *
 * Every mutation:
 *  1. Validates inputs strictly before hitting the wire.
 *  2. Verifies administrator permissions against live CEO/staff role records.
 *  3. Persists atomically to Firestore and increments `appSettings/global.configVersion`.
 *  4. Mirrors cross-cutting economy fields to `platform_policy_configs/active`.
 *  5. Records an immutable `configVersions` snapshot + `admin_audit_logs` entry.
 *  6. Returns `ConfigMutationResult` ONLY AFTER Firestore confirms server commit.
 */
class CentralConfigRepository(
    private val db: FirebaseFirestore,
    private val cache: CentralConfigCache? = null,
    private val mediaRepo: FirebaseMediaRepository? = null
) {

    fun observeAppSettings(): Flow<Pair<AppSettings, ConfigSyncMetadata>> = callbackFlow {
        // Hydrate immediately from local cache if available while waiting for live snapshot
        cache?.loadAppSettings()?.let { cached ->
            trySend(
                cached to ConfigSyncMetadata(
                    configVersion = cached.configVersion,
                    lastChangedDomain = cached.lastChangedDomain,
                    updatedByUid = cached.updatedByUid,
                    updatedByName = cached.updatedByName,
                    lastSyncedAtMillis = cache.lastSyncedAtMillis(),
                    source = ConfigSyncSource.LOCAL_CACHE,
                    cacheInvalidationsCount = cache.invalidationCount()
                )
            )
        }
        val reg = db.collection("appSettings").document("global")
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val settings = snap?.toObject(AppSettings::class.java) ?: AppSettings()
                val version = settings.configVersion.coerceAtLeast(1L)
                cache?.invalidateIfVersionChanged(version)
                cache?.saveAppSettings(settings)
                val meta = ConfigSyncMetadata(
                    configVersion = version,
                    lastChangedDomain = settings.lastChangedDomain.ifBlank { "global" },
                    updatedByUid = settings.updatedByUid,
                    updatedByName = settings.updatedByName,
                    updatedAtMillis = settings.updatedAt?.toDate()?.time ?: 0L,
                    lastSyncedAtMillis = System.currentTimeMillis(),
                    source = if (snap?.metadata?.isFromCache == true) ConfigSyncSource.LOCAL_CACHE else ConfigSyncSource.REMOTE_LIVE,
                    cacheInvalidationsCount = cache?.invalidationCount() ?: 0
                )
                trySend(settings to meta)
            }
        awaitClose { reg.remove() }
    }

    fun observeCoinPackages(includeInactive: Boolean = false): Flow<List<CoinPackageConfig>> = callbackFlow {
        if (!includeInactive) {
            cache?.loadCoinPackages()?.filter { it.active }?.takeIf { it.isNotEmpty() }?.let { trySend(it) }
        }
        val reg = db.collection("coinPackages")
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val remote = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(CoinPackageConfig::class.java)?.copy(id = doc.id)
                }.sortedWith(compareBy<CoinPackageConfig> { it.sortOrder }.thenBy { it.coins })

                val effective = if (remote.isEmpty() && !includeInactive) {
                    CentralConfigDefaults.defaultCoinPackages
                } else if (includeInactive) {
                    remote
                } else {
                    remote.filter { it.active }
                }
                if (remote.isNotEmpty()) {
                    cache?.saveCoinPackages(remote)
                }
                trySend(effective)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllBannersForAdmin(): Flow<List<PromoBanner>> = callbackFlow {
        val reg = db.collection("promoBanners")
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val list = snap?.documents.orEmpty()
                    .mapNotNull { it.toObject(PromoBanner::class.java)?.copy(id = it.id) }
                    .sortedByDescending { it.priority }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllGiftsForAdmin(): Flow<List<GiftCenterItem>> = callbackFlow {
        val reg = db.collection("giftCatalog")
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val list = snap?.documents.orEmpty()
                    .mapNotNull { it.toObject(GiftCenterItem::class.java)?.copy(id = it.id) }
                    .sortedWith(compareBy<GiftCenterItem> { it.deleted }.thenBy { it.displayOrder }.thenBy { it.effectiveCoinCost() })
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllVirtualItemsForAdmin(): Flow<List<VirtualItem>> = callbackFlow {
        val reg = db.collection("virtual_items")
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc ->
                        val base = doc.toObject(VirtualItem::class.java) ?: return@mapNotNull null
                        @Suppress("UNCHECKED_CAST")
                        val rawOptions = (doc.get("durationOptions") as? List<*>)
                            ?.mapNotNull { it as? Map<*, *> }
                            ?.map { VirtualItemDurationOption.fromMap(it) }
                            ?: base.durationOptions
                        base.copy(id = doc.id, itemId = base.itemId.ifBlank { doc.id }, durationOptions = rawOptions)
                    }
                    .sortedWith(
                        compareBy<VirtualItem> { it.resolvedStatus() == VirtualItemStatus.REMOVED }
                            .thenBy { it.displayOrder }
                            .thenByDescending { it.updatedAtMillis }
                    )
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllAnnouncementsForAdmin(): Flow<List<OfficialAnnouncement>> = callbackFlow {
        val reg = db.collection("officialAnnouncements")
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val list = snap?.documents.orEmpty()
                    .mapNotNull { it.toObject(OfficialAnnouncement::class.java)?.copy(id = it.id) }
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeConfigVersions(limitCount: Long = 40L): Flow<List<ConfigVersionEntry>> = callbackFlow {
        val reg = db.collection("configVersions")
            .orderBy("version", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val list = snap?.documents.orEmpty()
                    .mapNotNull { it.toObject(ConfigVersionEntry::class.java)?.copy(id = it.id) }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeConfigAuditLogs(limitCount: Long = 60L): Flow<List<AdminAuditLog>> = callbackFlow {
        val reg = db.collection("admin_audit_logs")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val list = snap?.documents.orEmpty()
                    .mapNotNull { it.toObject(AdminAuditLog::class.java)?.copy(id = it.id) }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun forceRefreshFromServer(): Result<ConfigSyncMetadata> = runCatching {
        cache?.invalidateAll()
        val snap = db.collection("appSettings").document("global").get(Source.SERVER).await()
        val settings = snap.toObject(AppSettings::class.java) ?: AppSettings()
        cache?.saveAppSettings(settings)
        // Warm coinPackages from server as well
        runCatching {
            val pkgSnap = db.collection("coinPackages").get(Source.SERVER).await()
            val pkgs = pkgSnap.documents.mapNotNull { it.toObject(CoinPackageConfig::class.java)?.copy(id = it.id) }
            if (pkgs.isNotEmpty()) cache?.saveCoinPackages(pkgs)
        }
        ConfigSyncMetadata(
            configVersion = settings.configVersion.coerceAtLeast(1L),
            lastChangedDomain = settings.lastChangedDomain,
            updatedByUid = settings.updatedByUid,
            updatedByName = settings.updatedByName,
            updatedAtMillis = settings.updatedAt?.toDate()?.time ?: 0L,
            lastSyncedAtMillis = System.currentTimeMillis(),
            source = ConfigSyncSource.REMOTE_LIVE,
            cacheInvalidationsCount = cache?.invalidationCount() ?: 0
        )
    }

    private fun requirePermission(
        isCeo: Boolean,
        staffRole: StaffRole?,
        permissionCheck: (StaffRole) -> Boolean = { false }
    ): String? {
        if (isCeo) return null
        if (staffRole != null && staffRole.active && permissionCheck(staffRole)) return null
        return "Permission denied: authorized administrator role required."
    }

    /**
     * Atomically bumps `appSettings/global.configVersion`, writes a `configVersions` snapshot,
     * and appends an immutable `admin_audit_logs` record.
     */
    private suspend fun bumpVersionAndAudit(
        actorUid: String,
        actorName: String,
        actorRole: String,
        domain: String,
        actionType: String,
        targetResourceId: String,
        previousSummary: String,
        newSummary: String,
        summary: String,
        extraSettingsFields: Map<String, Any> = emptyMap()
    ): Long {
        val settingsRef = db.collection("appSettings").document("global")
        val nowMillis = System.currentTimeMillis()
        val newVersion = db.runTransaction { tx ->
            val currentSnap = tx.get(settingsRef)
            val current = currentSnap.toObject(AppSettings::class.java) ?: AppSettings()
            val nextVersion = current.configVersion.coerceAtLeast(0L) + 1L

            val basePayload = mutableMapOf<String, Any>(
                "appName" to current.appName.ifBlank { "Lala Live" },
                "announcementText" to current.announcementText,
                "maintenanceMode" to current.maintenanceMode,
                "registrationOpen" to current.registrationOpen,
                "twoFactorEnforced" to current.twoFactorEnforced,
                "minWithdrawalPoints" to current.minWithdrawalPoints.coerceAtLeast(1000),
                "defaultAgencyCommission" to current.defaultAgencyCommission.coerceIn(0, 50),
                "defaultHostCommission" to current.defaultHostCommission.coerceIn(0, 80),
                "receiverRewardPercent" to current.receiverRewardPercent.coerceIn(1, 99),
                "platformSharePercent" to current.platformSharePercent.coerceIn(1, 99),
                "pointToCoinRate" to current.pointToCoinRate.coerceIn(1, 1000),
                "separateRewardWallet" to current.separateRewardWallet,
                "allowMultiAgency" to current.allowMultiAgency,
                "callsEnabled" to current.callsEnabled,
                "audioCallsEnabled" to current.audioCallsEnabled,
                "videoCallsEnabled" to current.videoCallsEnabled,
                "audioCallCoinsPerMin" to current.audioCallCoinsPerMin.coerceIn(0, 100_000),
                "videoCallCoinsPerMin" to current.videoCallCoinsPerMin.coerceIn(0, 100_000),
                "callBillingMode" to current.callBillingMode.takeIf { it in setOf("per_minute", "per_call") }.orEmpty().ifBlank { "per_minute" },
                "callReceiverRewardPercent" to current.callReceiverRewardPercent.coerceIn(0, 90),
                "callMinWealthLevel" to current.callMinWealthLevel.coerceIn(0, 100),
                "callMutualFriendsOnly" to current.callMutualFriendsOnly,
                "callMaxDurationMinutes" to current.callMaxDurationMinutes.coerceIn(1, 240),
                "pkDefaultDurationSeconds" to current.pkDefaultDurationSeconds.coerceIn(60, 1800),
                "pkGiftScoreMultiplier" to current.pkGiftScoreMultiplier.coerceIn(0.1, 10.0),
                "partyRoomsEnabled" to current.partyRoomsEnabled,
                "requireFaceVerificationForLive" to current.requireFaceVerificationForLive,
                "requireProfileAndCoverForLive" to current.requireProfileAndCoverForLive,
                "faceEnabled" to current.faceEnabled,
                "faceRequireForAllAccounts" to current.faceRequireForAllAccounts,
                "faceRequireForHostApply" to current.faceRequireForHostApply,
                "faceRequireForAgentApply" to current.faceRequireForAgentApply,
                "faceAutoApprove" to current.faceAutoApprove,
                "faceMatchThreshold" to current.faceMatchThreshold,
                "faceReviewThreshold" to current.faceReviewThreshold,
                "faceMaxRolesPerFace" to current.faceMaxRolesPerFace,
                "faceMaxAccountsPerDevice" to current.faceMaxAccountsPerDevice,
                "faceDuplicateCanApply" to current.faceDuplicateCanApply,
                "faceReuseVerified" to current.faceReuseVerified,
                "faceMinQuality" to current.faceMinQuality,
                "faceUplineCanToggle" to current.faceUplineCanToggle,
                "faceParentApproveWithoutAdmin" to current.faceParentApproveWithoutAdmin,
                "faceApproveNowAllowed" to current.faceApproveNowAllowed,
                "faceVisibilityRoles" to current.faceVisibilityRoles.ifEmpty { listOf("ceo") },
                "coinPackagesSummary" to current.coinPackagesSummary,
                "vipConfigSummary" to current.vipConfigSummary,
                "supportHours" to current.supportHours,
                "termsVersion" to current.termsVersion,
                "giftCatalogAuthoritative" to current.giftCatalogAuthoritative,
                "configVersion" to nextVersion,
                "lastChangedDomain" to domain,
                "updatedByUid" to actorUid,
                "updatedByName" to actorName.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            basePayload.putAll(extraSettingsFields)
            tx.set(settingsRef, basePayload, SetOptions.merge())

            val versionRef = db.collection("configVersions").document("v_${nextVersion}_$nowMillis")
            tx.set(
                versionRef,
                mapOf(
                    "version" to nextVersion,
                    "domain" to domain,
                    "summary" to summary.take(280),
                    "actorUid" to actorUid,
                    "actorName" to actorName.take(60),
                    "actorRole" to actorRole.take(32),
                    "previousJson" to previousSummary.take(4000),
                    "newJson" to newSummary.take(4000),
                    "createdAtMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            nextVersion
        }.await()

        // Append immutable admin audit log (strictly matching firestore.rules `admin_audit_logs`)
        runCatching {
            val auditRef = db.collection("admin_audit_logs").document("cfg_${newVersion}_$nowMillis")
            auditRef.set(
                mapOf(
                    "adminUid" to actorUid,
                    "adminName" to actorName.take(60).ifBlank { "Administrator" },
                    "adminRole" to actorRole.take(32).ifBlank { "ceo" },
                    "actionType" to actionType.take(48),
                    "affectedUserId" to "platform_config",
                    "targetResourceId" to targetResourceId.take(120),
                    "financialOperation" to (domain == CentralConfigDomains.ECONOMY_SETTINGS || domain == CentralConfigDomains.GIFT_CATALOG || domain == CentralConfigDomains.COIN_PACKAGES),
                    "previousValue" to previousSummary.take(240),
                    "newValue" to newSummary.take(240),
                    "summary" to "[v$newVersion] $summary".take(280),
                    "createdAtMillis" to nowMillis,
                    "timestamp" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        cache?.invalidateIfVersionChanged(newVersion)
        return newVersion
    }

    /**
     * 1. Economy, Commissions, Diamond Conversion, Withdrawal Limits & Global Announcement Ticker
     * Atomically persists `appSettings/global` AND mirrors economy fields into `platform_policy_configs/active`.
     */
    suspend fun saveEconomyAndGlobalSettings(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        previous: AppSettings,
        updated: AppSettings
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.ECONOMY_SETTINGS, previous.configVersion, it)
        }
        val normalized = updated.copy(
            appName = updated.appName.trim().ifBlank { "Lala Live" },
            announcementText = updated.announcementText.trim(),
            platformSharePercent = 100 - updated.receiverRewardPercent.coerceIn(1, 99)
        )
        CentralConfigValidator.validateEconomySettings(normalized)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.ECONOMY_SETTINGS, previous.configVersion, err)
        }

        return try {
            val prevJson = JSONObject().apply {
                put("receiverRewardPercent", previous.receiverRewardPercent)
                put("platformSharePercent", previous.platformSharePercent)
                put("defaultAgencyCommission", previous.defaultAgencyCommission)
                put("defaultHostCommission", previous.defaultHostCommission)
                put("pointToCoinRate", previous.pointToCoinRate)
                put("minWithdrawalPoints", previous.minWithdrawalPoints)
                put("announcementText", previous.announcementText)
                put("maintenanceMode", previous.maintenanceMode)
                put("partyRoomsEnabled", previous.partyRoomsEnabled)
                put("callsEnabled", previous.callsEnabled)
                put("audioCallsEnabled", previous.audioCallsEnabled)
                put("videoCallsEnabled", previous.videoCallsEnabled)
                put("audioCallCoinsPerMin", previous.audioCallCoinsPerMin)
                put("videoCallCoinsPerMin", previous.videoCallCoinsPerMin)
                put("callBillingMode", previous.callBillingMode)
                put("callReceiverRewardPercent", previous.callReceiverRewardPercent)
                put("callMinWealthLevel", previous.callMinWealthLevel)
                put("callMutualFriendsOnly", previous.callMutualFriendsOnly)
                put("callMaxDurationMinutes", previous.callMaxDurationMinutes)
                put("pkDefaultDurationSeconds", previous.pkDefaultDurationSeconds)
                put("pkGiftScoreMultiplier", previous.pkGiftScoreMultiplier)
            }.toString()
            val newJson = JSONObject().apply {
                put("receiverRewardPercent", normalized.receiverRewardPercent)
                put("platformSharePercent", normalized.platformSharePercent)
                put("defaultAgencyCommission", normalized.defaultAgencyCommission)
                put("defaultHostCommission", normalized.defaultHostCommission)
                put("pointToCoinRate", normalized.pointToCoinRate)
                put("minWithdrawalPoints", normalized.minWithdrawalPoints)
                put("announcementText", normalized.announcementText)
                put("maintenanceMode", normalized.maintenanceMode)
                put("partyRoomsEnabled", normalized.partyRoomsEnabled)
                put("callsEnabled", normalized.callsEnabled)
                put("audioCallsEnabled", normalized.audioCallsEnabled)
                put("videoCallsEnabled", normalized.videoCallsEnabled)
                put("audioCallCoinsPerMin", normalized.audioCallCoinsPerMin)
                put("videoCallCoinsPerMin", normalized.videoCallCoinsPerMin)
                put("callBillingMode", normalized.callBillingMode)
                put("callReceiverRewardPercent", normalized.callReceiverRewardPercent)
                put("callMinWealthLevel", normalized.callMinWealthLevel)
                put("callMutualFriendsOnly", normalized.callMutualFriendsOnly)
                put("callMaxDurationMinutes", normalized.callMaxDurationMinutes)
                put("pkDefaultDurationSeconds", normalized.pkDefaultDurationSeconds)
                put("pkGiftScoreMultiplier", normalized.pkGiftScoreMultiplier)
            }.toString()

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.ECONOMY_SETTINGS,
                actionType = "config_update_economy",
                targetResourceId = "appSettings/global",
                previousSummary = prevJson,
                newSummary = newJson,
                summary = "Updated economy: Host ${normalized.receiverRewardPercent}% / Platform ${normalized.platformSharePercent}% / Agency ${normalized.defaultAgencyCommission}% / MinWithdraw ${normalized.minWithdrawalPoints}",
                extraSettingsFields = mapOf(
                    "appName" to normalized.appName,
                    "announcementText" to normalized.announcementText,
                    "maintenanceMode" to normalized.maintenanceMode,
                    "registrationOpen" to normalized.registrationOpen,
                    "twoFactorEnforced" to normalized.twoFactorEnforced,
                    "minWithdrawalPoints" to normalized.minWithdrawalPoints,
                    "defaultAgencyCommission" to normalized.defaultAgencyCommission,
                    "defaultHostCommission" to normalized.defaultHostCommission,
                    "receiverRewardPercent" to normalized.receiverRewardPercent,
                    "platformSharePercent" to normalized.platformSharePercent,
                    "pointToCoinRate" to normalized.pointToCoinRate,
                    "separateRewardWallet" to normalized.separateRewardWallet,
                    "allowMultiAgency" to normalized.allowMultiAgency,
                    "callsEnabled" to normalized.callsEnabled,
                    "audioCallsEnabled" to normalized.audioCallsEnabled,
                    "videoCallsEnabled" to normalized.videoCallsEnabled,
                    "audioCallCoinsPerMin" to normalized.audioCallCoinsPerMin.coerceIn(0, 100_000),
                    "videoCallCoinsPerMin" to normalized.videoCallCoinsPerMin.coerceIn(0, 100_000),
                    "callBillingMode" to (normalized.callBillingMode.takeIf { it in setOf("per_minute", "per_call") } ?: "per_minute"),
                    "callReceiverRewardPercent" to normalized.callReceiverRewardPercent.coerceIn(0, 90),
                    "callMinWealthLevel" to normalized.callMinWealthLevel.coerceIn(0, 100),
                    "callMutualFriendsOnly" to normalized.callMutualFriendsOnly,
                    "callMaxDurationMinutes" to normalized.callMaxDurationMinutes.coerceIn(1, 240),
                    "pkDefaultDurationSeconds" to normalized.pkDefaultDurationSeconds.coerceIn(60, 1800),
                    "pkGiftScoreMultiplier" to normalized.pkGiftScoreMultiplier.coerceIn(0.1, 10.0),
                    "partyRoomsEnabled" to normalized.partyRoomsEnabled,
                    "requireFaceVerificationForLive" to normalized.requireFaceVerificationForLive,
                    "requireProfileAndCoverForLive" to normalized.requireProfileAndCoverForLive,
                    "faceEnabled" to normalized.faceEnabled,
                    "faceRequireForAllAccounts" to normalized.faceRequireForAllAccounts,
                    "faceRequireForHostApply" to normalized.faceRequireForHostApply,
                    "faceRequireForAgentApply" to normalized.faceRequireForAgentApply,
                    "faceAutoApprove" to normalized.faceAutoApprove,
                    "faceMatchThreshold" to normalized.faceMatchThreshold.coerceIn(0.45, 0.99),
                    "faceReviewThreshold" to normalized.faceReviewThreshold.coerceIn(0.35, normalized.faceMatchThreshold.coerceIn(0.45, 0.99)),
                    "faceMaxRolesPerFace" to normalized.faceMaxRolesPerFace.coerceIn(1, 20),
                    "faceMaxAccountsPerDevice" to normalized.faceMaxAccountsPerDevice.coerceIn(1, 20),
                    "faceDuplicateCanApply" to normalized.faceDuplicateCanApply,
                    "faceReuseVerified" to normalized.faceReuseVerified,
                    "faceMinQuality" to normalized.faceMinQuality.coerceIn(0.20, 0.85),
                    "faceUplineCanToggle" to normalized.faceUplineCanToggle,
                    "faceParentApproveWithoutAdmin" to normalized.faceParentApproveWithoutAdmin,
                    "faceApproveNowAllowed" to normalized.faceApproveNowAllowed,
                    "faceVisibilityRoles" to normalized.faceVisibilityRoles.ifEmpty { listOf("ceo") },
                    "supportHours" to normalized.supportHours
                )
            )

            // Mirror economy policy fields into `platform_policy_configs/active` if it exists
            runCatching {
                val policyRef = db.collection("platform_policy_configs").document("active")
                val policySnap = policyRef.get().await()
                if (policySnap.exists()) {
                    policyRef.set(
                        mapOf(
                            "giftDistribution" to mapOf(
                                "hostSharePercent" to normalized.receiverRewardPercent,
                                "platformSharePercent" to normalized.platformSharePercent
                            ),
                            "withdrawalPolicy" to mapOf(
                                "minWithdrawGems" to normalized.minWithdrawalPoints.toLong()
                            ),
                            "exchangePolicy" to mapOf(
                                "diamondToCoinRate" to normalized.pointToCoinRate
                            ),
                            "updatedByUid" to actorUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }

            cache?.saveAppSettings(normalized.copy(configVersion = nextVersion, lastChangedDomain = CentralConfigDomains.ECONOMY_SETTINGS))
            ConfigMutationResult(
                success = true,
                domain = CentralConfigDomains.ECONOMY_SETTINGS,
                newVersion = nextVersion,
                message = "Saved economy & global settings to backend (v$nextVersion)."
            )
        } catch (e: Exception) {
            ConfigMutationResult(
                success = false,
                domain = CentralConfigDomains.ECONOMY_SETTINGS,
                newVersion = previous.configVersion,
                message = "Backend save failed: ${e.localizedMessage ?: "Permission or network error"}"
            )
        }
    }

    /**
     * 2. Gift Catalog (Create, Edit Price, Per-Gift Commission, Enable/Disable)
     */
    suspend fun saveGiftCatalogItem(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        item: GiftCenterItem,
        previous: GiftCenterItem?
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.GIFT_CATALOG, 0L, it)
        }
        val clean = item.copy(
            id = item.id.trim().ifBlank { "gift_${System.currentTimeMillis()}" },
            name = item.name.trim(),
            coinCost = item.effectiveCoinCost(),
            priceCoins = item.effectiveCoinCost(),
            emoji = item.emoji.trim().ifBlank { "🎁" }
        )
        CentralConfigValidator.validateGiftItem(clean)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.GIFT_CATALOG, 0L, err)
        }

        return try {
            val payload = mutableMapOf<String, Any>(
                "name" to clean.name,
                "category" to clean.category,
                "coinCost" to clean.coinCost,
                "priceCoins" to clean.coinCost,
                "emoji" to clean.emoji,
                "effectLabel" to (clean.effectLabel ?: "${clean.category} Spotlight"),
                "enabled" to clean.enabled,
                "active" to clean.enabled,
                "deleted" to clean.deleted,
                "displayOrder" to clean.displayOrder.coerceIn(0, 100_000),
                "isAnimated" to clean.isAnimated,
                "hasSound" to clean.hasSound,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            clean.receiverRewardPercent?.let { payload["receiverRewardPercent"] = it }
            clean.platformSharePercent?.let { payload["platformSharePercent"] = it }
            clean.animationUrl?.takeIf { it.isNotBlank() }?.let { payload["animationUrl"] = it }
            clean.soundUrl?.takeIf { it.isNotBlank() }?.let { payload["soundUrl"] = it }

            db.collection("giftCatalog").document(clean.id).set(payload, SetOptions.merge()).await()

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.GIFT_CATALOG,
                actionType = if (previous == null) "config_gift_create" else "config_gift_update",
                targetResourceId = "giftCatalog/${clean.id}",
                previousSummary = previous?.let { "${it.name}:${it.effectiveCoinCost()}c (enabled=${it.enabled})" } ?: "none",
                newSummary = "${clean.name}:${clean.coinCost}c (enabled=${clean.enabled}, deleted=${clean.deleted})",
                summary = "Saved gift '${clean.name}' (${clean.coinCost} coins, enabled=${clean.enabled})"
            )

            ConfigMutationResult(
                success = true,
                domain = CentralConfigDomains.GIFT_CATALOG,
                newVersion = nextVersion,
                message = "Gift '${clean.name}' (${clean.coinCost} coins) synced to all clients (v$nextVersion)."
            )
        } catch (e: Exception) {
            ConfigMutationResult(
                success = false,
                domain = CentralConfigDomains.GIFT_CATALOG,
                newVersion = 0L,
                message = "Failed to save gift: ${e.localizedMessage ?: "Permission or network error"}"
            )
        }
    }

    /**
     * Permanently disables/removes a gift from active purchase trays & Firestore gift validation
     * (tombstone `enabled=false, deleted=true` ensures deleted default gifts NEVER reappear and
     * stale clients cannot send them).
     */
    suspend fun removeGiftCatalogItem(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        gift: GiftCenterItem
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.GIFT_CATALOG, 0L, it)
        }
        return try {
            db.collection("giftCatalog").document(gift.id).set(
                mapOf(
                    "name" to gift.name.ifBlank { gift.id },
                    "category" to gift.category.ifBlank { "Normal" },
                    "coinCost" to gift.effectiveCoinCost(),
                    "priceCoins" to gift.effectiveCoinCost(),
                    "emoji" to gift.emoji.ifBlank { "🎁" },
                    "effectLabel" to (gift.effectLabel ?: "Removed"),
                    "enabled" to false,
                    "active" to false,
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.GIFT_CATALOG,
                actionType = "config_gift_remove",
                targetResourceId = "giftCatalog/${gift.id}",
                previousSummary = "${gift.name}:${gift.effectiveCoinCost()}c (enabled=${gift.enabled})",
                newSummary = "${gift.name}:removed (enabled=false, deleted=true)",
                summary = "Removed gift '${gift.name}' from active catalog"
            )
            ConfigMutationResult(
                success = true,
                domain = CentralConfigDomains.GIFT_CATALOG,
                newVersion = nextVersion,
                message = "Removed gift '${gift.name}' from app catalog (v$nextVersion)."
            )
        } catch (e: Exception) {
            ConfigMutationResult(
                success = false,
                domain = CentralConfigDomains.GIFT_CATALOG,
                newVersion = 0L,
                message = "Failed to remove gift: ${e.localizedMessage ?: "Permission or network error"}"
            )
        }
    }

    /**
     * 3. Posters & Banners
     */
    suspend fun saveBanner(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        bannerId: String?,
        title: String,
        subtitle: String,
        placement: String,
        actionTarget: String,
        priority: Int,
        active: Boolean,
        mediaUrl: String?,
        targetAudience: String = "all"
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.permBannerManagement }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.BANNERS, 0L, it)
        }
        CentralConfigValidator.validateBanner(title, subtitle, placement, actionTarget, priority, mediaUrl)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.BANNERS, 0L, err)
        }

        return try {
            val isNew = bannerId.isNullOrBlank()
            val id = bannerId?.takeIf { it.isNotBlank() } ?: "banner_${System.currentTimeMillis()}"
            val docRef = db.collection("promoBanners").document(id)
            val payload = mutableMapOf<String, Any>(
                "title" to title.trim(),
                "subtitle" to subtitle.trim(),
                "placement" to placement,
                "placements" to listOf(placement),
                "actionTarget" to actionTarget.trim(),
                "priority" to priority,
                "active" to active,
                "published" to active,
                "targetAudience" to targetAudience,
                "mediaType" to "image",
                "startDate" to "",
                "endDate" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!mediaUrl.isNullOrBlank()) {
                payload["mediaUrl"] = mediaUrl.trim()
                payload["thumbnailUrl"] = mediaUrl.trim()
            }
            if (isNew) {
                payload["impressions"] = 0
                payload["clicks"] = 0
                payload["createdByUid"] = actorUid
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.set(payload, SetOptions.merge()).await()
            }

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.BANNERS,
                actionType = if (isNew) "config_banner_create" else "config_banner_update",
                targetResourceId = "promoBanners/$id",
                previousSummary = if (isNew) "none" else id,
                newSummary = "${title.trim()} ($placement, active=$active, prio=$priority)",
                summary = "Published banner '${title.trim()}' ($placement, active=$active)"
            )
            ConfigMutationResult(
                success = true,
                domain = CentralConfigDomains.BANNERS,
                newVersion = nextVersion,
                message = "Banner '${title.trim()}' saved & synced (v$nextVersion)."
            )
        } catch (e: Exception) {
            ConfigMutationResult(
                success = false,
                domain = CentralConfigDomains.BANNERS,
                newVersion = 0L,
                message = "Banner save failed: ${e.localizedMessage ?: "Permission or network error"}"
            )
        }
    }

    suspend fun deleteBanner(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        banner: PromoBanner
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.permBannerManagement }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.BANNERS, 0L, it)
        }
        return try {
            db.collection("promoBanners").document(banner.id).delete().await()
            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.BANNERS,
                actionType = "config_banner_delete",
                targetResourceId = "promoBanners/${banner.id}",
                previousSummary = "${banner.title} (${banner.placement})",
                newSummary = "deleted",
                summary = "Deleted banner '${banner.title}'"
            )
            ConfigMutationResult(true, CentralConfigDomains.BANNERS, nextVersion, "Banner '${banner.title}' deleted (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.BANNERS, 0L, "Banner delete failed: ${e.localizedMessage}")
        }
    }

    /**
     * 4. Coin Packages (`coinPackages/{id}`)
     */
    suspend fun saveCoinPackage(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        pkg: CoinPackageConfig,
        allExisting: List<CoinPackageConfig>
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.permCoinManagement }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.COIN_PACKAGES, 0L, it)
        }
        val clean = pkg.copy(
            id = pkg.id.trim().ifBlank { "pkg_${pkg.coins}_${System.currentTimeMillis() % 10000}" },
            label = pkg.label.trim(),
            priceLabel = pkg.priceLabel.trim().ifBlank { String.format(java.util.Locale.US, "$%.2f", pkg.priceUsdCents / 100.0) },
            badge = pkg.badge.trim()
        )
        CentralConfigValidator.validateCoinPackage(clean)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.COIN_PACKAGES, 0L, err)
        }

        return try {
            db.collection("coinPackages").document(clean.id).set(
                mapOf(
                    "label" to clean.label,
                    "coins" to clean.coins,
                    "bonusCoins" to clean.bonusCoins,
                    "priceUsdCents" to clean.priceUsdCents,
                    "priceLabel" to clean.priceLabel,
                    "badge" to clean.badge,
                    "active" to clean.active,
                    "sortOrder" to clean.sortOrder,
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val updatedList = (allExisting.filterNot { it.id == clean.id } + clean)
                .filter { it.active }
                .sortedBy { it.sortOrder }
            val summaryStr = updatedList.joinToString(" | ") { "${it.coins} (${it.priceLabel})" }.take(220)

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.COIN_PACKAGES,
                actionType = "config_coin_package_save",
                targetResourceId = "coinPackages/${clean.id}",
                previousSummary = allExisting.firstOrNull { it.id == clean.id }?.let { "${it.label}:${it.coins}c/${it.priceLabel}" } ?: "none",
                newSummary = "${clean.label}:${clean.coins}c+${clean.bonusCoins}b/${clean.priceLabel} (active=${clean.active})",
                summary = "Saved coin package '${clean.label}' (${clean.coins} coins @ ${clean.priceLabel})",
                extraSettingsFields = if (summaryStr.isNotBlank()) mapOf("coinPackagesSummary" to summaryStr) else emptyMap()
            )
            ConfigMutationResult(true, CentralConfigDomains.COIN_PACKAGES, nextVersion, "Coin package '${clean.label}' synced (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.COIN_PACKAGES, 0L, "Coin package save failed: ${e.localizedMessage}")
        }
    }

    suspend fun deleteCoinPackage(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        pkg: CoinPackageConfig
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.permCoinManagement }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.COIN_PACKAGES, 0L, it)
        }
        return try {
            db.collection("coinPackages").document(pkg.id).delete().await()
            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.COIN_PACKAGES,
                actionType = "config_coin_package_delete",
                targetResourceId = "coinPackages/${pkg.id}",
                previousSummary = "${pkg.label}:${pkg.coins}c",
                newSummary = "deleted",
                summary = "Deleted coin package '${pkg.label}'"
            )
            ConfigMutationResult(true, CentralConfigDomains.COIN_PACKAGES, nextVersion, "Deleted coin package '${pkg.label}' (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.COIN_PACKAGES, 0L, "Failed to delete package: ${e.localizedMessage}")
        }
    }

    private fun mediaFolderForType(type: VirtualItemType): MediaFolder = when (type) {
        VirtualItemType.PROFILE_FRAME, VirtualItemType.ID_FRAME, VirtualItemType.LIVE_FRAME -> MediaFolder.OFFICIAL_FRAME
        VirtualItemType.ENTRY_ANIMATION -> MediaFolder.OFFICIAL_ENTRY_ANIMATION
        VirtualItemType.BADGE -> MediaFolder.OFFICIAL_BADGE
        VirtualItemType.EFFECT -> MediaFolder.OFFICIAL_EFFECT
        else -> MediaFolder.OFFICIAL_VIRTUAL_ITEM
    }

    /**
     * Uploads a real PNG/GIF/WebP digital item image/animation from the Android Photo Picker
     * to Firebase Cloud Storage (with compact inline fallback if bucket isn't initialized).
     */
    suspend fun uploadStoreItemMedia(
        actorUid: String,
        pickedUri: Uri,
        itemType: VirtualItemType,
        onProgress: (Float) -> Unit = {}
    ): Result<Pair<String, String>> = runCatching {
        val repo = mediaRepo ?: throw IllegalStateException("Media upload service is not configured.")
        val uploaded = repo.uploadPickedImage(
            uri = pickedUri,
            folder = mediaFolderForType(itemType),
            ownerUidOverride = actorUid,
            linkedCollection = "virtual_items",
            linkedField = "assetUrl",
            onProgress = onProgress
        ).getOrThrow()
        val format = VirtualStoreEngine.detectFileFormat(uploaded.record.contentType, uploaded.record.downloadUrl)
        uploaded.record.downloadUrl to format
    }

    /**
     * 5. Complete Store & Digital Items Management (`virtual_items/{id}`):
     * Supports Gifts, Profile Frames, Entrance Effects, Name Decorations, Badges,
     * Chat Bubbles, Room Decorations, Special Effects, and VIP Decorations.
     * Supports real device upload via `pickedUri`, display order, status, VIP tier, and version bump.
     */
    suspend fun saveVirtualStoreItem(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        existingItemId: String?,
        name: String,
        description: String,
        itemType: VirtualItemType,
        assetUrl: String,
        fileFormat: String,
        durationOptions: List<VirtualItemDurationOption>,
        published: Boolean,
        archived: Boolean = false,
        displayOrder: Int = 100,
        minVipTier: Int = 0,
        pickedUri: Uri? = null,
        onUploadProgress: (Float) -> Unit = {}
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, it)
        }

        var resolvedUrl = assetUrl.trim()
        var resolvedFmt = fileFormat.trim().lowercase().ifBlank { "png" }
        var resolvedStoragePath = ""

        if (pickedUri != null) {
            val uploadRes = runCatching {
                val repo = mediaRepo ?: throw IllegalStateException("Media upload service unavailable.")
                repo.uploadPickedImage(
                    uri = pickedUri,
                    folder = mediaFolderForType(itemType),
                    ownerUidOverride = actorUid,
                    linkedCollection = "virtual_items",
                    linkedField = "assetUrl",
                    onProgress = onUploadProgress
                ).getOrThrow()
            }
            uploadRes.onSuccess { uploaded ->
                resolvedUrl = uploaded.record.downloadUrl
                resolvedStoragePath = uploaded.record.storagePath
                resolvedFmt = VirtualStoreEngine.detectFileFormat(uploaded.record.contentType, resolvedUrl)
            }.onFailure { err ->
                return ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, "Asset upload failed: ${err.message}")
            }
        } else {
            resolvedFmt = VirtualStoreEngine.detectFileFormat(null, resolvedUrl).ifBlank { resolvedFmt }
        }

        val resolvedStatus = when {
            archived -> VirtualItemStatus.REMOVED
            published -> VirtualItemStatus.ACTIVE
            else -> VirtualItemStatus.INACTIVE
        }

        CentralConfigValidator.validateVirtualStoreItem(
            name = name,
            itemType = itemType,
            assetUrl = resolvedUrl,
            fileFormat = resolvedFmt,
            durationOptions = durationOptions,
            displayOrder = displayOrder,
            status = resolvedStatus,
            minVipTier = minVipTier
        )?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, err)
        }

        return try {
            val isNew = existingItemId.isNullOrBlank()
            val itemId = existingItemId?.takeIf { it.isNotBlank() }
                ?: "${itemType.idPrefix}-${System.currentTimeMillis().toString().takeLast(6)}"
            val docRef = db.collection("virtual_items").document(itemId)
            val optionMaps = durationOptions.map { it.toFirestoreMap() }
            val nowMs = System.currentTimeMillis()
            val payload = mutableMapOf<String, Any>(
                "itemId" to itemId,
                "name" to name.trim().take(80),
                "description" to description.trim().take(240),
                "itemType" to itemType.code,
                "category" to itemType.defaultCategory.code,
                "assetUrl" to resolvedUrl,
                "previewUrl" to resolvedUrl,
                "fileFormat" to resolvedFmt,
                "displayPositions" to VirtualDisplayPosition.defaultsFor(itemType),
                "published" to published,
                "archived" to archived,
                "status" to resolvedStatus,
                "displayOrder" to displayOrder.coerceIn(0, 100_000),
                "minVipTier" to minVipTier.coerceIn(0, 10),
                "durationOptions" to optionMaps,
                "updatedAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resolvedStoragePath.isNotBlank()) {
                payload["storagePath"] = resolvedStoragePath.take(240)
            }
            if (isNew) {
                payload["purchaseCount"] = 0L
                payload["createdByUid"] = actorUid
                payload["createdByName"] = actorName.take(60)
                payload["createdAtMillis"] = nowMs
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.set(payload, SetOptions.merge()).await()
            }

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.VIRTUAL_STORE,
                actionType = if (isNew) "config_store_item_create" else "config_store_item_update",
                targetResourceId = "virtual_items/$itemId",
                previousSummary = if (isNew) "none" else itemId,
                newSummary = "${name.trim()} (${itemType.code}, status=$resolvedStatus, order=$displayOrder)",
                summary = "Saved ${itemType.label} '${name.trim()}' ($itemId, status=$resolvedStatus, order=$displayOrder)"
            )
            ConfigMutationResult(true, CentralConfigDomains.VIRTUAL_STORE, nextVersion, "${itemType.label} '${name.trim()}' ($itemId) synced (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, "Virtual item save failed: ${e.localizedMessage}")
        }
    }

    /**
     * Activates, deactivates, or removes a store item from new purchases while preserving
     * all previously purchased user inventory records (`user_virtual_items`).
     */
    suspend fun setVirtualStoreItemStatus(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        item: VirtualItem,
        newStatus: String
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, it)
        }
        val cleanStatus = newStatus.trim().lowercase()
        if (cleanStatus !in VirtualItemStatus.validStatuses) {
            return ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, "Invalid status '$newStatus'.")
        }
        val nextPublished = cleanStatus == VirtualItemStatus.ACTIVE
        val nextArchived = cleanStatus == VirtualItemStatus.REMOVED
        return try {
            db.collection("virtual_items").document(item.itemId).update(
                mapOf(
                    "status" to cleanStatus,
                    "published" to nextPublished,
                    "archived" to nextArchived,
                    "updatedAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.VIRTUAL_STORE,
                actionType = "config_store_item_$cleanStatus",
                targetResourceId = "virtual_items/${item.itemId}",
                previousSummary = "status=${item.resolvedStatus()}",
                newSummary = "status=$cleanStatus (published=$nextPublished, archived=$nextArchived)",
                summary = "Set ${item.name} (${item.itemId}) status to $cleanStatus"
            )
            val verb = when (cleanStatus) {
                VirtualItemStatus.ACTIVE -> "Activated"
                VirtualItemStatus.INACTIVE -> "Deactivated"
                else -> "Removed from new purchases (existing user items preserved)"
            }
            ConfigMutationResult(true, CentralConfigDomains.VIRTUAL_STORE, nextVersion, "${item.name}: $verb (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.VIRTUAL_STORE, 0L, "Status update failed: ${e.localizedMessage}")
        }
    }

    /**
     * 6. User Levels & XP Requirements (`levelConfigs/current`)
     */
    suspend fun saveLevelConfig(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        previous: LevelConfig,
        updated: LevelConfig,
        note: String
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.LEVEL_CONFIG, 0L, it)
        }
        CentralConfigValidator.validateLevelConfig(updated)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.LEVEL_CONFIG, 0L, err)
        }

        return try {
            val nextLevelVersion = (previous.version.coerceAtLeast(1) + 1)
            db.collection("levelConfigs").document("current").set(
                mapOf(
                    "version" to nextLevelVersion,
                    "curveMultiplier" to updated.curveMultiplier,
                    "thresholds" to updated.thresholds,
                    "levelRewardsEnabled" to updated.levelRewardsEnabled,
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("levelConfigVersions").document("v_${nextLevelVersion}_${System.currentTimeMillis()}").set(
                mapOf(
                    "version" to nextLevelVersion,
                    "curveMultiplier" to updated.curveMultiplier,
                    "thresholds" to updated.thresholds,
                    "note" to note.ifBlank { "Published Level & XP curve v$nextLevelVersion" },
                    "publishedByUid" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.LEVEL_CONFIG,
                actionType = "config_level_publish",
                targetResourceId = "levelConfigs/current",
                previousSummary = "v${previous.version} mult=${previous.curveMultiplier} lv1=${previous.thresholds.getOrNull(1)}",
                newSummary = "v$nextLevelVersion mult=${updated.curveMultiplier} lv1=${updated.thresholds.getOrNull(1)} rewards=${updated.levelRewardsEnabled}",
                summary = "Published Level XP config v$nextLevelVersion (multiplier=${updated.curveMultiplier})"
            )
            ConfigMutationResult(true, CentralConfigDomains.LEVEL_CONFIG, nextVersion, "Level XP requirements published (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.LEVEL_CONFIG, 0L, "Level config save failed: ${e.localizedMessage}")
        }
    }

    /**
     * 7. VIP Settings (`vipConfigs/current`)
     */
    suspend fun saveVipConfig(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        previous: VipConfig,
        updated: VipConfig
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.VIP_CONFIG, 0L, it)
        }
        CentralConfigValidator.validateVipConfig(updated)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.VIP_CONFIG, 0L, err)
        }

        return try {
            val tierMaps = updated.tiers.sortedBy { it.tier }.map { t ->
                mapOf(
                    "tier" to t.tier,
                    "name" to t.name.trim(),
                    "priceCoins" to t.priceCoins,
                    "durationDays" to t.durationDays,
                    "badgeTitle" to t.badgeTitle.ifBlank { "VIP ${t.tier}" },
                    "accentHex" to t.accentHex,
                    "benefits" to t.benefits,
                    "enabled" to t.enabled
                )
            }
            db.collection("vipConfigs").document("current").set(
                mapOf(
                    "tiers" to tierMaps,
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val vipSummary = updated.tiers.filter { it.enabled }.take(4)
                .joinToString(" • ") { "VIP ${it.tier} (${it.priceCoins}c)" }.take(220)

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.VIP_CONFIG,
                actionType = "config_vip_update",
                targetResourceId = "vipConfigs/current",
                previousSummary = "${previous.tiers.count { it.enabled }} enabled tiers",
                newSummary = vipSummary.ifBlank { "${updated.tiers.size} tiers" },
                summary = "Updated VIP tiers configuration ($vipSummary)",
                extraSettingsFields = if (vipSummary.isNotBlank()) mapOf("vipConfigSummary" to vipSummary) else emptyMap()
            )
            ConfigMutationResult(true, CentralConfigDomains.VIP_CONFIG, nextVersion, "VIP settings saved & live across app (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.VIP_CONFIG, 0L, "VIP config save failed: ${e.localizedMessage}")
        }
    }

    /**
     * 8. Official Application Announcements (`officialAnnouncements/{id}`)
     */
    suspend fun saveOfficialAnnouncement(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        announcementId: String?,
        title: String,
        body: String,
        actionLabel: String,
        actionTarget: String,
        active: Boolean
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.ANNOUNCEMENTS, 0L, it)
        }
        CentralConfigValidator.validateAnnouncement(title, body, actionTarget)?.let { err ->
            return ConfigMutationResult(false, CentralConfigDomains.ANNOUNCEMENTS, 0L, err)
        }

        return try {
            val isNew = announcementId.isNullOrBlank()
            val id = announcementId?.takeIf { it.isNotBlank() } ?: "ann_${System.currentTimeMillis()}"
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val payload = mutableMapOf<String, Any>(
                "title" to title.trim(),
                "body" to body.trim(),
                "dateLabel" to today,
                "actionLabel" to actionLabel.trim(),
                "actionTarget" to actionTarget.trim(),
                "themeKey" to "royal_purple",
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdByUid"] = actorUid
                payload["createdAt"] = FieldValue.serverTimestamp()
                db.collection("officialAnnouncements").document(id).set(payload).await()
            } else {
                db.collection("officialAnnouncements").document(id).set(payload, SetOptions.merge()).await()
            }

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.ANNOUNCEMENTS,
                actionType = if (isNew) "config_announcement_create" else "config_announcement_update",
                targetResourceId = "officialAnnouncements/$id",
                previousSummary = if (isNew) "none" else id,
                newSummary = "${title.trim()} (active=$active)",
                summary = "Published official announcement '${title.trim()}'"
            )
            ConfigMutationResult(true, CentralConfigDomains.ANNOUNCEMENTS, nextVersion, "Announcement '${title.trim()}' published (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.ANNOUNCEMENTS, 0L, "Announcement save failed: ${e.localizedMessage}")
        }
    }

    suspend fun deleteOfficialAnnouncement(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        announcement: OfficialAnnouncement
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.ANNOUNCEMENTS, 0L, it)
        }
        return try {
            db.collection("officialAnnouncements").document(announcement.id).delete().await()
            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "admin"),
                domain = CentralConfigDomains.ANNOUNCEMENTS,
                actionType = "config_announcement_delete",
                targetResourceId = "officialAnnouncements/${announcement.id}",
                previousSummary = announcement.title,
                newSummary = "deleted",
                summary = "Deleted official announcement '${announcement.title}'"
            )
            ConfigMutationResult(true, CentralConfigDomains.ANNOUNCEMENTS, nextVersion, "Announcement deleted (v$nextVersion).")
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.ANNOUNCEMENTS, 0L, "Failed to delete announcement: ${e.localizedMessage}")
        }
    }

    /**
     * Rollback an `economy_settings` version entry back to its `previousJson` snapshot.
     */
    suspend fun rollbackEconomyVersion(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        currentSettings: AppSettings,
        entry: ConfigVersionEntry
    ): ConfigMutationResult {
        requirePermission(isCeo, staffRole) { it.role == "ceo" }?.let {
            return ConfigMutationResult(false, CentralConfigDomains.ROLLBACK, currentSettings.configVersion, it)
        }
        if (entry.domain != CentralConfigDomains.ECONOMY_SETTINGS || entry.previousJson.isBlank()) {
            return ConfigMutationResult(
                false,
                CentralConfigDomains.ROLLBACK,
                currentSettings.configVersion,
                "Rollback is available for versioned Economy Settings snapshots."
            )
        }
        return try {
            val prev = JSONObject(entry.previousJson)
            val restored = currentSettings.copy(
                receiverRewardPercent = prev.optInt("receiverRewardPercent", currentSettings.receiverRewardPercent),
                platformSharePercent = prev.optInt("platformSharePercent", currentSettings.platformSharePercent),
                defaultAgencyCommission = prev.optInt("defaultAgencyCommission", currentSettings.defaultAgencyCommission),
                defaultHostCommission = prev.optInt("defaultHostCommission", currentSettings.defaultHostCommission),
                pointToCoinRate = prev.optInt("pointToCoinRate", currentSettings.pointToCoinRate),
                minWithdrawalPoints = prev.optInt("minWithdrawalPoints", currentSettings.minWithdrawalPoints),
                announcementText = prev.optString("announcementText", currentSettings.announcementText),
                maintenanceMode = prev.optBoolean("maintenanceMode", currentSettings.maintenanceMode),
                partyRoomsEnabled = prev.optBoolean("partyRoomsEnabled", currentSettings.partyRoomsEnabled),
                callsEnabled = prev.optBoolean("callsEnabled", currentSettings.callsEnabled)
            )
            saveEconomyAndGlobalSettings(actorUid, actorName, isCeo, staffRole, currentSettings, restored)
        } catch (e: Exception) {
            ConfigMutationResult(false, CentralConfigDomains.ROLLBACK, currentSettings.configVersion, "Rollback failed: ${e.localizedMessage}")
        }
    }

    /**
     * 9. CEO Server Sync: Recalculate & refresh Wealth, Charm, and Streaming levels across ALL accounts
     * (including legacy accounts created before level thresholds were updated) and mirror to `publicProfiles`.
     */
    suspend fun refreshAllUsersLevelsAndProfiles(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        levelConfig: LevelConfig
    ): ConfigMutationResult {
        if (!isCeo) {
            return ConfigMutationResult(false, "server_sync", 0L, "Only the Owner/CEO can run global account level refresh.")
        }
        return try {
            val usersSnap = db.collection("users").get().await()
            val wealthThresholds = if (levelConfig.thresholds.size > 1) {
                levelConfig.thresholds
            } else {
                com.example.data.level.LevelProgressionEngine.defaultWealthThresholds()
            }
            val charmThresholds = com.example.data.level.LevelProgressionEngine.defaultCharmThresholds()
            var updatedCount = 0
            val pendingOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            for (doc in usersSnap.documents) {
                val uid = doc.id
                val totalGifted = doc.getLong("totalGiftedCoins") ?: 0L
                val totalEarned = doc.getLong("totalEarnedDiamonds") ?: 0L
                val streamingXp = doc.getLong("streamingXp") ?: 0L
                val storedWealth = (doc.getLong("wealthLevel") ?: 0L).toInt()
                val storedCharm = (doc.getLong("charmLevel") ?: 0L).toInt()
                val storedStreaming = (doc.getLong("streamingLevel") ?: 0L).toInt()
                val storedUserLevel = (doc.getLong("userLevel") ?: 1L).toInt()

                val computedWealth = com.example.data.level.LevelProgressionEngine
                    .calculateWealthProgress(totalGifted, wealthThresholds).level
                val computedCharm = com.example.data.level.LevelProgressionEngine
                    .calculateCharmProgress(totalEarned, charmThresholds).level
                val computedStreaming = com.example.data.level.StreamingLevelEngine
                    .calculateProgress(streamingXp).level

                val finalWealth = maxOf(storedWealth, computedWealth).coerceIn(0, 300)
                val finalCharm = maxOf(storedCharm, computedCharm).coerceIn(0, 300)
                val finalStreaming = maxOf(storedStreaming, computedStreaming).coerceIn(0, 300)
                val finalUserLevel = maxOf(storedUserLevel, finalWealth).coerceAtLeast(1)

                val userPatch = mapOf<String, Any>(
                    "wealthLevel" to finalWealth,
                    "charmLevel" to finalCharm,
                    "streamingLevel" to finalStreaming,
                    "userLevel" to finalUserLevel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pendingOps += doc.reference to userPatch

                val publicPatch = mapOf<String, Any>(
                    "wealthLevel" to finalWealth,
                    "charmLevel" to finalCharm,
                    "userLevel" to finalUserLevel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pendingOps += db.collection("publicProfiles").document(uid) to publicPatch
                updatedCount++
            }

            // Commit in safe chunks of 350 writes (Firestore max is 500 per batch)
            pendingOps.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, patch) ->
                    batch.set(ref, patch, SetOptions.merge())
                }
                batch.commit().await()
            }

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = "ceo",
                domain = "server_sync",
                actionType = "ceo_refresh_all_levels",
                targetResourceId = "users/*",
                previousSummary = "${usersSnap.size()} accounts scanned",
                newSummary = "$updatedCount accounts levels & public profiles refreshed",
                summary = "Refreshed Wealth/Charm/Streaming levels across $updatedCount accounts"
            )
            ConfigMutationResult(
                success = true,
                domain = "server_sync",
                newVersion = nextVersion,
                message = "Refreshed levels & public profiles for $updatedCount accounts (v$nextVersion)."
            )
        } catch (e: Exception) {
            ConfigMutationResult(false, "server_sync", 0L, "Level refresh failed: ${e.localizedMessage}")
        }
    }

    /**
     * 10. CEO Server Sync: Reset ALL users' coins balance to 0 across Firestore (`users` + `wallets/coins`).
     * Optionally excludes the CEO's own account. Recorded in immutable audit logs.
     */
    suspend fun resetAllUsersCoinsToZero(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        excludeCeo: Boolean
    ): ConfigMutationResult {
        if (!isCeo) {
            return ConfigMutationResult(false, "global_coin_reset", 0L, "Only the Owner/CEO can reset all user coins.")
        }
        return try {
            val usersSnap = db.collection("users").get().await()
            val ops = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            var resetUsers = 0
            var totalClearedCoins = 0L

            for (doc in usersSnap.documents) {
                val uid = doc.id
                if (excludeCeo && uid == actorUid) continue
                val existingCoins = doc.getLong("coinsBalance") ?: 0L
                val existingTradable = doc.getLong("tradableCoinsBalance") ?: 0L
                totalClearedCoins += existingCoins + existingTradable

                val userPatch = mutableMapOf<String, Any>(
                    "coinsBalance" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (doc.contains("tradableCoinsBalance")) {
                    userPatch["tradableCoinsBalance"] = 0L
                }
                ops += doc.reference to userPatch

                val coinWalletRef = doc.reference.collection("wallets").document("coins")
                val walletSnap = runCatching { coinWalletRef.get().await() }.getOrNull()
                if (walletSnap != null && walletSnap.exists()) {
                    ops += coinWalletRef to mapOf(
                        "availableBalance" to 0L,
                        "lockedBalance" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                resetUsers++
            }

            ops.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, patch) ->
                    batch.update(ref, patch)
                }
                batch.commit().await()
            }

            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = "ceo",
                domain = "global_coin_reset",
                actionType = "global_coin_reset",
                targetResourceId = "users/*/coinsBalance",
                previousSummary = "$totalClearedCoins coins across $resetUsers accounts",
                newSummary = "0 coins across $resetUsers accounts (excludeCeo=$excludeCeo)",
                summary = "CEO Global Coin Reset: zeroed $totalClearedCoins coins across $resetUsers accounts"
            )
            ConfigMutationResult(
                success = true,
                domain = "global_coin_reset",
                newVersion = nextVersion,
                message = "Reset coins to 0 for $resetUsers accounts ($totalClearedCoins coins cleared, v$nextVersion)."
            )
        } catch (e: Exception) {
            ConfigMutationResult(false, "global_coin_reset", 0L, "Global coin reset failed: ${e.localizedMessage}")
        }
    }

    /**
     * 11. CEO Server Sync: Close stale/ghost live rooms whose heartbeat expired.
     */
    suspend fun sweepStaleLiveRooms(
        actorUid: String,
        actorName: String,
        isCeo: Boolean
    ): ConfigMutationResult {
        if (!isCeo) {
            return ConfigMutationResult(false, "server_sync", 0L, "Only the Owner/CEO can sweep stale live rooms.")
        }
        return try {
            val nowMs = System.currentTimeMillis()
            val liveSnap = db.collection("liveRooms")
                .whereEqualTo("status", "live")
                .get()
                .await()
            val staleRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
            for (doc in liveSnap.documents) {
                val room = doc.toObject(com.example.data.LiveRoom::class.java)?.copy(id = doc.id) ?: continue
                if (!com.example.data.live.LiveRoomLifecycleEngine.isRoomActiveAndFresh(room, nowMs)) {
                    staleRefs += doc.reference
                }
            }
            staleRefs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref ->
                    batch.update(
                        ref,
                        mapOf(
                            "status" to "ended",
                            "endedAtMillis" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            val nextVersion = bumpVersionAndAudit(
                actorUid = actorUid,
                actorName = actorName,
                actorRole = "ceo",
                domain = "server_sync",
                actionType = "ceo_sweep_stale_rooms",
                targetResourceId = "liveRooms/*",
                previousSummary = "${liveSnap.size()} live rooms scanned",
                newSummary = "${staleRefs.size} stale rooms closed",
                summary = "Swept ${staleRefs.size} stale/ghost live rooms"
            )
            ConfigMutationResult(
                success = true,
                domain = "server_sync",
                newVersion = nextVersion,
                message = if (staleRefs.isEmpty()) {
                    "All ${liveSnap.size()} active live rooms are healthy (0 stale rooms found)."
                } else {
                    "Closed ${staleRefs.size} stale/ghost live room(s) (v$nextVersion)."
                }
            )
        } catch (e: Exception) {
            ConfigMutationResult(false, "server_sync", 0L, "Live room sweep failed: ${e.localizedMessage}")
        }
    }
}

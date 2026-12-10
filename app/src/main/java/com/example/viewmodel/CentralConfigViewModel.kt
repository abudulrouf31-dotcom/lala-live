package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.ResilientFlow.resilient
import com.example.data.AdminAuditLog
import com.example.data.AppSettings
import com.example.data.GiftCenterItem
import com.example.data.OfficialAnnouncement
import com.example.data.PromoBanner
import com.example.data.StaffRole
import com.example.data.config.CentralConfigCache
import com.example.data.config.CentralConfigDefaults
import com.example.data.config.CentralConfigRepository
import com.example.data.config.CoinPackageConfig
import com.example.data.config.ConfigMutationResult
import com.example.data.config.ConfigSyncMetadata
import com.example.data.config.ConfigVersionEntry
import android.net.Uri
import com.example.data.level.LevelConfig
import com.example.data.level.VipConfig
import com.example.data.media.FirebaseMediaRepository
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemType
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Centralized Configuration ViewModel powering both:
 *  - Live mobile app screens (authoritative coin packages, version sync metadata, cache invalidation)
 *  - In-APK Admin Configuration Center (all 16 settings domains with backend-confirmed save status)
 */
class CentralConfigViewModel(application: Application) : AndroidViewModel(application) {

    private val db = FirebaseFirestore.getInstance(application.getString(R.string.firestore_database_id))
    private val cache = CentralConfigCache(application)
    private val mediaRepo = FirebaseMediaRepository(application)
    private val repo = CentralConfigRepository(db, cache, mediaRepo)

    private val _appSettings = MutableStateFlow(cache.loadAppSettings() ?: AppSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _syncMetadata = MutableStateFlow(ConfigSyncMetadata(configVersion = cache.cachedConfigVersion().coerceAtLeast(1L)))
    val syncMetadata: StateFlow<ConfigSyncMetadata> = _syncMetadata.asStateFlow()

    private val _coinPackages = MutableStateFlow(
        cache.loadCoinPackages()?.filter { it.active }?.takeIf { it.isNotEmpty() }
            ?: CentralConfigDefaults.defaultCoinPackages
    )
    val coinPackages: StateFlow<List<CoinPackageConfig>> = _coinPackages.asStateFlow()

    // Admin-only full streams (including inactive/disabled/archived items)
    private val _adminCoinPackages = MutableStateFlow<List<CoinPackageConfig>>(emptyList())
    val adminCoinPackages: StateFlow<List<CoinPackageConfig>> = _adminCoinPackages.asStateFlow()

    private val _adminBanners = MutableStateFlow<List<PromoBanner>>(emptyList())
    val adminBanners: StateFlow<List<PromoBanner>> = _adminBanners.asStateFlow()

    private val _adminGifts = MutableStateFlow<List<GiftCenterItem>>(emptyList())
    val adminGifts: StateFlow<List<GiftCenterItem>> = _adminGifts.asStateFlow()

    private val _adminVirtualItems = MutableStateFlow<List<VirtualItem>>(emptyList())
    val adminVirtualItems: StateFlow<List<VirtualItem>> = _adminVirtualItems.asStateFlow()

    private val _adminAnnouncements = MutableStateFlow<List<OfficialAnnouncement>>(emptyList())
    val adminAnnouncements: StateFlow<List<OfficialAnnouncement>> = _adminAnnouncements.asStateFlow()

    private val _configVersions = MutableStateFlow<List<ConfigVersionEntry>>(emptyList())
    val configVersions: StateFlow<List<ConfigVersionEntry>> = _configVersions.asStateFlow()

    private val _configAuditLogs = MutableStateFlow<List<AdminAuditLog>>(emptyList())
    val configAuditLogs: StateFlow<List<AdminAuditLog>> = _configAuditLogs.asStateFlow()

    private val _savingDomain = MutableStateFlow<String?>(null)
    val savingDomain: StateFlow<String?> = _savingDomain.asStateFlow()

    private val _lastMutationResult = MutableStateFlow<ConfigMutationResult?>(null)
    val lastMutationResult: StateFlow<ConfigMutationResult?> = _lastMutationResult.asStateFlow()

    private var boundUid: String? = null
    private var publicJobs: List<Job> = emptyList()
    private var adminJobs: List<Job> = emptyList()

    fun bindSession(uid: String) {
        if (boundUid == uid && publicJobs.isNotEmpty()) return
        boundUid = uid
        publicJobs.forEach { it.cancel() }
        publicJobs = listOf(
            viewModelScope.launch {
                repo.observeAppSettings()
                    .resilient("central_app_settings", _appSettings.value to _syncMetadata.value)
                    .collect { (settings, meta) ->
                        _appSettings.value = settings
                        _syncMetadata.value = meta
                    }
            },
            viewModelScope.launch {
                repo.observeCoinPackages(includeInactive = false)
                    .resilient("central_coin_packages", CentralConfigDefaults.defaultCoinPackages)
                    .collect { _coinPackages.value = it }
            }
        )
    }

    fun startAdminStreams(isCeo: Boolean, staffRole: StaffRole?) {
        if (!isCeo && staffRole?.active != true) return
        if (adminJobs.isNotEmpty()) return
        adminJobs = listOf(
            viewModelScope.launch {
                repo.observeCoinPackages(includeInactive = true)
                    .resilient("admin_coin_packages", emptyList())
                    .collect { _adminCoinPackages.value = it }
            },
            viewModelScope.launch {
                repo.observeAllBannersForAdmin()
                    .resilient("admin_banners", emptyList())
                    .collect { _adminBanners.value = it }
            },
            viewModelScope.launch {
                repo.observeAllGiftsForAdmin()
                    .resilient("admin_gifts", emptyList())
                    .collect { _adminGifts.value = it }
            },
            viewModelScope.launch {
                repo.observeAllVirtualItemsForAdmin()
                    .resilient("admin_virtual_items", emptyList())
                    .collect { _adminVirtualItems.value = it }
            },
            viewModelScope.launch {
                repo.observeAllAnnouncementsForAdmin()
                    .resilient("admin_announcements", emptyList())
                    .collect { _adminAnnouncements.value = it }
            },
            viewModelScope.launch {
                repo.observeConfigVersions()
                    .resilient("admin_config_versions", emptyList())
                    .collect { _configVersions.value = it }
            },
            viewModelScope.launch {
                repo.observeConfigAuditLogs()
                    .resilient("admin_config_audit_logs", emptyList())
                    .collect { _configAuditLogs.value = it }
            }
        )
    }

    fun clearMutationResult() {
        _lastMutationResult.value = null
    }

    fun forceRefreshFromServer() {
        viewModelScope.launch {
            _savingDomain.value = "refresh"
            val res = repo.forceRefreshFromServer()
            _savingDomain.value = null
            res.onSuccess { meta ->
                _syncMetadata.value = meta
                _lastMutationResult.value = ConfigMutationResult(
                    success = true,
                    domain = "refresh",
                    newVersion = meta.configVersion,
                    message = "Cache invalidated & synced live config v${meta.configVersion} from server."
                )
            }.onFailure { err ->
                _lastMutationResult.value = ConfigMutationResult(
                    success = false,
                    domain = "refresh",
                    newVersion = _syncMetadata.value.configVersion,
                    message = "Server refresh failed: ${err.localizedMessage ?: "Offline"}"
                )
            }
        }
    }

    fun saveEconomySettings(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        updated: AppSettings
    ) {
        viewModelScope.launch {
            _savingDomain.value = "economy"
            val result = repo.saveEconomyAndGlobalSettings(
                actorUid = actorUid,
                actorName = actorName,
                isCeo = isCeo,
                staffRole = staffRole,
                previous = _appSettings.value,
                updated = updated
            )
            _savingDomain.value = null
            _lastMutationResult.value = result
        }
    }

    fun saveGift(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        item: GiftCenterItem,
        previous: GiftCenterItem?
    ) {
        viewModelScope.launch {
            _savingDomain.value = "gifts"
            _lastMutationResult.value = repo.saveGiftCatalogItem(actorUid, actorName, isCeo, staffRole, item, previous)
            _savingDomain.value = null
        }
    }

    fun removeGift(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        gift: GiftCenterItem
    ) {
        viewModelScope.launch {
            _savingDomain.value = "gifts"
            _lastMutationResult.value = repo.removeGiftCatalogItem(actorUid, actorName, isCeo, staffRole, gift)
            _savingDomain.value = null
        }
    }

    fun saveBanner(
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
    ) {
        viewModelScope.launch {
            _savingDomain.value = "banners"
            _lastMutationResult.value = repo.saveBanner(
                actorUid, actorName, isCeo, staffRole,
                bannerId, title, subtitle, placement, actionTarget, priority, active, mediaUrl, targetAudience
            )
            _savingDomain.value = null
        }
    }

    fun deleteBanner(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        banner: PromoBanner
    ) {
        viewModelScope.launch {
            _savingDomain.value = "banners"
            _lastMutationResult.value = repo.deleteBanner(actorUid, actorName, isCeo, staffRole, banner)
            _savingDomain.value = null
        }
    }

    fun saveCoinPackage(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        pkg: CoinPackageConfig
    ) {
        viewModelScope.launch {
            _savingDomain.value = "coin_packages"
            _lastMutationResult.value = repo.saveCoinPackage(
                actorUid, actorName, isCeo, staffRole, pkg, _adminCoinPackages.value
            )
            _savingDomain.value = null
        }
    }

    fun deleteCoinPackage(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        pkg: CoinPackageConfig
    ) {
        viewModelScope.launch {
            _savingDomain.value = "coin_packages"
            _lastMutationResult.value = repo.deleteCoinPackage(actorUid, actorName, isCeo, staffRole, pkg)
            _savingDomain.value = null
        }
    }

    fun saveVirtualStoreItem(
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
        pickedUri: Uri? = null
    ) {
        viewModelScope.launch {
            _savingDomain.value = "store"
            _lastMutationResult.value = repo.saveVirtualStoreItem(
                actorUid = actorUid,
                actorName = actorName,
                isCeo = isCeo,
                staffRole = staffRole,
                existingItemId = existingItemId,
                name = name,
                description = description,
                itemType = itemType,
                assetUrl = assetUrl,
                fileFormat = fileFormat,
                durationOptions = durationOptions,
                published = published,
                archived = archived,
                displayOrder = displayOrder,
                minVipTier = minVipTier,
                pickedUri = pickedUri
            )
            _savingDomain.value = null
        }
    }

    fun setVirtualStoreItemStatus(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        item: VirtualItem,
        newStatus: String
    ) {
        viewModelScope.launch {
            _savingDomain.value = "store"
            _lastMutationResult.value = repo.setVirtualStoreItemStatus(
                actorUid = actorUid,
                actorName = actorName,
                isCeo = isCeo,
                staffRole = staffRole,
                item = item,
                newStatus = newStatus
            )
            _savingDomain.value = null
        }
    }

    fun saveLevelConfig(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        previous: LevelConfig,
        updated: LevelConfig,
        note: String
    ) {
        viewModelScope.launch {
            _savingDomain.value = "levels"
            _lastMutationResult.value = repo.saveLevelConfig(actorUid, actorName, isCeo, staffRole, previous, updated, note)
            _savingDomain.value = null
        }
    }

    fun saveVipConfig(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        previous: VipConfig,
        updated: VipConfig
    ) {
        viewModelScope.launch {
            _savingDomain.value = "vip"
            _lastMutationResult.value = repo.saveVipConfig(actorUid, actorName, isCeo, staffRole, previous, updated)
            _savingDomain.value = null
        }
    }

    fun saveAnnouncement(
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
    ) {
        viewModelScope.launch {
            _savingDomain.value = "announcements"
            _lastMutationResult.value = repo.saveOfficialAnnouncement(
                actorUid, actorName, isCeo, staffRole, announcementId, title, body, actionLabel, actionTarget, active
            )
            _savingDomain.value = null
        }
    }

    fun deleteAnnouncement(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        announcement: OfficialAnnouncement
    ) {
        viewModelScope.launch {
            _savingDomain.value = "announcements"
            _lastMutationResult.value = repo.deleteOfficialAnnouncement(actorUid, actorName, isCeo, staffRole, announcement)
            _savingDomain.value = null
        }
    }

    fun rollbackVersion(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        entry: ConfigVersionEntry
    ) {
        viewModelScope.launch {
            _savingDomain.value = "rollback"
            _lastMutationResult.value = repo.rollbackEconomyVersion(
                actorUid, actorName, isCeo, staffRole, _appSettings.value, entry
            )
            _savingDomain.value = null
        }
    }

    fun refreshAllUsersLevels(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        levelConfig: LevelConfig
    ) {
        viewModelScope.launch {
            _savingDomain.value = "server_sync"
            _lastMutationResult.value = repo.refreshAllUsersLevelsAndProfiles(
                actorUid = actorUid,
                actorName = actorName,
                isCeo = isCeo,
                levelConfig = levelConfig
            )
            _savingDomain.value = null
        }
    }

    fun resetAllUsersCoinsToZero(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        excludeCeo: Boolean
    ) {
        viewModelScope.launch {
            _savingDomain.value = "global_coin_reset"
            _lastMutationResult.value = repo.resetAllUsersCoinsToZero(
                actorUid = actorUid,
                actorName = actorName,
                isCeo = isCeo,
                excludeCeo = excludeCeo
            )
            _savingDomain.value = null
        }
    }

    fun sweepStaleLiveRooms(
        actorUid: String,
        actorName: String,
        isCeo: Boolean
    ) {
        viewModelScope.launch {
            _savingDomain.value = "server_sync"
            _lastMutationResult.value = repo.sweepStaleLiveRooms(
                actorUid = actorUid,
                actorName = actorName,
                isCeo = isCeo
            )
            _savingDomain.value = null
        }
    }

    fun stopAll() {
        publicJobs.forEach { it.cancel() }
        adminJobs.forEach { it.cancel() }
        publicJobs = emptyList()
        adminJobs = emptyList()
        boundUid = null
    }

    override fun onCleared() {
        stopAll()
        super.onCleared()
    }
}

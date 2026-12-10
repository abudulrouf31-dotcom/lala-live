package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import com.example.data.media.MediaUploadState
import com.example.data.virtualstore.UserVirtualItem
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemType
import com.example.data.virtualstore.VirtualStoreCategory
import com.example.data.virtualstore.VirtualStoreRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class VirtualStoreViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = VirtualStoreRepository(application)
    private val auth = FirebaseAuth.getInstance()

    private val _allVirtualItems = MutableStateFlow<List<VirtualItem>>(emptyList())
    val allVirtualItems: StateFlow<List<VirtualItem>> = _allVirtualItems.asStateFlow()

    private val _storeItems = MutableStateFlow<List<VirtualItem>>(emptyList())
    val storeItems: StateFlow<List<VirtualItem>> = _storeItems.asStateFlow()

    private val _myCollection = MutableStateFlow<List<UserVirtualItem>>(emptyList())
    val myCollection: StateFlow<List<UserVirtualItem>> = _myCollection.asStateFlow()

    private val _allAssignments = MutableStateFlow<List<UserVirtualItem>>(emptyList())
    val allAssignments: StateFlow<List<UserVirtualItem>> = _allAssignments.asStateFlow()

    private val _uploadState = MutableStateFlow<MediaUploadState>(MediaUploadState.Idle)
    val uploadState: StateFlow<MediaUploadState> = _uploadState.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var storeJob: Job? = null
    private var myCollectionJob: Job? = null
    private var adminItemsJob: Job? = null
    private var adminAssignmentsJob: Job? = null
    private var boundUid: String? = null
    private var boundAdmin: Boolean = false

    fun bindSession(uid: String?, isAdmin: Boolean) {
        if (uid.isNullOrBlank()) {
            storeJob?.cancel(); myCollectionJob?.cancel()
            adminItemsJob?.cancel(); adminAssignmentsJob?.cancel()
            boundUid = null; boundAdmin = false
            _storeItems.value = emptyList()
            _myCollection.value = emptyList()
            _allVirtualItems.value = emptyList()
            _allAssignments.value = emptyList()
            return
        }
        if (uid != boundUid) {
            boundUid = uid
            storeJob?.cancel()
            myCollectionJob?.cancel()
            storeJob = viewModelScope.launch {
                com.example.core.ResilientFlow.run { repo.observePublishedStoreItems().resilient("vstore_published", emptyList()) }
                    .collect { _storeItems.value = it }
            }
            myCollectionJob = viewModelScope.launch {
                com.example.core.ResilientFlow.run { repo.observeUserVirtualItems(uid).resilient("vstore_my_items", emptyList()) }
                    .collect { _myCollection.value = it }
            }
        }
        // Keep CEO global admin virtual-store & assignments listeners lazy until Admin Store opens
        if (!isAdmin && boundAdmin) {
            pauseAdminStreams()
        }
    }

    fun ensureAdminStreamsStarted() {
        if (boundAdmin || boundUid.isNullOrBlank()) return
        boundAdmin = true
        adminItemsJob?.cancel()
        adminAssignmentsJob?.cancel()
        adminItemsJob = viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAllVirtualItems().resilient("vstore_admin_items", emptyList()) }
                .collect { _allVirtualItems.value = it }
        }
        adminAssignmentsJob = viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAllAssignments().resilient("vstore_admin_assign", emptyList()) }
                .collect { _allAssignments.value = it }
        }
    }

    fun pauseAdminStreams() {
        boundAdmin = false
        adminItemsJob?.cancel(); adminItemsJob = null
        adminAssignmentsJob?.cancel(); adminAssignmentsJob = null
    }

    fun clearToast() {
        _toast.value = null
    }

    fun clearUploadState() {
        _uploadState.value = MediaUploadState.Idle
    }

    fun createVirtualItem(
        actorName: String,
        name: String,
        description: String,
        type: VirtualItemType,
        category: VirtualStoreCategory,
        pickedUri: Uri?,
        directAssetUrl: String?,
        displayPositions: List<String>,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        animationDurationMs: Int,
        visibilityDurationMs: Int,
        entryPosition: String,
        textEffect: String,
        showUserId: Boolean,
        showNickname: Boolean,
        soundEnabled: Boolean,
        applicableRoles: List<String>,
        applicableRoomTypes: List<String>,
        durationOptions: List<VirtualItemDurationOption>,
        featured: Boolean,
        limitedEdition: Boolean,
        newArrival: Boolean,
        popular: Boolean,
        published: Boolean,
        onSuccess: (VirtualItem) -> Unit = {}
    ) {
        val actorUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _busy.value = true
            _uploadState.value = MediaUploadState.Preparing("Preparing ${type.label} asset...")
            val res = repo.createVirtualItem(
                actorUid = actorUid,
                actorName = actorName,
                name = name,
                description = description,
                type = type,
                category = category,
                pickedUri = pickedUri,
                directAssetUrl = directAssetUrl,
                displayPositions = displayPositions,
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                animationDurationMs = animationDurationMs,
                visibilityDurationMs = visibilityDurationMs,
                entryPosition = entryPosition,
                textEffect = textEffect,
                showUserId = showUserId,
                showNickname = showNickname,
                soundEnabled = soundEnabled,
                applicableRoles = applicableRoles,
                applicableRoomTypes = applicableRoomTypes,
                durationOptions = durationOptions,
                featured = featured,
                limitedEdition = limitedEdition,
                newArrival = newArrival,
                popular = popular,
                published = published,
                onUploadProgress = { p ->
                    _uploadState.value = MediaUploadState.Uploading(p, "Uploading ${type.label}...")
                }
            )
            _busy.value = false
            res.onSuccess { created ->
                _uploadState.value = MediaUploadState.Success(created.assetUrl, "${created.itemId} published!")
                _toast.value = "Created ${created.name} (${created.itemId})"
                onSuccess(created)
            }.onFailure { err ->
                val msg = err.message ?: "Failed to create item"
                _uploadState.value = MediaUploadState.Error(msg, "Upload failed")
                _toast.value = msg
            }
        }
    }

    fun updateVirtualItem(
        actorName: String,
        existing: VirtualItem,
        newName: String = existing.name,
        newDescription: String = existing.description,
        newCategory: String = existing.category,
        newScale: Float = existing.scale,
        newDisplayPositions: List<String> = existing.displayPositions,
        newEntryPosition: String = existing.entryPosition,
        newAnimationDurationMs: Int = existing.animationDurationMs,
        newVisibilityDurationMs: Int = existing.visibilityDurationMs,
        newTextEffect: String = existing.textEffect,
        newShowUserId: Boolean = existing.showUserId,
        newShowNickname: Boolean = existing.showNickname,
        newSoundEnabled: Boolean = existing.soundEnabled,
        newDurationOptions: List<VirtualItemDurationOption> = existing.durationOptions,
        newFeatured: Boolean = existing.featured,
        newLimitedEdition: Boolean = existing.limitedEdition,
        newNewArrival: Boolean = existing.newArrival,
        newPopular: Boolean = existing.popular,
        newPublished: Boolean = existing.published,
        newArchived: Boolean = existing.archived,
        replacementImageUri: Uri? = null,
        onDone: () -> Unit = {}
    ) {
        val actorUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.updateVirtualItem(
                actorUid = actorUid,
                actorName = actorName,
                existing = existing,
                newName = newName,
                newDescription = newDescription,
                newCategory = newCategory,
                newScale = newScale,
                newDisplayPositions = newDisplayPositions,
                newEntryPosition = newEntryPosition,
                newAnimationDurationMs = newAnimationDurationMs,
                newVisibilityDurationMs = newVisibilityDurationMs,
                newTextEffect = newTextEffect,
                newShowUserId = newShowUserId,
                newShowNickname = newShowNickname,
                newSoundEnabled = newSoundEnabled,
                newDurationOptions = newDurationOptions,
                newFeatured = newFeatured,
                newLimitedEdition = newLimitedEdition,
                newNewArrival = newNewArrival,
                newPopular = newPopular,
                newPublished = newPublished,
                newArchived = newArchived,
                replacementImageUri = replacementImageUri,
                onUploadProgress = { p ->
                    _uploadState.value = MediaUploadState.Uploading(p, "Replacing asset...")
                }
            )
            _busy.value = false
            res.onSuccess {
                _uploadState.value = MediaUploadState.Idle
                _toast.value = "Updated ${existing.itemId}"
                onDone()
            }.onFailure { err ->
                _toast.value = err.message ?: "Update failed"
            }
        }
    }

    fun purchaseItem(
        buyer: UserProfile,
        itemId: String,
        optionId: String,
        onSuccess: (UserVirtualItem) -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = repo.purchaseVirtualItem(buyer, itemId, optionId)
            res.onSuccess { purchased ->
                val equipRes = repo.setItemEquipped(purchased, true, _myCollection.value + purchased)
                _busy.value = false
                if (equipRes.isSuccess) {
                    _toast.value = "Purchased & applied ${purchased.itemName} (${purchased.durationLabel}) to your profile!"
                } else {
                    _toast.value = "Purchased ${purchased.itemName} (${purchased.durationLabel})! Tap Apply in My Collection."
                }
                onSuccess(purchased.copy(equipped = equipRes.isSuccess))
            }.onFailure { err ->
                _busy.value = false
                _toast.value = err.message ?: "Purchase failed"
            }
        }
    }

    fun assignItemToUser(
        actorName: String,
        targetUser: UserProfile,
        item: VirtualItem,
        durationLabel: String,
        durationDays: Int,
        isPaidAssignment: Boolean,
        chargeCoins: Long,
        autoEquip: Boolean,
        onSuccess: (String) -> Unit = {}
    ) {
        val actorUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.assignVirtualItemByCeo(
                actorUid = actorUid,
                actorName = actorName,
                targetUser = targetUser,
                item = item,
                durationLabel = durationLabel,
                durationDays = durationDays,
                isPaidAssignment = isPaidAssignment,
                chargeCoins = chargeCoins,
                autoEquip = autoEquip
            )
            _busy.value = false
            res.onSuccess { asnId ->
                _toast.value = "Assigned ${item.name} to ${targetUser.displayName} ($asnId)"
                onSuccess(asnId)
            }.onFailure { err ->
                _toast.value = err.message ?: "Assignment failed"
            }
        }
    }

    fun extendAssignment(actorName: String, assignment: UserVirtualItem, addDays: Int) {
        val actorUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.extendUserVirtualItem(actorUid, actorName, assignment, addDays)
            _busy.value = false
            res.onSuccess {
                _toast.value = "Extended ${assignment.itemName} for ${assignment.userName}"
            }.onFailure { err ->
                _toast.value = err.message ?: "Extend failed"
            }
        }
    }

    fun revokeAssignment(actorName: String, assignment: UserVirtualItem, reason: String) {
        val actorUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.revokeUserVirtualItem(actorUid, actorName, assignment, reason)
            _busy.value = false
            res.onSuccess {
                _toast.value = "Revoked ${assignment.itemName} from ${assignment.userName}"
            }.onFailure { err ->
                _toast.value = err.message ?: "Revoke failed"
            }
        }
    }

    fun replaceAssignment(actorName: String, assignment: UserVirtualItem, replacement: VirtualItem) {
        val actorUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.replaceUserVirtualItem(actorUid, actorName, assignment, replacement)
            _busy.value = false
            res.onSuccess {
                _toast.value = "Replaced ${assignment.itemId} with ${replacement.itemId}"
            }.onFailure { err ->
                _toast.value = err.message ?: "Replace failed"
            }
        }
    }

    fun toggleEquipItem(item: UserVirtualItem, equip: Boolean) {
        viewModelScope.launch {
            _busy.value = true
            val res = repo.setItemEquipped(item, equip, _myCollection.value)
            _busy.value = false
            res.onSuccess {
                _toast.value = if (equip) "Activated ${item.itemName}!" else "Deactivated ${item.itemName}"
            }.onFailure { err ->
                _toast.value = err.message ?: "Could not update equipped status"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        bindSession(null, false)
    }

    companion object {
        fun factory(application: Application): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return VirtualStoreViewModel(application) as T
                }
            }
    }
}

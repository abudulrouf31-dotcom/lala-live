package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CEO_ADMIN_EMAIL
import com.example.data.UserProfile
import com.example.data.faceverification.FaceRequestType
import com.example.data.faceverification.FaceVerificationLog
import com.example.data.faceverification.FaceVerificationRepository
import com.example.data.faceverification.FaceVerificationRequest
import com.example.data.faceverification.FaceVerificationStatus
import com.example.data.faceverification.LivenessChallenge
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

sealed interface FaceVerificationUiState {
    data object Idle : FaceVerificationUiState
    data class Processing(
        val stepLabel: String,
        val stepIndex: Int = 1,
        val totalSteps: Int = 5,
        val startedAtMillis: Long = System.currentTimeMillis()
    ) : FaceVerificationUiState

    data class VerifiedSuccess(
        val matchScore: Double,
        val livenessScore: Double,
        val summary: String,
        val verificationId: String = "",
        val verifiedAtMillis: Long = System.currentTimeMillis()
    ) : FaceVerificationUiState

    data class DuplicateDetected(
        val requestId: String,
        val message: String,
        val matchedLalaId: String,
        val similarityScore: Double
    ) : FaceVerificationUiState

    data class CeoReviewPending(
        val requestId: String,
        val requestType: FaceRequestType,
        val message: String
    ) : FaceVerificationUiState

    data class RetryNeeded(
        val reason: String,
        val matchScore: Double,
        val livenessScore: Double
    ) : FaceVerificationUiState

    data class Error(val message: String) : FaceVerificationUiState
}

/**
 * Lifecycle-safe ViewModel managing user Face Verification flows and the
 * CEO Face Verification Management dashboard.
 */
class FaceVerificationViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = FaceVerificationRepository(application.applicationContext)

    val uid: String = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
    val isCeo: Boolean = runCatching {
        val user = Firebase.auth.currentUser
        user?.email.equals(CEO_ADMIN_EMAIL, ignoreCase = true) && user?.isEmailVerified == true
    }.getOrDefault(false)

    private val _uiState = MutableStateFlow<FaceVerificationUiState>(FaceVerificationUiState.Idle)
    val uiState: StateFlow<FaceVerificationUiState> = _uiState.asStateFlow()

    private val _myRequests = MutableStateFlow<List<FaceVerificationRequest>>(emptyList())
    val myRequests: StateFlow<List<FaceVerificationRequest>> = _myRequests.asStateFlow()

    private val _ceoAllRequests = MutableStateFlow<List<FaceVerificationRequest>>(emptyList())
    val ceoAllRequests: StateFlow<List<FaceVerificationRequest>> = _ceoAllRequests.asStateFlow()

    private val _ceoLogs = MutableStateFlow<List<FaceVerificationLog>>(emptyList())
    val ceoLogs: StateFlow<List<FaceVerificationLog>> = _ceoLogs.asStateFlow()

    private val _ceoActionBusy = MutableStateFlow(false)
    val ceoActionBusy: StateFlow<Boolean> = _ceoActionBusy.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private var userRequestsJob: Job? = null
    private var ceoRequestsJob: Job? = null
    private var ceoLogsJob: Job? = null
    private var verificationJob: Job? = null
    private var userObserverStarted = false
    private var ceoJobsStarted = false

    fun ensureUserObserverStarted() {
        if (uid.isBlank() || userObserverStarted) return
        userObserverStarted = true
        userRequestsJob?.cancel()
        userRequestsJob = viewModelScope.launch {
            repo.observeMyRequests(uid)
                .catch { e ->
                    if (e is CancellationException) throw e
                }
                .collect { list ->
                    _myRequests.value = list
                }
        }
    }

    fun startCeoObservers() {
        if (!isCeo || ceoJobsStarted) return
        ceoJobsStarted = true
        ceoRequestsJob?.cancel()
        ceoRequestsJob = viewModelScope.launch {
            repo.observeAllRequestsForCeo()
                .catch { e ->
                    if (e is CancellationException) throw e
                    _bannerMessage.value = "Unable to stream verification queue: ${e.message}"
                }
                .collect { _ceoAllRequests.value = it }
        }
        viewModelScope.launch {
            repo.observeAllLogsForCeo()
                .catch { e ->
                    if (e is CancellationException) throw e
                }
                .collect { _ceoLogs.value = it }
        }
    }

    fun resetUiState() {
        verificationJob?.cancel()
        verificationJob = null
        _uiState.value = FaceVerificationUiState.Idle
    }

    fun cancelVerification() {
        verificationJob?.cancel()
        verificationJob = null
        _uiState.value = FaceVerificationUiState.Idle
    }

    fun clearBannerMessage() {
        _bannerMessage.value = null
    }

    fun submitLiveVerification(
        profile: UserProfile,
        profilePhotoUri: Uri? = null,
        profilePhotoBitmap: Bitmap? = null,
        liveNeutralBitmap: Bitmap,
        liveChallengeBitmap: Bitmap,
        challenge: LivenessChallenge,
        isReplacementIntent: Boolean,
        appealReason: String = "",
        policy: com.example.data.faceverification.FaceVerificationPolicy = com.example.data.faceverification.FaceVerificationPolicy(),
        roleContext: String = "account"
    ) {
        if (_uiState.value is FaceVerificationUiState.Processing) return
        val startedMs = System.currentTimeMillis()
        verificationJob?.cancel()
        verificationJob = viewModelScope.launch {
            _uiState.value = FaceVerificationUiState.Processing(
                stepLabel = "Step 1/5: Checking lighting, focus & active liveness...",
                stepIndex = 1,
                totalSteps = 5,
                startedAtMillis = startedMs
            )
            val result = try {
                kotlinx.coroutines.withTimeout(85_000L) {
                    repo.submitLiveFaceVerification(
                        profile = profile,
                        profilePhotoUri = profilePhotoUri,
                        profilePhotoBitmap = profilePhotoBitmap,
                        liveNeutralBitmap = liveNeutralBitmap,
                        liveChallengeBitmap = liveChallengeBitmap,
                        challenge = challenge,
                        isReplacementIntent = isReplacementIntent,
                        appealReason = appealReason,
                        policy = policy,
                        roleContext = roleContext,
                        onProgress = { idx, total, label ->
                            _uiState.value = FaceVerificationUiState.Processing(
                                stepLabel = label,
                                stepIndex = idx,
                                totalSteps = total,
                                startedAtMillis = startedMs
                            )
                        }
                    )
                }
            } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
                Result.failure(
                    IllegalStateException("Face verification timed out after 85 seconds. Please check your internet connection and tap Retry.")
                )
            } catch (ce: CancellationException) {
                _uiState.value = FaceVerificationUiState.Idle
                throw ce
            }

            result.onSuccess { outcome ->
                _uiState.value = when (outcome) {
                    is FaceVerificationRepository.VerificationSubmissionOutcome.VerifiedNow ->
                        FaceVerificationUiState.VerifiedSuccess(
                            matchScore = outcome.matchScore,
                            livenessScore = outcome.livenessScore,
                            summary = outcome.summary,
                            verificationId = outcome.requestId,
                            verifiedAtMillis = outcome.verifiedAtMillis
                        )
                    is FaceVerificationRepository.VerificationSubmissionOutcome.DuplicateDetected ->
                        FaceVerificationUiState.DuplicateDetected(
                            requestId = outcome.requestId,
                            message = outcome.message,
                            matchedLalaId = outcome.matchedLalaId,
                            similarityScore = outcome.similarityScore
                        )
                    is FaceVerificationRepository.VerificationSubmissionOutcome.SubmittedForCeoApproval ->
                        FaceVerificationUiState.CeoReviewPending(
                            requestId = outcome.requestId,
                            requestType = outcome.requestType,
                            message = outcome.message
                        )
                    is FaceVerificationRepository.VerificationSubmissionOutcome.RejectedRetryable ->
                        FaceVerificationUiState.RetryNeeded(
                            reason = outcome.reason,
                            matchScore = outcome.matchScore,
                            livenessScore = outcome.livenessScore
                        )
                }
            }.onFailure { err ->
                _uiState.value = FaceVerificationUiState.Error(
                    err.message ?: "Face verification failed. Please try again."
                )
            }
        }
    }

    fun submitDuplicateAppealToCeo(requestId: String, appealReason: String) {
        viewModelScope.launch {
            _uiState.value = FaceVerificationUiState.Processing("Sending CEO approval request...")
            repo.submitDuplicateAppealToCeo(requestId, appealReason)
                .onSuccess {
                    _uiState.value = FaceVerificationUiState.CeoReviewPending(
                        requestId = requestId,
                        requestType = FaceRequestType.DUPLICATE_EXCEPTION,
                        message = "Your appeal has been sent directly to the CEO Admin Panel for manual review."
                    )
                }
                .onFailure { err ->
                    _uiState.value = FaceVerificationUiState.Error(
                        err.message ?: "Could not submit CEO appeal."
                    )
                }
        }
    }

    // --- CEO ACTIONS ---

    fun ceoApprove(request: FaceVerificationRequest, ceoName: String, note: String) {
        if (!isCeo || _ceoActionBusy.value) return
        viewModelScope.launch {
            _ceoActionBusy.value = true
            repo.ceoApproveRequest(request, ceoName, note)
                .onSuccess {
                    _bannerMessage.value = "Approved ${request.userName} (ID ${request.userLalaId}) — Face Verified & Blue Tick activated."
                }
                .onFailure { err ->
                    _bannerMessage.value = "Approval failed: ${err.message}"
                }
            _ceoActionBusy.value = false
        }
    }

    fun ceoRejectAndBlock(request: FaceVerificationRequest, ceoName: String, note: String) {
        if (!isCeo || _ceoActionBusy.value) return
        viewModelScope.launch {
            _ceoActionBusy.value = true
            repo.ceoRejectAndBlockRequest(request, ceoName, note)
                .onSuccess {
                    _bannerMessage.value = "Rejected & permanently blocked face registration for ${request.userName} (ID ${request.userLalaId})."
                }
                .onFailure { err ->
                    _bannerMessage.value = "Rejection failed: ${err.message}"
                }
            _ceoActionBusy.value = false
        }
    }

    fun ceoSuspendSuspiciousAccount(request: FaceVerificationRequest, ceoName: String, reason: String) {
        if (!isCeo || _ceoActionBusy.value) return
        viewModelScope.launch {
            _ceoActionBusy.value = true
            repo.ceoSuspendSuspiciousAccount(request, ceoName, reason)
                .onSuccess {
                    _bannerMessage.value = "Suspended account ${request.userName} (ID ${request.userLalaId}) and revoked verification."
                }
                .onFailure { err ->
                    _bannerMessage.value = "Suspension failed: ${err.message}"
                }
            _ceoActionBusy.value = false
        }
    }

    fun pendingCeoCount(): Int = _ceoAllRequests.value.count {
        val st = FaceVerificationStatus.fromCode(it.status)
        st == FaceVerificationStatus.CEO_APPROVAL_REQUIRED ||
            st == FaceVerificationStatus.DUPLICATE_DETECTED ||
            st == FaceVerificationStatus.PENDING_VERIFICATION
    }
}

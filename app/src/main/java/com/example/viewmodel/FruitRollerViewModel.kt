package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import com.example.data.game.FruitPayoutBreakdown
import com.example.data.game.FruitRollerActivePlayer
import com.example.data.game.FruitRollerAuditLog
import com.example.data.game.FruitRollerBet
import com.example.data.game.FruitRollerConfig
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitRollerPayout
import com.example.data.game.FruitRollerRankEntry
import com.example.data.game.FruitRollerRepository
import com.example.data.game.FruitRollerRound
import com.example.data.game.FruitRoundPhase
import com.example.data.game.RoundSettlementSummary
import com.example.data.game.SpecialLuckMode
import com.example.data.game.SynchronizedRoundWindow
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.ui.game.FruitRollerSoundManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class FruitBetPopEvent(
    val fruitId: String,
    val amount: Long,
    val nonce: Long
)

data class FruitRollerUiState(
    val config: FruitRollerConfig = FruitRollerConfig(),
    val roundWindow: SynchronizedRoundWindow = FruitRollerEngine.computeSynchronizedRoundWindow(
        LiveRoomLifecycleEngine.calibratedNowMillis(),
        FruitRollerConfig()
    ),
    val activeRoundResult: FruitRollerRound? = null,
    val resolvedRoundForDisplay: FruitRollerRound? = null,
    val recentRounds: List<FruitRollerRound> = emptyList(),
    val currentRoundBets: List<FruitRollerBet> = emptyList(),
    val userBetHistory: List<FruitRollerBet> = emptyList(),
    val userPayoutHistory: List<FruitRollerPayout> = emptyList(),
    val activePlayers: List<FruitRollerActivePlayer> = emptyList(),
    val topFivePlayers: List<FruitRollerActivePlayer> = emptyList(),
    val activePlayersCount: Int = 1,
    val leaderboard: List<FruitRollerRankEntry> = emptyList(),
    val auditLogs: List<FruitRollerAuditLog> = emptyList(),
    val selectedChip: Long = 100L,
    val focusedFruitId: String = "apple",
    val focusedBreakdown: FruitPayoutBreakdown? = null,
    val userBetsByFruit: Map<String, Long> = emptyMap(),
    val tableBetsByFruit: Map<String, Long> = emptyMap(),
    val totalTablePotCoins: Long = 0L,
    val previousRoundUserBets: Map<String, Long> = emptyMap(),
    val activePointerIndices: List<Int> = listOf(1),
    val specialModeBanner: SpecialLuckMode = SpecialLuckMode.NONE,
    val showWinOverlay: Boolean = false,
    val resultPopupDismissedForRoundId: String = "",
    val lastSettlement: RoundSettlementSummary? = null,
    val hotFruitIds: List<String> = emptyList(),
    val coldFruitIds: List<String> = emptyList(),
    val winStreak: Int = 0,
    val sessionNetProfitCoins: Long = 0L,
    val autoBetEnabled: Boolean = false,
    val lastBetPopEvent: FruitBetPopEvent? = null,
    val soundEnabled: Boolean = true,
    val liveWalletCoins: Long? = null,
    val stagingTestBalance: Long = 50_000L,
    val pendingBetCoinsDelta: Long = 0L,
    val isPlacingBet: Boolean = false,
    val showInsufficientCoinsDialog: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null
)

/**
 * Real-time multiplayer ViewModel for FRUIT ROLLER.
 * Guarantees instant 0ms optimistic bet numbering merged cleanly with Firestore snapshots,
 * immediate large-scale WIN/LOSS result popups, Double (2x) & Auto-Bet, Hot/Cold fruit trends,
 * win streaks, and idempotent wallet settlements across all players.
 */
class FruitRollerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FruitRollerRepository(application)
    private val sound = FruitRollerSoundManager()

    private val _uiState = MutableStateFlow(FruitRollerUiState())
    val uiState: StateFlow<FruitRollerUiState> = _uiState.asStateFlow()

    private var currentProfile: UserProfile? = null
    private var clockJob: Job? = null
    private var roundBetsJob: Job? = null
    private var roundDocJob: Job? = null
    private var userHistoryJobs: List<Job> = emptyList()
    private var startedCoreCollectors = false

    private var observedRoundId: String = ""
    private var resolvedRequestedRoundId: String = ""
    private var autoBetTriggeredRoundId: String = ""
    private val settledRoundIds = mutableSetOf<String>()

    // Instant local tracking merged with Firestore snapshot so numbering NEVER drops back to 0/0
    // during an active round and ALWAYS resets cleanly to 0/0 when a new round begins!
    private var remoteRoundBets: List<FruitRollerBet> = emptyList()
    private val localConfirmedBetsById = linkedMapOf<String, FruitRollerBet>()
    private val pendingOptimisticByFruit = linkedMapOf<String, Long>()
    private var remoteRecentRounds: List<FruitRollerRound> = emptyList()
    private val localResolvedRoundsById = linkedMapOf<String, FruitRollerRound>()
    private var betPopNonce = 0L

    private var lastCountdownTickSec: Int = -1
    private var lastPointerTickIndex: Int = -1
    private var lastSpecialChimeRoundId: String = ""
    private var lastWinFanfareRoundId: String = ""
    private var lastPresenceHeartbeatMs: Long = 0L

    private fun resolveEffectiveUid(profile: UserProfile? = currentProfile): String =
        profile?.userId?.takeIf { it.isNotBlank() } ?: repository.currentUid().orEmpty()

    private fun resolveLiveAvailableRawBalance(state: FruitRollerUiState, profile: UserProfile): Long {
        return if (state.config.stagingTestMode) {
            state.stagingTestBalance
        } else {
            state.liveWalletCoins ?: profile.coinsBalance
        }
    }

    fun syncProfile(profile: UserProfile) {
        currentProfile = profile
        if (_uiState.value.liveWalletCoins == null && profile.coinsBalance >= 0L) {
            _uiState.update { it.copy(liveWalletCoins = profile.coinsBalance) }
        }
    }

    fun attachSession(profile: UserProfile) {
        val prevUid = resolveEffectiveUid()
        currentProfile = profile
        val newUid = resolveEffectiveUid(profile)

        if (_uiState.value.liveWalletCoins == null) {
            _uiState.update { it.copy(liveWalletCoins = profile.coinsBalance) }
        }

        if (!startedCoreCollectors) {
            startedCoreCollectors = true
            startCoreObservers()
        }
        if (newUid.isNotBlank() && (prevUid != newUid || userHistoryJobs.isEmpty())) {
            startUserObservers(newUid)
        }

        // Immediately sync to the current server round window so stale numbers from any previous visit NEVER appear!
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()
        val currentWindow = FruitRollerEngine.computeSynchronizedRoundWindow(now, _uiState.value.config)
        if (currentWindow.roundId != observedRoundId) {
            observeRoundChannels(currentWindow.roundId)
        }

        if (clockJob?.isActive != true) {
            startSynchronizedClockLoop()
        }
        recomputeMergedRoundBets()
        viewModelScope.launch {
            repository.upsertPresence(
                profile = profile,
                roundId = currentWindow.roundId,
                initialTestCoins = _uiState.value.config.initialTestCoins
            )
        }
    }

    fun detachSession() {
        val uid = resolveEffectiveUid()
        clockJob?.cancel()
        clockJob = null
        roundBetsJob?.cancel()
        roundBetsJob = null
        roundDocJob?.cancel()
        roundDocJob = null
        observedRoundId = ""
        remoteRoundBets = emptyList()
        localConfirmedBetsById.clear()
        pendingOptimisticByFruit.clear()
        _uiState.update {
            it.copy(
                currentRoundBets = emptyList(),
                userBetsByFruit = emptyMap(),
                tableBetsByFruit = emptyMap(),
                totalTablePotCoins = 0L,
                pendingBetCoinsDelta = 0L,
                showWinOverlay = false,
                lastBetPopEvent = null
            )
        }
        if (uid.isNotBlank()) {
            viewModelScope.launch { repository.clearPresence(uid) }
        }
    }

    private fun startCoreObservers() {
        viewModelScope.launch {
            repository.observeConfig().collect { cfg ->
                _uiState.update { state ->
                    val validChip = if (state.selectedChip in cfg.availableChips) {
                        state.selectedChip
                    } else {
                        cfg.availableChips.firstOrNull() ?: 100L
                    }
                    val focusedSlot = cfg.fruits.firstOrNull { it.id == state.focusedFruitId }
                        ?: cfg.fruits.firstOrNull()
                    val breakdown = focusedSlot?.let {
                        FruitRollerEngine.calculatePayoutBreakdown(validChip, it, cfg)
                    }
                    state.copy(
                        config = cfg,
                        selectedChip = validChip,
                        focusedBreakdown = breakdown
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeRecentRounds(24L).collect { rounds ->
                remoteRecentRounds = rounds
                publishMergedRecentRounds()
            }
        }
        viewModelScope.launch {
            repository.observeActivePlayers(80L).collect { players ->
                val now = LiveRoomLifecycleEngine.calibratedNowMillis()
                val myUid = resolveEffectiveUid()
                val myPlayer = players.firstOrNull { it.uid == myUid }
                val top5 = FruitRollerEngine.computeTopPlayers(players, now, limit = 5)
                val activeCount = FruitRollerEngine.countActivePlayers(players, now).coerceAtLeast(1)
                _uiState.update { state ->
                    state.copy(
                        activePlayers = players,
                        topFivePlayers = top5,
                        activePlayersCount = activeCount,
                        stagingTestBalance = myPlayer?.testCoinsBalance ?: state.stagingTestBalance
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeLeaderboard(50L).collect { entries ->
                _uiState.update { it.copy(leaderboard = FruitRollerEngine.sortLeaderboard(entries)) }
            }
        }
        viewModelScope.launch {
            repository.observeAuditLogs(40L).collect { logs ->
                _uiState.update { it.copy(auditLogs = logs) }
            }
        }
    }

    private fun publishMergedRecentRounds() {
        val mergedById = linkedMapOf<String, FruitRollerRound>()
        remoteRecentRounds.forEach { mergedById[it.roundId] = it }
        localResolvedRoundsById.forEach { (id, round) ->
            if (id !in mergedById) mergedById[id] = round
        }
        val merged = mergedById.values
            .sortedByDescending { it.roundNumber }
            .take(24)
        val (hot, cold) = computeHotAndColdFruits(merged, _uiState.value.config)
        _uiState.update {
            it.copy(
                recentRounds = merged,
                hotFruitIds = hot,
                coldFruitIds = cold
            )
        }
    }

    private fun startUserObservers(uid: String) {
        userHistoryJobs.forEach { it.cancel() }
        if (uid.isBlank()) return
        userHistoryJobs = listOf(
            viewModelScope.launch {
                repository.observeUserLiveCoins(uid).collect { liveCoins ->
                    _uiState.update { it.copy(liveWalletCoins = liveCoins) }
                }
            },
            viewModelScope.launch {
                repository.observeUserBets(uid, 80L).collect { bets ->
                    _uiState.update { it.copy(userBetHistory = bets) }
                }
            },
            viewModelScope.launch {
                repository.observeUserPayouts(uid, 60L).collect { payouts ->
                    _uiState.update { it.copy(userPayoutHistory = payouts) }
                }
            }
        )
    }

    private fun recomputeMergedRoundBets() {
        val myUid = resolveEffectiveUid()
        val activeRoundId = observedRoundId

        val mergedById = linkedMapOf<String, FruitRollerBet>()
        for (bet in remoteRoundBets) {
            if (bet.roundId == activeRoundId) {
                mergedById[bet.betId] = bet
            }
        }
        for ((id, bet) in localConfirmedBetsById) {
            if (bet.roundId == activeRoundId && id !in mergedById) {
                mergedById[id] = bet
            }
        }

        val mergedList = mergedById.values.sortedByDescending { it.createdAtMillis }
        val tableAgg = linkedMapOf<String, Long>()
        val userAgg = linkedMapOf<String, Long>()

        for (bet in mergedList) {
            tableAgg[bet.fruitId] = (tableAgg[bet.fruitId] ?: 0L) + bet.amount
            if (bet.uid == myUid && myUid.isNotBlank()) {
                userAgg[bet.fruitId] = (userAgg[bet.fruitId] ?: 0L) + bet.amount
            }
        }

        // Layer in-flight optimistic bets so the cell updates in 0ms on tap!
        for ((fruitId, pendingAmt) in pendingOptimisticByFruit) {
            if (pendingAmt > 0L) {
                tableAgg[fruitId] = (tableAgg[fruitId] ?: 0L) + pendingAmt
                userAgg[fruitId] = (userAgg[fruitId] ?: 0L) + pendingAmt
            }
        }

        val totalPot = tableAgg.values.sum()
        val pendingTotal = pendingOptimisticByFruit.values.sum().coerceAtLeast(0L)

        _uiState.update {
            it.copy(
                currentRoundBets = mergedList,
                tableBetsByFruit = tableAgg,
                userBetsByFruit = userAgg,
                totalTablePotCoins = totalPot,
                pendingBetCoinsDelta = pendingTotal
            )
        }
    }

    private fun observeRoundChannels(roundId: String) {
        if (roundId == observedRoundId) return
        val prevBets = _uiState.value.userBetsByFruit.filterValues { it > 0L }
        if (observedRoundId.isNotBlank() && prevBets.isNotEmpty()) {
            _uiState.update { it.copy(previousRoundUserBets = prevBets) }
        }
        observedRoundId = roundId
        remoteRoundBets = emptyList()
        localConfirmedBetsById.clear()
        pendingOptimisticByFruit.clear()

        roundBetsJob?.cancel()
        roundDocJob?.cancel()

        _uiState.update {
            it.copy(
                activeRoundResult = null,
                resolvedRoundForDisplay = null,
                currentRoundBets = emptyList(),
                userBetsByFruit = emptyMap(),
                tableBetsByFruit = emptyMap(),
                totalTablePotCoins = 0L,
                pendingBetCoinsDelta = 0L,
                lastBetPopEvent = null,
                showWinOverlay = false,
                resultPopupDismissedForRoundId = "",
                specialModeBanner = SpecialLuckMode.NONE,
                lastSettlement = null
            )
        }

        roundBetsJob = viewModelScope.launch {
            repository.observeRoundBets(roundId).collect { bets ->
                if (roundId != observedRoundId) return@collect
                remoteRoundBets = bets
                recomputeMergedRoundBets()
            }
        }

        roundDocJob = viewModelScope.launch {
            repository.observeRound(roundId).collect { round ->
                if (roundId != observedRoundId) return@collect
                _uiState.update {
                    it.copy(
                        activeRoundResult = round,
                        resolvedRoundForDisplay = round ?: it.resolvedRoundForDisplay
                    )
                }
                if (round != null && _uiState.value.roundWindow.phase == FruitRoundPhase.AWARDING) {
                    localResolvedRoundsById[round.roundId] = round
                    publishMergedRecentRounds()
                }
            }
        }
    }

    private fun startSynchronizedClockLoop() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive) {
                val now = LiveRoomLifecycleEngine.calibratedNowMillis()
                val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, _uiState.value.config)

                if (window.roundId != observedRoundId) {
                    observeRoundChannels(window.roundId)
                }

                // Always read fresh post-reset state so old round numbers NEVER leak into the new round!
                val state = _uiState.value
                val profile = currentProfile

                // Auto-Bet trigger on fresh round start if user enabled Auto-Bet
                if (window.phase == FruitRoundPhase.BETTING &&
                    window.bettingSecondsRemaining >= (state.config.roundDurationSeconds - 2).coerceAtLeast(5) &&
                    state.autoBetEnabled &&
                    autoBetTriggeredRoundId != window.roundId &&
                    state.previousRoundUserBets.isNotEmpty() &&
                    state.userBetsByFruit.isEmpty() &&
                    profile != null
                ) {
                    autoBetTriggeredRoundId = window.roundId
                    repeatPreviousRoundBet(profile, fromAutoBet = true)
                }

                // Presence heartbeat every 20 seconds
                if (profile != null && now - lastPresenceHeartbeatMs >= 20_000L) {
                    lastPresenceHeartbeatMs = now
                    viewModelScope.launch {
                        repository.upsertPresence(profile, window.roundId, state.config.initialTestCoins)
                    }
                }

                // Countdown audio beep on final 3 seconds of betting
                if (window.phase == FruitRoundPhase.BETTING &&
                    window.bettingSecondsRemaining in 1..3 &&
                    window.bettingSecondsRemaining != lastCountdownTickSec
                ) {
                    lastCountdownTickSec = window.bettingSecondsRemaining
                    sound.playCountdownTick()
                } else if (window.phase != FruitRoundPhase.BETTING) {
                    lastCountdownTickSec = -1
                }

                // At betting close, ensure authoritative round result document is created once
                if (window.phase != FruitRoundPhase.BETTING && resolvedRequestedRoundId != window.roundId) {
                    resolvedRequestedRoundId = window.roundId
                    val tableTotal = _uiState.value.totalTablePotCoins
                    val playerCount = _uiState.value.activePlayersCount
                    viewModelScope.launch {
                        repository.ensureRoundResolved(
                            window = window,
                            config = state.config,
                            totalTableBetCoins = tableTotal,
                            activePlayersCount = playerCount
                        ).onSuccess { resolved ->
                            if (window.roundId == observedRoundId) {
                                _uiState.update {
                                    it.copy(
                                        activeRoundResult = resolved,
                                        resolvedRoundForDisplay = resolved
                                    )
                                }
                            }
                            if (_uiState.value.roundWindow.phase == FruitRoundPhase.AWARDING ||
                                window.roundId != observedRoundId
                            ) {
                                localResolvedRoundsById[resolved.roundId] = resolved
                                publishMergedRecentRounds()
                            }
                        }
                    }
                }

                val effectiveRound = _uiState.value.activeRoundResult
                    ?: _uiState.value.resolvedRoundForDisplay?.takeIf { it.roundId == window.roundId }
                    ?: if (window.phase != FruitRoundPhase.BETTING) {
                        FruitRollerEngine.resolveAuditableRoundOutcome(
                            roundId = window.roundId,
                            roundNumber = window.roundNumber,
                            config = state.config,
                            startedAtMillis = window.roundStartAtMillis,
                            closedAtMillis = window.betCloseAtMillis
                        )
                    } else null

                val pointerIndices = computeAnimatedPointers(window, effectiveRound)
                val showSpecial = if (window.phase != FruitRoundPhase.BETTING && effectiveRound != null) {
                    val mode = effectiveRound.parsedSpecialMode
                    if (mode != SpecialLuckMode.NONE && window.phaseElapsedMillis >= (window.phaseDurationMillis * 0.42f)) {
                        if (lastSpecialChimeRoundId != window.roundId) {
                            lastSpecialChimeRoundId = window.roundId
                            sound.playSpecialLuckTrigger()
                        }
                        mode
                    } else if (window.phase == FruitRoundPhase.AWARDING) {
                        mode
                    } else {
                        SpecialLuckMode.NONE
                    }
                } else {
                    SpecialLuckMode.NONE
                }

                if (window.phase == FruitRoundPhase.SPINNING &&
                    pointerIndices.firstOrNull() != lastPointerTickIndex
                ) {
                    lastPointerTickIndex = pointerIndices.firstOrNull() ?: -1
                    sound.playSpinTick()
                }

                // Immediately record finished round into Bottom Pattern Strip as soon as AWARDING starts!
                if (window.phase == FruitRoundPhase.AWARDING &&
                    effectiveRound != null &&
                    effectiveRound.roundId !in localResolvedRoundsById
                ) {
                    localResolvedRoundsById[effectiveRound.roundId] = effectiveRound
                    publishMergedRecentRounds()
                }

                // During AWARDING phase: IMMEDIATELY show large WIN/LOSS summary and settle atomically ONCE!
                val hasInFlightBet = pendingOptimisticByFruit.values.sum() > 0L
                if (window.phase == FruitRoundPhase.AWARDING &&
                    effectiveRound != null &&
                    profile != null &&
                    !hasInFlightBet &&
                    window.roundId !in settledRoundIds
                ) {
                    val myUid = resolveEffectiveUid(profile)
                    val combinedBets = linkedMapOf<String, FruitRollerBet>()
                    remoteRoundBets.forEach { if (it.roundId == window.roundId && it.uid == myUid) combinedBets[it.betId] = it }
                    localConfirmedBetsById.values.forEach { if (it.roundId == window.roundId && it.uid == myUid) combinedBets[it.betId] = it }
                    val myRoundBets = combinedBets.values.toList()
                    settledRoundIds.add(window.roundId)

                    if (myRoundBets.isNotEmpty()) {
                        val currentLiveBal = resolveLiveAvailableRawBalance(_uiState.value, profile)
                        val immediateSummary = FruitRollerEngine.evaluateUserRoundBets(
                            round = effectiveRound,
                            userBets = myRoundBets,
                            config = state.config
                        ).let { raw ->
                            raw.copy(walletBalanceAfter = currentLiveBal + raw.totalPayoutCoins)
                        }
                        if (immediateSummary.totalPayoutCoins > 0L && lastWinFanfareRoundId != window.roundId) {
                            lastWinFanfareRoundId = window.roundId
                            sound.playWinFanfare()
                        } else if (immediateSummary.totalPayoutCoins == 0L) {
                            sound.playError()
                        }
                        _uiState.update { st ->
                            val nextStreak = if (immediateSummary.totalPayoutCoins > 0L) st.winStreak + 1 else 0
                            st.copy(
                                resolvedRoundForDisplay = effectiveRound,
                                lastSettlement = immediateSummary,
                                showWinOverlay = true,
                                winStreak = nextStreak,
                                sessionNetProfitCoins = st.sessionNetProfitCoins + immediateSummary.netProfitCoins
                            )
                        }

                        viewModelScope.launch {
                            val roundToSettle = _uiState.value.activeRoundResult ?: effectiveRound
                            var attempt = 0
                            var settled = false
                            var lastErr: Throwable? = null
                            while (attempt < 3 && !settled) {
                                attempt++
                                val res = repository.settleUserRoundAtomic(
                                    profile = profile,
                                    round = roundToSettle,
                                    userRoundBets = myRoundBets,
                                    config = state.config
                                )
                                res.onSuccess { confirmed ->
                                    settled = true
                                    val newBal = confirmed.walletBalanceAfter
                                    _uiState.update { st ->
                                        st.copy(
                                            liveWalletCoins = if (!roundToSettle.stagingTestMode && newBal != null) newBal else st.liveWalletCoins,
                                            stagingTestBalance = if (roundToSettle.stagingTestMode && newBal != null) newBal else st.stagingTestBalance,
                                            lastSettlement = if (window.roundId == observedRoundId) confirmed else st.lastSettlement,
                                            showWinOverlay = if (window.roundId == observedRoundId) true else st.showWinOverlay,
                                            errorBanner = null
                                        )
                                    }
                                }.onFailure { err ->
                                    lastErr = err
                                    if (attempt < 3) delay(1_200L * attempt)
                                }
                            }
                            if (!settled && lastErr != null) {
                                settledRoundIds.remove(window.roundId)
                                _uiState.update {
                                    it.copy(errorBanner = "Settlement sync retrying: ${lastErr?.message.orEmpty().take(70)}")
                                }
                            }
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                resolvedRoundForDisplay = effectiveRound,
                                showWinOverlay = true
                            )
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        roundWindow = window,
                        resolvedRoundForDisplay = effectiveRound ?: it.resolvedRoundForDisplay,
                        activePointerIndices = pointerIndices,
                        specialModeBanner = showSpecial,
                        showWinOverlay = window.phase == FruitRoundPhase.AWARDING
                    )
                }

                val tickDelay = if (window.phase == FruitRoundPhase.SPINNING) 75L else 180L
                delay(tickDelay)
            }
        }
    }

    private fun computeAnimatedPointers(
        window: SynchronizedRoundWindow,
        round: FruitRollerRound?
    ): List<Int> {
        val trackSize = FruitRollerEngine.TRACK_SIZE
        if (window.phase == FruitRoundPhase.BETTING || round == null) {
            val idleStop = _uiState.value.recentRounds.firstOrNull()?.winningStopIndices?.firstOrNull() ?: 1
            return listOf(idleStop.coerceIn(0, trackSize - 1))
        }
        if (window.phase == FruitRoundPhase.AWARDING) {
            return round.winningStopIndices.ifEmpty { listOf(round.primaryStopIndex) }
        }

        val progress = (window.phaseElapsedMillis.toFloat() / window.phaseDurationMillis.coerceAtLeast(1L).toFloat())
            .coerceIn(0f, 1f)
        val specialMode = round.parsedSpecialMode
        val startIdx = (_uiState.value.recentRounds.firstOrNull()?.winningStopIndices?.firstOrNull() ?: 1)

        if (specialMode == SpecialLuckMode.NONE) {
            val target = round.winningStopIndices.firstOrNull() ?: round.primaryStopIndex
            val totalSteps = (trackSize * 3) + ((target - startIdx + trackSize) % trackSize)
            val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
            val currentIdx = (startIdx + (totalSteps * eased).toInt()) % trackSize
            return listOf(currentIdx)
        }

        return if (progress < 0.45f) {
            val subP = (progress / 0.45f).coerceIn(0f, 1f)
            val targetSpecial = round.primaryStopIndex
            val totalSteps = (trackSize * 2) + ((targetSpecial - startIdx + trackSize) % trackSize)
            val eased = 1f - (1f - subP) * (1f - subP)
            val idx = (startIdx + (totalSteps * eased).toInt()) % trackSize
            listOf(idx)
        } else {
            val subP = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
            val eased = 1f - (1f - subP) * (1f - subP) * (1f - subP)
            val origin = round.primaryStopIndex
            round.winningStopIndices.mapIndexed { ptrIdx, target ->
                val laps = 2 + (ptrIdx % 2)
                val steps = (trackSize * laps) + ((target - origin + trackSize) % trackSize)
                (origin + (steps * eased).toInt()) % trackSize
            }
        }
    }

    fun selectChip(amount: Long) {
        sound.playChipDrop()
        _uiState.update { state ->
            val slot = state.config.fruits.firstOrNull { it.id == state.focusedFruitId }
                ?: state.config.fruits.firstOrNull()
            state.copy(
                selectedChip = amount,
                focusedBreakdown = slot?.let { FruitRollerEngine.calculatePayoutBreakdown(amount, it, state.config) },
                errorBanner = null
            )
        }
    }

    fun focusFruit(fruitId: String) {
        _uiState.update { state ->
            val slot = state.config.fruits.firstOrNull { it.id == fruitId } ?: return@update state
            state.copy(
                focusedFruitId = fruitId,
                focusedBreakdown = FruitRollerEngine.calculatePayoutBreakdown(state.selectedChip, slot, state.config)
            )
        }
    }

    fun toggleSound() {
        val next = !_uiState.value.soundEnabled
        sound.enabled = next
        _uiState.update { it.copy(soundEnabled = next) }
        if (next) sound.playChipDrop()
    }

    fun toggleAutoBet() {
        val next = !_uiState.value.autoBetEnabled
        _uiState.update {
            it.copy(
                autoBetEnabled = next,
                statusBanner = if (next) "Auto-Bet ON: Your bets will repeat each round" else "Auto-Bet OFF"
            )
        }
    }

    fun dismissResultPopup() {
        _uiState.update { it.copy(resultPopupDismissedForRoundId = it.roundWindow.roundId) }
    }

    fun dismissInsufficientCoinsDialog() {
        _uiState.update { it.copy(showInsufficientCoinsDialog = false) }
    }

    fun clearBanners() {
        _uiState.update { it.copy(errorBanner = null, statusBanner = null) }
    }

    fun refillStagingTestCoins(profile: UserProfile) {
        val uid = resolveEffectiveUid(profile)
        val target = _uiState.value.config.initialTestCoins.coerceAtLeast(50_000L)
        viewModelScope.launch {
            repository.refillStagingTestCoins(uid, target).onSuccess { bal ->
                sound.playWinFanfare()
                _uiState.update {
                    it.copy(
                        stagingTestBalance = bal,
                        statusBanner = "Test balance refilled to ${FruitRollerEngine.formatCompactCoins(bal)} coins!"
                    )
                }
            }
        }
    }

    fun placeBetOnFruit(fruitId: String, profile: UserProfile) {
        focusFruit(fruitId)
        val state = _uiState.value
        val slot = state.config.fruits.firstOrNull { it.id == fruitId } ?: return
        val amount = state.selectedChip
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()
        val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, state.config)
        val rawBalance = resolveLiveAvailableRawBalance(state, profile)
        val availableBalance = (rawBalance - state.pendingBetCoinsDelta).coerceAtLeast(0L)
        val existingOnFruit = if (window.roundId == observedRoundId) (state.userBetsByFruit[fruitId] ?: 0L) else 0L
        val dailyTotal = computeTodayUserBetTotal(state.userBetHistory, now) + state.pendingBetCoinsDelta

        val preCheck = FruitRollerEngine.validateBet(
            config = state.config,
            window = window,
            serverNowMillis = now,
            fruitId = fruitId,
            amount = amount,
            availableBalance = availableBalance,
            existingUserBetOnFruitThisRound = existingOnFruit,
            existingUserDailyBetTotal = dailyTotal
        )
        if (!preCheck.allowed) {
            sound.playError()
            _uiState.update {
                it.copy(
                    errorBanner = preCheck.errorMessage,
                    showInsufficientCoinsDialog = preCheck.insufficientBalance && !state.config.stagingTestMode
                )
            }
            return
        }

        // Instant optimistic cell numbering + chip pop animation in 0ms!
        if (window.roundId != observedRoundId) {
            observeRoundChannels(window.roundId)
        }
        pendingOptimisticByFruit[fruitId] = (pendingOptimisticByFruit[fruitId] ?: 0L) + amount
        betPopNonce++
        val popEvt = FruitBetPopEvent(fruitId = fruitId, amount = amount, nonce = betPopNonce)
        sound.playChipDrop()
        recomputeMergedRoundBets()
        _uiState.update {
            it.copy(
                isPlacingBet = true,
                errorBanner = null,
                lastBetPopEvent = popEvt
            )
        }

        viewModelScope.launch {
            repository.placeBetAtomic(
                profile = profile,
                config = state.config,
                window = window,
                slot = slot,
                amount = amount,
                existingUserBetOnFruitThisRound = existingOnFruit,
                existingUserDailyBetTotal = dailyTotal
            ).onSuccess { (createdBet, balanceAfter) ->
                if (window.roundId == observedRoundId) {
                    val prevPending = pendingOptimisticByFruit[fruitId] ?: 0L
                    pendingOptimisticByFruit[fruitId] = (prevPending - amount).coerceAtLeast(0L)
                    localConfirmedBetsById[createdBet.betId] = createdBet
                    recomputeMergedRoundBets()
                }
                _uiState.update { st ->
                    st.copy(
                        isPlacingBet = false,
                        liveWalletCoins = if (!state.config.stagingTestMode) balanceAfter else st.liveWalletCoins,
                        stagingTestBalance = if (state.config.stagingTestMode) balanceAfter else st.stagingTestBalance,
                        statusBanner = "-${FruitRollerEngine.formatCompactCoins(amount)} bet on ${slot.name}"
                    )
                }
            }.onFailure { err ->
                // Rollback optimistic amount cleanly on error
                if (window.roundId == observedRoundId) {
                    val prevPending = pendingOptimisticByFruit[fruitId] ?: 0L
                    pendingOptimisticByFruit[fruitId] = (prevPending - amount).coerceAtLeast(0L)
                    recomputeMergedRoundBets()
                }
                sound.playError()
                val msg = err.message.orEmpty()
                val isInsufficient = msg.startsWith("INSUFFICIENT_COINS|")
                val cleanMsg = msg.substringAfter("|", msg.ifBlank { "Unable to place bet. Try again." })
                _uiState.update {
                    it.copy(
                        isPlacingBet = false,
                        errorBanner = cleanMsg,
                        showInsufficientCoinsDialog = isInsufficient && !state.config.stagingTestMode
                    )
                }
            }
        }
    }

    /**
     * Doubles all of the user's current-round bets (2x) if balance, limits, and timer allow.
     */
    fun doubleCurrentRoundBets(profile: UserProfile) {
        val state = _uiState.value
        val currentMap = state.userBetsByFruit.filterValues { it > 0L }
        if (currentMap.isEmpty()) {
            sound.playError()
            _uiState.update { it.copy(errorBanner = "Place at least one bet first to use 2x!") }
            return
        }
        submitBetBundle(
            betsByFruit = currentMap,
            profile = profile,
            successLabel = "Doubled (2x) your bets!",
            disableAutoOnFailure = false
        )
    }

    fun repeatPreviousRoundBet(profile: UserProfile, fromAutoBet: Boolean = false) {
        val prevBets = _uiState.value.previousRoundUserBets.filterValues { it > 0L }
        submitBetBundle(
            betsByFruit = prevBets,
            profile = profile,
            successLabel = if (fromAutoBet) "Auto-Bet placed for this round!" else "Repeated previous round bets!",
            disableAutoOnFailure = fromAutoBet
        )
    }

    private fun submitBetBundle(
        betsByFruit: Map<String, Long>,
        profile: UserProfile,
        successLabel: String,
        disableAutoOnFailure: Boolean
    ) {
        val state = _uiState.value
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()
        val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, state.config)
        val rawBalance = resolveLiveAvailableRawBalance(state, profile)
        val availableBalance = (rawBalance - state.pendingBetCoinsDelta).coerceAtLeast(0L)
        val dailyTotal = computeTodayUserBetTotal(state.userBetHistory, now) + state.pendingBetCoinsDelta

        val check = FruitRollerEngine.validateRepeatBetBundle(
            previousRoundBetsByFruit = betsByFruit,
            config = state.config,
            window = window,
            serverNowMillis = now,
            availableBalance = availableBalance,
            currentRoundUserBetsByFruit = state.userBetsByFruit,
            existingUserDailyBetTotal = dailyTotal
        )
        if (!check.allowed) {
            sound.playError()
            _uiState.update {
                it.copy(
                    autoBetEnabled = if (disableAutoOnFailure) false else it.autoBetEnabled,
                    errorBanner = check.errorMessage,
                    showInsufficientCoinsDialog = check.insufficientBalance && !state.config.stagingTestMode
                )
            }
            return
        }

        if (window.roundId != observedRoundId) {
            observeRoundChannels(window.roundId)
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPlacingBet = true, errorBanner = null) }
            var placedCount = 0
            var runningDaily = dailyTotal
            var failedMsg: String? = null
            for ((fruitId, amt) in betsByFruit) {
                val slot = state.config.fruits.firstOrNull { it.id == fruitId } ?: continue
                val existingBeforeThisBet = _uiState.value.userBetsByFruit[fruitId] ?: 0L
                pendingOptimisticByFruit[fruitId] = (pendingOptimisticByFruit[fruitId] ?: 0L) + amt
                recomputeMergedRoundBets()
                val res = repository.placeBetAtomic(
                    profile = profile,
                    config = state.config,
                    window = window,
                    slot = slot,
                    amount = amt,
                    existingUserBetOnFruitThisRound = existingBeforeThisBet,
                    existingUserDailyBetTotal = runningDaily
                )
                if (window.roundId == observedRoundId) {
                    pendingOptimisticByFruit[fruitId] = ((pendingOptimisticByFruit[fruitId] ?: 0L) - amt).coerceAtLeast(0L)
                }
                if (res.isSuccess) {
                    val pair = res.getOrNull()
                    if (pair != null) {
                        val (created, balAfter) = pair
                        if (window.roundId == observedRoundId) {
                            localConfirmedBetsById[created.betId] = created
                        }
                        _uiState.update { st ->
                            st.copy(
                                liveWalletCoins = if (!state.config.stagingTestMode) balAfter else st.liveWalletCoins,
                                stagingTestBalance = if (state.config.stagingTestMode) balAfter else st.stagingTestBalance
                            )
                        }
                    }
                    recomputeMergedRoundBets()
                    placedCount++
                    runningDaily += amt
                } else {
                    recomputeMergedRoundBets()
                    failedMsg = res.exceptionOrNull()?.message?.substringAfter("|") ?: "Bet failed."
                    break
                }
            }
            if (placedCount > 0) {
                sound.playChipDrop()
            } else {
                sound.playError()
            }
            _uiState.update {
                it.copy(
                    isPlacingBet = false,
                    autoBetEnabled = if (disableAutoOnFailure && failedMsg != null) false else it.autoBetEnabled,
                    statusBanner = if (placedCount > 0 && failedMsg == null) successLabel else null,
                    errorBanner = failedMsg
                )
            }
        }
    }

    fun saveAdminConfig(
        actorUid: String,
        actorName: String,
        newConfig: FruitRollerConfig,
        summary: String,
        onResult: (Result<FruitRollerConfig>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveAdminConfig(actorUid, actorName, newConfig, summary)
            onResult(res)
        }
    }

    private fun computeHotAndColdFruits(
        rounds: List<FruitRollerRound>,
        config: FruitRollerConfig
    ): Pair<List<String>, List<String>> {
        if (rounds.isEmpty()) return emptyList<String>() to emptyList()
        val enabledIds = config.fruits.filter { it.enabled }.map { it.id }
        val counts = enabledIds.associateWith { 0 }.toMutableMap()
        rounds.take(20).forEach { r ->
            r.winningFruitIds.forEach { fid ->
                if (fid in counts) {
                    counts[fid] = (counts[fid] ?: 0) + 1
                }
            }
        }
        val sortedDesc = counts.entries.sortedByDescending { it.value }
        val hot = sortedDesc.filter { it.value > 0 }.take(2).map { it.key }
        val cold = sortedDesc.reversed().take(2).map { it.key }
        return hot to cold
    }

    private fun computeTodayUserBetTotal(bets: List<FruitRollerBet>, nowMillis: Long): Long {
        val dayStart = nowMillis - (nowMillis % 86_400_000L)
        return bets.filter { it.createdAtMillis >= dayStart }.sumOf { it.amount }
    }

    override fun onCleared() {
        super.onCleared()
        clockJob?.cancel()
        roundBetsJob?.cancel()
        roundDocJob?.cancel()
        userHistoryJobs.forEach { it.cancel() }
        sound.release()
    }
}

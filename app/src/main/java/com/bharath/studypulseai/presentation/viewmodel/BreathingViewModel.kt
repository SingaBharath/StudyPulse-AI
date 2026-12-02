package com.bharath.studypulseai.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bharath.studypulseai.data.repository.CalmRepository
import com.bharath.studypulseai.domain.model.BreathingPhase
import com.bharath.studypulseai.domain.model.BreathingSessionStatus
import com.bharath.studypulseai.domain.model.BreathingTechnique
import com.bharath.studypulseai.domain.model.WeeklyBreathingStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BreathingUiState(
    val technique: BreathingTechnique = BreathingTechnique.FOUR_SEVEN_EIGHT,
    val sessionMinutes: Int = 2,
    val status: BreathingSessionStatus = BreathingSessionStatus.IDLE,
    val phase: BreathingPhase = BreathingPhase.IDLE,
    val countdownSeconds: Int = 0,
    val phaseSecondsRemaining: Int = 0,
    val phaseDurationSec: Int = 0,
    val sessionSecondsRemaining: Int = 120,
    val elapsedSeconds: Int = 0,
    val currentCycle: Int = 0,
    val totalCycles: Int = 6,
    val completedCycles: Int = 0,
    val soundEnabled: Boolean = false,
    val controlsVisible: Boolean = true,
    val showInfoSheet: Boolean = false,
    val moodAfter: Int? = null,
    val moodSaved: Boolean = false,
    val weeklyStats: WeeklyBreathingStats = WeeklyBreathingStats(),
)

class BreathingViewModel(
    private val repository: CalmRepository,
) : ViewModel() {

    private val _sessionState = MutableStateFlow(BreathingUiState())
    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent: SharedFlow<String> = _uiEvent.asSharedFlow()

    private val weeklyStatsFlow = repository.observeWeeklyBreathingStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeeklyBreathingStats())

    val uiState: StateFlow<BreathingUiState> = combine(
        _sessionState,
        weeklyStatsFlow,
    ) { state, weekly ->
        state.copy(weeklyStats = weekly)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BreathingUiState())

    private var timerJob: Job? = null
    private var currentPhaseIndex: Int = 0
    private var currentPhaseRemainingSec: Int = 0

    fun preselectTechnique(technique: BreathingTechnique) {
        timerJob?.cancel()
        timerJob = null
        val minutes = _sessionState.value.sessionMinutes
        _sessionState.update {
            it.copy(
                technique = technique,
                status = BreathingSessionStatus.IDLE,
                phase = BreathingPhase.IDLE,
                countdownSeconds = 0,
                phaseSecondsRemaining = 0,
                phaseDurationSec = 0,
                sessionSecondsRemaining = minutes * 60,
                elapsedSeconds = 0,
                currentCycle = 0,
                totalCycles = computeTotalCycles(minutes, technique),
                completedCycles = 0,
                controlsVisible = true,
                moodAfter = null,
                moodSaved = false,
            )
        }
    }

    fun selectTechnique(technique: BreathingTechnique) {
        if (_sessionState.value.status == BreathingSessionStatus.RUNNING ||
            _sessionState.value.status == BreathingSessionStatus.COUNTDOWN ||
            _sessionState.value.status == BreathingSessionStatus.PAUSED
        ) return

        val minutes = _sessionState.value.sessionMinutes
        _sessionState.update {
            it.copy(
                technique = technique,
                status = BreathingSessionStatus.IDLE,
                phase = BreathingPhase.IDLE,
                countdownSeconds = 0,
                phaseSecondsRemaining = 0,
                phaseDurationSec = 0,
                sessionSecondsRemaining = minutes * 60,
                elapsedSeconds = 0,
                currentCycle = 0,
                totalCycles = computeTotalCycles(minutes, technique),
                completedCycles = 0,
                moodAfter = null,
                moodSaved = false,
            )
        }
    }

    fun selectSessionMinutes(minutes: Int) {
        if (_sessionState.value.status == BreathingSessionStatus.RUNNING ||
            _sessionState.value.status == BreathingSessionStatus.COUNTDOWN ||
            _sessionState.value.status == BreathingSessionStatus.PAUSED
        ) return

        val clamped = minutes.coerceIn(1, 10)
        val technique = _sessionState.value.technique
        _sessionState.update {
            it.copy(
                sessionMinutes = clamped,
                status = BreathingSessionStatus.IDLE,
                phase = BreathingPhase.IDLE,
                countdownSeconds = 0,
                phaseSecondsRemaining = 0,
                phaseDurationSec = 0,
                sessionSecondsRemaining = clamped * 60,
                elapsedSeconds = 0,
                currentCycle = 0,
                totalCycles = computeTotalCycles(clamped, technique),
                completedCycles = 0,
                moodAfter = null,
                moodSaved = false,
            )
        }
    }

    fun toggleSound() {
        _sessionState.update { it.copy(soundEnabled = !it.soundEnabled) }
    }

    fun setInfoSheetVisible(visible: Boolean) {
        _sessionState.update { it.copy(showInfoSheet = visible) }
    }

    fun revealControls() {
        _sessionState.update { it.copy(controlsVisible = true) }
    }

    fun dimControlsDuringSession() {
        if (_sessionState.value.status == BreathingSessionStatus.RUNNING) {
            _sessionState.update { it.copy(controlsVisible = false) }
        }
    }

    fun startSession() {
        timerJob?.cancel()
        val state = _sessionState.value
        val phases = buildPhases(state.technique)
        if (phases.isEmpty()) return

        currentPhaseIndex = 0
        currentPhaseRemainingSec = phases.first().second
        val totalSec = state.sessionMinutes * 60

        _sessionState.update {
            it.copy(
                status = BreathingSessionStatus.COUNTDOWN,
                phase = BreathingPhase.COUNTDOWN,
                countdownSeconds = 3,
                phaseSecondsRemaining = 3,
                phaseDurationSec = 1,
                sessionSecondsRemaining = totalSec,
                elapsedSeconds = 0,
                currentCycle = 1,
                totalCycles = computeTotalCycles(state.sessionMinutes, state.technique),
                completedCycles = 0,
                controlsVisible = true,
                moodAfter = null,
                moodSaved = false,
            )
        }
        launchTimerLoop(withPreCountdown = true)
    }

    fun pauseSession() {
        val status = _sessionState.value.status
        if (status != BreathingSessionStatus.RUNNING && status != BreathingSessionStatus.COUNTDOWN) return
        timerJob?.cancel()
        timerJob = null
        _sessionState.update {
            it.copy(
                status = BreathingSessionStatus.PAUSED,
                controlsVisible = true,
            )
        }
    }

    fun resumeSession() {
        if (_sessionState.value.status != BreathingSessionStatus.PAUSED) return
        val wasCountdown = _sessionState.value.phase == BreathingPhase.COUNTDOWN
        _sessionState.update {
            it.copy(
                status = if (wasCountdown) BreathingSessionStatus.COUNTDOWN else BreathingSessionStatus.RUNNING,
            )
        }
        launchTimerLoop(withPreCountdown = wasCountdown)
    }

    fun stopSession() {
        timerJob?.cancel()
        timerJob = null
        currentPhaseIndex = 0
        currentPhaseRemainingSec = 0
        val current = _sessionState.value
        _sessionState.update {
            it.copy(
                status = BreathingSessionStatus.IDLE,
                phase = BreathingPhase.IDLE,
                countdownSeconds = 0,
                phaseSecondsRemaining = 0,
                phaseDurationSec = 0,
                sessionSecondsRemaining = current.sessionMinutes * 60,
                elapsedSeconds = 0,
                currentCycle = 0,
                totalCycles = computeTotalCycles(current.sessionMinutes, current.technique),
                completedCycles = 0,
                controlsVisible = true,
                moodAfter = null,
                moodSaved = false,
            )
        }
    }

    fun saveMoodRating(mood: Int) {
        val current = _sessionState.value
        if (current.moodSaved) return
        val clampedMood = mood.coerceIn(1, 5)
        _sessionState.update { it.copy(moodAfter = clampedMood, moodSaved = true) }

        viewModelScope.launch {
            repository.saveBreathingSession(
                technique = current.technique,
                durationSec = current.elapsedSeconds.coerceAtLeast(current.sessionMinutes * 60),
                moodAfter = clampedMood,
            )
            _uiEvent.emit("Breathing session saved")
        }
    }

    private fun launchTimerLoop(withPreCountdown: Boolean) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            val phases = buildPhases(_sessionState.value.technique)

            if (withPreCountdown) {
                var countdown = _sessionState.value.countdownSeconds.coerceAtLeast(1)
                while (isActive && countdown > 0) {
                    delay(1_000L)
                    if (_sessionState.value.status != BreathingSessionStatus.COUNTDOWN) return@launch
                    countdown -= 1
                    if (countdown > 0) {
                        _sessionState.update {
                            it.copy(
                                countdownSeconds = countdown,
                                phaseSecondsRemaining = countdown,
                            )
                        }
                    }
                }
                if (!isActive) return@launch
                val firstPhase = phases.first()
                currentPhaseIndex = 0
                currentPhaseRemainingSec = firstPhase.second
                _sessionState.update {
                    it.copy(
                        status = BreathingSessionStatus.RUNNING,
                        phase = firstPhase.first,
                        countdownSeconds = 0,
                        phaseSecondsRemaining = firstPhase.second,
                        phaseDurationSec = firstPhase.second,
                        controlsVisible = false,
                    )
                }
            }

            while (isActive) {
                delay(1_000L)
                val snapshot = _sessionState.value
                if (snapshot.status != BreathingSessionStatus.RUNNING) break

                val nextElapsed = snapshot.elapsedSeconds + 1
                val nextSessionRemaining = (snapshot.sessionSecondsRemaining - 1).coerceAtLeast(0)

                if (nextSessionRemaining == 0) {
                    _sessionState.update {
                        it.copy(
                            status = BreathingSessionStatus.COMPLETED,
                            phase = BreathingPhase.IDLE,
                            phaseSecondsRemaining = 0,
                            phaseDurationSec = 0,
                            sessionSecondsRemaining = 0,
                            elapsedSeconds = nextElapsed,
                            completedCycles = snapshot.currentCycle.coerceAtLeast(1),
                            controlsVisible = true,
                        )
                    }
                    break
                }

                currentPhaseRemainingSec -= 1
                if (currentPhaseRemainingSec <= 0) {
                    var nextCycle = snapshot.currentCycle
                    var completed = snapshot.completedCycles
                    currentPhaseIndex += 1
                    if (currentPhaseIndex >= phases.size) {
                        currentPhaseIndex = 0
                        completed += 1
                        nextCycle += 1
                    }
                    val (nextPhase, nextPhaseDuration) = phases[currentPhaseIndex]
                    currentPhaseRemainingSec = nextPhaseDuration

                    _sessionState.update {
                        it.copy(
                            phase = nextPhase,
                            phaseSecondsRemaining = nextPhaseDuration,
                            phaseDurationSec = nextPhaseDuration,
                            sessionSecondsRemaining = nextSessionRemaining,
                            elapsedSeconds = nextElapsed,
                            currentCycle = nextCycle.coerceAtMost(it.totalCycles),
                            completedCycles = completed,
                        )
                    }
                } else {
                    _sessionState.update {
                        it.copy(
                            phaseSecondsRemaining = currentPhaseRemainingSec,
                            sessionSecondsRemaining = nextSessionRemaining,
                            elapsedSeconds = nextElapsed,
                        )
                    }
                }
            }
        }
    }

    private fun buildPhases(technique: BreathingTechnique): List<Pair<BreathingPhase, Int>> =
        buildList {
            if (technique.inhaleSec > 0) add(BreathingPhase.INHALE to technique.inhaleSec)
            if (technique.holdSec > 0) add(BreathingPhase.HOLD to technique.holdSec)
            if (technique.exhaleSec > 0) add(BreathingPhase.EXHALE to technique.exhaleSec)
            if (technique.holdEmptySec > 0) add(BreathingPhase.HOLD_EMPTY to technique.holdEmptySec)
        }

    private fun computeTotalCycles(minutes: Int, technique: BreathingTechnique): Int =
        ((minutes * 60) / technique.cycleDurationSec).coerceAtLeast(1)

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }

    class Factory(private val repository: CalmRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BreathingViewModel(repository) as T
    }
}

package com.bharath.studypulseai.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bharath.studypulseai.data.local.entity.StressAssessment
import com.bharath.studypulseai.data.local.entity.StressCheckIn
import com.bharath.studypulseai.data.repository.CalmRepository
import com.bharath.studypulseai.domain.model.BurnoutRisk
import com.bharath.studypulseai.domain.model.CalmStudyPlan
import com.bharath.studypulseai.domain.model.StressAssessmentResult
import com.bharath.studypulseai.domain.model.StressQuestions
import com.bharath.studypulseai.domain.model.StressScoringEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

sealed interface PlanGenerationState {
    data object Idle : PlanGenerationState
    data object Loading : PlanGenerationState
    data class Success(val plan: CalmStudyPlan) : PlanGenerationState
    data class Error(val message: String) : PlanGenerationState
}

enum class AssessmentWizardStage {
    SETUP,
    QUESTIONS,
    RESULT,
}

data class CalmWeekUiState(
    val examSubject: String = "",
    val sleepHours: Float = 7.0f,
    val availableSubjects: List<String> = emptyList(),
    val stage: AssessmentWizardStage = AssessmentWizardStage.SETUP,
    val currentQuestionIndex: Int = 0,
    val answers: Map<Int, Int> = emptyMap(),
    val isScoring: Boolean = false,
    val assessmentResult: StressAssessmentResult? = null,
    val planState: PlanGenerationState = PlanGenerationState.Idle,
    val isPlanExpanded: Boolean = true,
) {
    val totalQuestions: Int get() = StressQuestions.all.size
    val currentQuestion get() = StressQuestions.all.getOrNull(currentQuestionIndex)
    val currentAnswerScore: Int? get() = currentQuestion?.let { answers[it.id] }
    val isGeneratingPlan: Boolean get() = planState is PlanGenerationState.Loading
    val activePlan: CalmStudyPlan? get() = (planState as? PlanGenerationState.Success)?.plan
}

data class InsightsUiState(
    val recentAssessments: List<StressAssessment> = emptyList(),
    val recentCheckIns: List<StressCheckIn> = emptyList(),
    val bestDay: StressAssessment? = null,
    val worstDay: StressAssessment? = null,
    val stressChangeMessage: String? = null,
    val weeklyGoalLevel: Int = 3,
    val daysMeetingGoal: Int = 0,
    val totalTrackedDays: Int = 0,
    val consecutiveAboveGoalNudge: Boolean = false,
    val reminderEnabled: Boolean = false,
    val averageStress: Float = 0f,
    val averageSleep: Float = 0f,
    val latestRisk: BurnoutRisk? = null,
    val checkInPendingDelete: StressCheckIn? = null,
    val assessmentPendingDelete: StressAssessment? = null,
)

class CalmViewModel(
    private val repository: CalmRepository,
) : ViewModel() {

    private val _examSubject = MutableStateFlow("")
    private val _sleepHours = MutableStateFlow(7.0f)
    private val _stage = MutableStateFlow(AssessmentWizardStage.SETUP)
    private val _currentQuestionIndex = MutableStateFlow(0)
    private val _answers = MutableStateFlow<Map<Int, Int>>(emptyMap())
    private val _isScoring = MutableStateFlow(false)
    private val _assessmentResult = MutableStateFlow<StressAssessmentResult?>(null)
    private val _planState = MutableStateFlow<PlanGenerationState>(PlanGenerationState.Idle)
    private val _isPlanExpanded = MutableStateFlow(true)
    private val _checkInPendingDelete = MutableStateFlow<StressCheckIn?>(null)
    private val _assessmentPendingDelete = MutableStateFlow<StressAssessment?>(null)

    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent: SharedFlow<String> = _uiEvent.asSharedFlow()

    private val setupFlow = combine(
        _examSubject,
        _sleepHours,
        repository.availableStudySubjects,
        _stage,
    ) { subject, sleep, subjects, stage ->
        SetupMeta(subject, sleep, subjects, stage)
    }

    private val wizardFlow = combine(
        _currentQuestionIndex,
        _answers,
        _isScoring,
        _assessmentResult,
    ) { index, answers, scoring, result ->
        WizardMeta(index, answers, scoring, result)
    }

    private val planFlow = combine(
        _planState,
        _isPlanExpanded,
    ) { planState, expanded ->
        planState to expanded
    }

    val calmWeekUiState: StateFlow<CalmWeekUiState> = combine(
        setupFlow,
        wizardFlow,
        planFlow,
    ) { setup, wizard, planPair ->
        CalmWeekUiState(
            examSubject = setup.subject,
            sleepHours = setup.sleep,
            availableSubjects = setup.subjects,
            stage = setup.stage,
            currentQuestionIndex = wizard.index,
            answers = wizard.answers,
            isScoring = wizard.scoring,
            assessmentResult = wizard.result,
            planState = planPair.first,
            isPlanExpanded = planPair.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalmWeekUiState())

    private val insightsDataFlow = combine(
        repository.recentAssessments,
        repository.recentCheckIns,
        repository.weeklyGoalLevel,
        repository.reminderEnabled,
    ) { assessments, checkIns, goalLevel, reminder ->
        InsightsDataMeta(assessments, checkIns, goalLevel, reminder)
    }

    val insightsUiState: StateFlow<InsightsUiState> = combine(
        insightsDataFlow,
        _checkInPendingDelete,
        _assessmentPendingDelete,
    ) { data, deleteCheckIn, deleteAssessment ->
        val assessments = data.assessments
        val checkIns = data.checkIns
        val goal = data.goalLevel

        val bestDay = assessments.minByOrNull { it.totalScore }
        val worstDay = assessments.maxByOrNull { it.totalScore }
        val changeMessage = computeStressChangeMessage(assessments, checkIns)

        val trackedLevels = if (assessments.isNotEmpty()) {
            assessments.map { it.stressLevel }
        } else {
            checkIns.map { it.stressLevel }
        }
        val meetingGoalCount = trackedLevels.count { it <= goal }
        val nudge = trackedLevels.size >= 2 && trackedLevels[0] > goal && trackedLevels[1] > goal

        val avgStress = when {
            checkIns.isNotEmpty() -> checkIns.map { it.stressLevel }.average().toFloat()
            assessments.isNotEmpty() -> assessments.map { it.stressLevel }.average().toFloat()
            else -> 0f
        }
        val avgSleep = if (checkIns.isEmpty()) 0f else checkIns.map { it.sleepHours }.average().toFloat()
        val latestLevel = assessments.firstOrNull()?.stressLevel ?: checkIns.firstOrNull()?.stressLevel
        val latestSleep = checkIns.firstOrNull()?.sleepHours ?: 7.0f
        val latestRisk = latestLevel?.let { level ->
            when {
                level >= 4 || latestSleep < 5.5f -> BurnoutRisk.HIGH
                level == 3 -> BurnoutRisk.MODERATE
                else -> BurnoutRisk.LOW
            }
        }

        InsightsUiState(
            recentAssessments = assessments,
            recentCheckIns = checkIns,
            bestDay = bestDay,
            worstDay = worstDay,
            stressChangeMessage = changeMessage,
            weeklyGoalLevel = goal,
            daysMeetingGoal = meetingGoalCount,
            totalTrackedDays = trackedLevels.size,
            consecutiveAboveGoalNudge = nudge,
            reminderEnabled = data.reminder,
            averageStress = avgStress,
            averageSleep = avgSleep,
            latestRisk = latestRisk,
            checkInPendingDelete = deleteCheckIn,
            assessmentPendingDelete = deleteAssessment,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun onSubjectChange(subject: String) {
        _examSubject.value = subject
    }

    fun onSleepHoursChange(hours: Float) {
        val snapped = (hours * 2f).roundToInt() / 2f
        _sleepHours.value = snapped.coerceIn(3f, 10f)
    }

    fun startQuestionnaire() {
        if (_examSubject.value.trim().isBlank()) {
            viewModelScope.launch {
                _uiEvent.emit("Please enter an exam subject first")
            }
            return
        }
        _currentQuestionIndex.value = 0
        _answers.value = emptyMap()
        _planState.value = PlanGenerationState.Idle
        _stage.value = AssessmentWizardStage.QUESTIONS
    }

    fun selectAnswer(questionId: Int, score: Int) {
        _answers.update { current ->
            current + (questionId to score.coerceIn(0, 4))
        }
    }

    fun previousQuestion() {
        val index = _currentQuestionIndex.value
        if (index > 0) {
            _currentQuestionIndex.value = index - 1
        } else {
            _stage.value = AssessmentWizardStage.SETUP
        }
    }

    fun nextQuestion() {
        val questions = StressQuestions.all
        val index = _currentQuestionIndex.value
        val currentQuestion = questions.getOrNull(index) ?: return
        if (!_answers.value.containsKey(currentQuestion.id)) {
            viewModelScope.launch {
                _uiEvent.emit("Please choose an answer to continue")
            }
            return
        }
        if (index < questions.lastIndex) {
            _currentQuestionIndex.value = index + 1
        } else {
            submitAssessment()
        }
    }

    private fun submitAssessment() {
        val subject = _examSubject.value.trim()
        val sleep = _sleepHours.value
        val snapshotAnswers = _answers.value

        viewModelScope.launch {
            _isScoring.value = true
            val baseResult = StressScoringEngine.evaluate(
                answers = snapshotAnswers,
                examSubject = subject,
                sleepHours = sleep,
            )
            val personalizedSummary = repository.generateAssessmentSummary(baseResult)
            val finalResult = baseResult.copy(summary = personalizedSummary)

            repository.saveStressAssessment(finalResult)
            _assessmentResult.value = finalResult
            _stage.value = AssessmentWizardStage.RESULT
            _isScoring.value = false
            _uiEvent.emit("Stress check-in saved")
        }
    }

    fun retakeAssessment() {
        _answers.value = emptyMap()
        _currentQuestionIndex.value = 0
        _assessmentResult.value = null
        _planState.value = PlanGenerationState.Idle
        _stage.value = AssessmentWizardStage.SETUP
    }

    fun togglePlanExpanded() {
        _isPlanExpanded.update { !it }
    }

    fun generatePlanFromAssessment() {
        val result = _assessmentResult.value ?: return
        viewModelScope.launch {
            _planState.value = PlanGenerationState.Loading
            repository.generateCalmPlan(
                examSubject = result.examSubject,
                stressLevel = result.stressLevel,
                sleepHours = result.sleepHours,
            ).onSuccess { plan ->
                _planState.value = PlanGenerationState.Success(plan)
                _isPlanExpanded.value = true
                _uiEvent.emit("Calm study plan ready")
            }.onFailure { err ->
                val msg = err.message ?: "Unable to generate plan"
                _planState.value = PlanGenerationState.Error(msg)
                _uiEvent.emit(msg)
            }
        }
    }

    fun setWeeklyGoalLevel(level: Int) {
        repository.setWeeklyGoalLevel(level)
        viewModelScope.launch {
            _uiEvent.emit("Weekly stress goal updated")
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        repository.setReminderEnabled(enabled)
        viewModelScope.launch {
            _uiEvent.emit(
                if (enabled) "Daily check-in reminder enabled" else "Daily check-in reminder turned off"
            )
        }
    }

    fun requestDeleteCheckIn(checkIn: StressCheckIn) {
        _checkInPendingDelete.value = checkIn
    }

    fun dismissDeleteCheckIn() {
        _checkInPendingDelete.value = null
    }

    fun confirmDeleteCheckIn() {
        val target = _checkInPendingDelete.value ?: return
        _checkInPendingDelete.value = null
        viewModelScope.launch {
            repository.deleteCheckIn(target)
            _uiEvent.emit("Check-in deleted")
        }
    }

    fun requestDeleteAssessment(assessment: StressAssessment) {
        _assessmentPendingDelete.value = assessment
    }

    fun dismissDeleteAssessment() {
        _assessmentPendingDelete.value = null
    }

    fun confirmDeleteAssessment() {
        val target = _assessmentPendingDelete.value ?: return
        _assessmentPendingDelete.value = null
        viewModelScope.launch {
            repository.deleteStressAssessment(target)
            _uiEvent.emit("Assessment removed")
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch { _uiEvent.emit(message) }
    }

    private fun computeStressChangeMessage(
        assessments: List<StressAssessment>,
        checkIns: List<StressCheckIn>,
    ): String? {
        if (assessments.size >= 2) {
            val latest = assessments[0].totalScore
            val previous = assessments[1].totalScore
            return formatDeltaMessage(latest = latest, previous = previous)
        }
        if (checkIns.size >= 2) {
            val latest = checkIns[0].stressLevel
            val previous = checkIns[1].stressLevel
            return formatDeltaMessage(latest = latest, previous = previous)
        }
        return null
    }

    private fun formatDeltaMessage(latest: Int, previous: Int): String {
        if (previous <= 0) {
            return if (latest > 0) {
                "Your stress rose vs. your last check-in"
            } else {
                "Your stress stayed calm vs. your last check-in"
            }
        }
        val pct = (((latest - previous).toFloat() / previous.toFloat()) * 100f).roundToInt()
        return when {
            pct < 0 -> "Your stress dropped ${-pct}% vs. last check-in"
            pct > 0 -> "Your stress rose $pct% vs. last check-in"
            else -> "Your stress is steady vs. last check-in"
        }
    }

    private data class SetupMeta(
        val subject: String,
        val sleep: Float,
        val subjects: List<String>,
        val stage: AssessmentWizardStage,
    )

    private data class WizardMeta(
        val index: Int,
        val answers: Map<Int, Int>,
        val scoring: Boolean,
        val result: StressAssessmentResult?,
    )

    private data class InsightsDataMeta(
        val assessments: List<StressAssessment>,
        val checkIns: List<StressCheckIn>,
        val goalLevel: Int,
        val reminder: Boolean,
    )

    class Factory(private val repository: CalmRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CalmViewModel(repository) as T
    }
}

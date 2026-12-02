package com.bharath.studypulseai.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bharath.studypulseai.data.repository.StudyRepository
import com.bharath.studypulseai.domain.model.Difficulty
import com.bharath.studypulseai.domain.model.NoteFilter
import com.bharath.studypulseai.domain.model.SortOrder
import com.bharath.studypulseai.domain.model.StudyNote
import com.bharath.studypulseai.domain.model.StudyStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface NotesUiState {
    data object Loading : NotesUiState
    data object Empty : NotesUiState
    data class Success(val notes: List<StudyNote>) : NotesUiState
    data class Error(val message: String) : NotesUiState
}

sealed interface AiGenerationState {
    data object Idle : AiGenerationState
    data object Loading : AiGenerationState
    data object Success : AiGenerationState
    data class Error(val message: String) : AiGenerationState
}

sealed interface StudyUiEvent {
    data class ShowToast(val message: String) : StudyUiEvent
    data class ShowUndoSnackbar(
        val message: String,
        val noteId: Int,
        val previousCompleted: Boolean,
    ) : StudyUiEvent
}

data class StudyUiState(
    val notesState: NotesUiState = NotesUiState.Loading,
    val stats: StudyStats = StudyStats(),
    val dueTodayItems: List<StudyNote> = emptyList(),
    val overdueItems: List<StudyNote> = emptyList(),
    val searchQuery: String = "",
    val activeFilter: NoteFilter = NoteFilter.ALL,
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val aiGenerationState: AiGenerationState = AiGenerationState.Idle,
    val regeneratingNoteId: Int? = null,
    val expandedNoteId: Int? = null,
    val isSearchActive: Boolean = false,
    val showAddSheet: Boolean = false,
    val editingNote: StudyNote? = null,
    val showStatsSheet: Boolean = false,
    val notePendingDelete: StudyNote? = null,
) {
    val isGeneratingAi: Boolean get() = aiGenerationState is AiGenerationState.Loading
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class StudyViewModel(private val repository: StudyRepository) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _activeFilter = MutableStateFlow(NoteFilter.ALL)
    private val _sortOrder = MutableStateFlow(SortOrder.NEWEST)
    private val _aiGenerationState = MutableStateFlow<AiGenerationState>(AiGenerationState.Idle)
    private val _regeneratingNoteId = MutableStateFlow<Int?>(null)
    private val _expandedNoteId = MutableStateFlow<Int?>(null)
    private val _isSearchActive = MutableStateFlow(false)
    private val _showAddSheet = MutableStateFlow(false)
    private val _editingNote = MutableStateFlow<StudyNote?>(null)
    private val _showStatsSheet = MutableStateFlow(false)
    private val _notePendingDelete = MutableStateFlow<StudyNote?>(null)

    private var regenerationCounter = 0

    private val _uiEvent = MutableSharedFlow<StudyUiEvent>()
    val uiEvent: SharedFlow<StudyUiEvent> = _uiEvent.asSharedFlow()

    private val dueTodayFlow: StateFlow<List<StudyNote>> = repository.dueTodayNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val dueTodayRemainingFlow: StateFlow<Int> = repository.dueTodayRemainingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val overdueFlow: StateFlow<List<StudyNote>> = repository.overdueNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val statsFlow: StateFlow<StudyStats> = combine(
        repository.totalCount,
        repository.completedCount,
        repository.totalReviews,
        dueTodayFlow,
        dueTodayRemainingFlow,
    ) { total, completed, reviews, dueTodayList, dueRemaining ->
        val dueDone = dueTodayList.count { it.isCompleted }
        StudyStats(
            total = total,
            completed = completed,
            totalReviews = reviews,
            dueTodayTotal = dueTodayList.size,
            dueTodayCompleted = dueDone,
            dueTodayRemaining = dueRemaining,
            overdueCount = 0, // updated in outer combine with overdueFlow
        )
    }.combine(overdueFlow) { stats, overdue ->
        stats.copy(overdueCount = overdue.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudyStats())

    private val notesFlow: StateFlow<NotesUiState> = combine(
        _activeFilter,
        _searchQuery.debounce(280),
        _sortOrder,
    ) { filter, query, sort -> Triple(filter, query, sort) }
        .flatMapLatest { (filter, query, sort) ->
            val base: Flow<List<StudyNote>> = when {
                query.isNotBlank() -> repository.search(query)
                filter == NoteFilter.PENDING -> repository.pendingNotes
                filter == NoteFilter.COMPLETED -> repository.completedNotes
                filter == NoteFilter.PINNED -> repository.pinnedNotes
                filter == NoteFilter.DUE -> repository.dueTodayNotes()
                else -> repository.allNotes
            }
            base.map { list ->
                // Always keep pinned notes ordered first regardless of sort selection
                val sorted = when (sort) {
                    SortOrder.OLDEST -> list.sortedWith(
                        compareByDescending<StudyNote> { it.isPinned }.thenBy { it.createdAt }
                    )
                    SortOrder.ALPHABETICAL -> list.sortedWith(
                        compareByDescending<StudyNote> { it.isPinned }.thenBy { it.subject.lowercase() }
                    )
                    SortOrder.DIFFICULTY -> list.sortedWith(
                        compareByDescending<StudyNote> { it.isPinned }.thenByDescending { it.difficulty.ordinal }
                    )
                    SortOrder.REVIEW_COUNT -> list.sortedWith(
                        compareByDescending<StudyNote> { it.isPinned }.thenByDescending { it.reviewCount }
                    )
                    SortOrder.NEWEST -> list.sortedWith(
                        compareByDescending<StudyNote> { it.isPinned }.thenByDescending { it.createdAt }
                    )
                }
                if (sorted.isEmpty()) NotesUiState.Empty else NotesUiState.Success(sorted)
            }
        }
        .catch { emit(NotesUiState.Error(it.message ?: "Unexpected error")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState.Loading)

    private val queryMetaFlow = combine(
        _searchQuery,
        _activeFilter,
        _sortOrder,
        _isSearchActive,
    ) { query, filter, sort, searchActive ->
        QueryMeta(query, filter, sort, searchActive)
    }

    private val aiStatusFlow = combine(
        _aiGenerationState,
        _regeneratingNoteId,
        _expandedNoteId,
    ) { aiState, regenId, expandedId ->
        AiUiMeta(aiState, regenId, expandedId)
    }

    private val dialogStateFlow = combine(
        _showAddSheet,
        _editingNote,
        _showStatsSheet,
        _notePendingDelete,
    ) { addSheet, editNote, statsSheet, deleteNote ->
        DialogMeta(addSheet, editNote, statsSheet, deleteNote)
    }

    private val dueMetaFlow = combine(
        dueTodayFlow,
        overdueFlow,
    ) { dueToday, overdue ->
        dueToday to overdue
    }

    val uiState: StateFlow<StudyUiState> = combine(
        notesFlow,
        statsFlow,
        dueMetaFlow,
        queryMetaFlow,
        aiStatusFlow,
    ) { notes, stats, duePair, qMeta, aiMeta ->
        StudyUiState(
            notesState = notes,
            stats = stats,
            dueTodayItems = duePair.first,
            overdueItems = duePair.second,
            searchQuery = qMeta.query,
            activeFilter = qMeta.filter,
            sortOrder = qMeta.sort,
            aiGenerationState = aiMeta.aiState,
            regeneratingNoteId = aiMeta.regenId,
            expandedNoteId = aiMeta.expandedId,
            isSearchActive = qMeta.searchActive,
        )
    }.combine(dialogStateFlow) { state, dMeta ->
        state.copy(
            showAddSheet = dMeta.addSheet,
            editingNote = dMeta.editNote,
            showStatsSheet = dMeta.statsSheet,
            notePendingDelete = dMeta.deleteNote,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudyUiState())

    fun onSearchQueryChange(q: String) {
        _searchQuery.value = q
    }

    fun onToggleSearch() {
        val next = !_isSearchActive.value
        _isSearchActive.value = next
        if (!next) _searchQuery.value = ""
    }

    fun onFilterChange(f: NoteFilter) {
        _activeFilter.value = f
    }

    fun onSortChange(s: SortOrder) {
        _sortOrder.value = s
    }

    fun onToggleExpandNote(noteId: Int) {
        _expandedNoteId.value = if (_expandedNoteId.value == noteId) null else noteId
    }

    fun onShowAddSheet(show: Boolean) {
        if (!show) _editingNote.value = null
        _showAddSheet.value = show
    }

    fun onEditNote(note: StudyNote) {
        _editingNote.value = note
        _showAddSheet.value = true
    }

    fun onShowStatsSheet(show: Boolean) {
        _showStatsSheet.value = show
    }

    fun onRequestDeleteNote(note: StudyNote) {
        _notePendingDelete.value = note
    }

    fun onDismissDeleteNote() {
        _notePendingDelete.value = null
    }

    fun onConfirmDeleteNote() {
        val note = _notePendingDelete.value ?: return
        _notePendingDelete.value = null
        viewModelScope.launch {
            repository.delete(note)
            _uiEvent.emit(StudyUiEvent.ShowToast("\"${note.subject}\" deleted"))
        }
    }

    fun saveNote(
        subject: String,
        topicNotes: String,
        difficulty: Difficulty,
        dueDate: Long?,
    ) {
        val existing = _editingNote.value
        viewModelScope.launch {
            _aiGenerationState.value = AiGenerationState.Loading
            if (existing == null) {
                repository.generateAiSummary(subject, topicNotes)
                    .onSuccess { summary ->
                        repository.insert(
                            StudyNote(
                                subject = subject.trim(),
                                topicNotes = topicNotes.trim(),
                                aiFlashcardSummary = summary,
                                difficulty = difficulty,
                                dueDate = dueDate,
                            )
                        )
                        _aiGenerationState.value = AiGenerationState.Success
                        _showAddSheet.value = false
                        _uiEvent.emit(StudyUiEvent.ShowToast("Flashcard created & saved"))
                    }
                    .onFailure { e ->
                        val msg = e.message ?: "Unknown error"
                        _aiGenerationState.value = AiGenerationState.Error(msg)
                        _uiEvent.emit(StudyUiEvent.ShowToast("Generation failed: $msg"))
                    }
            } else {
                val notesChanged = existing.subject != subject.trim() || existing.topicNotes != topicNotes.trim()
                val updatedSummary = if (notesChanged) {
                    repository.generateAiSummary(subject, topicNotes).getOrElse { existing.aiFlashcardSummary }
                } else {
                    existing.aiFlashcardSummary
                }
                repository.update(
                    existing.copy(
                        subject = subject.trim(),
                        topicNotes = topicNotes.trim(),
                        aiFlashcardSummary = updatedSummary,
                        difficulty = difficulty,
                        dueDate = dueDate,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                _aiGenerationState.value = AiGenerationState.Success
                _editingNote.value = null
                _showAddSheet.value = false
                _uiEvent.emit(StudyUiEvent.ShowToast("Topic updated"))
            }
        }
    }

    fun toggleCompletion(note: StudyNote) {
        val newCompleted = !note.isCompleted
        viewModelScope.launch {
            repository.setCompleted(note.id, newCompleted)
            val msg = if (newCompleted) {
                "\"${note.subject}\" marked done"
            } else {
                "\"${note.subject}\" moved back to pending"
            }
            _uiEvent.emit(
                StudyUiEvent.ShowUndoSnackbar(
                    message = msg,
                    noteId = note.id,
                    previousCompleted = note.isCompleted,
                )
            )
        }
    }

    fun undoCompletion(noteId: Int, previousCompleted: Boolean) {
        viewModelScope.launch {
            repository.setCompleted(noteId, previousCompleted)
        }
    }

    fun togglePin(note: StudyNote) {
        val nextPinned = !note.isPinned
        viewModelScope.launch {
            repository.setPinned(note.id, nextPinned)
            val msg = if (nextPinned) "Pinned to top" else "Unpinned"
            _uiEvent.emit(StudyUiEvent.ShowToast(msg))
        }
    }

    fun markReviewed(note: StudyNote) {
        viewModelScope.launch {
            repository.recordReview(note.id)
            _uiEvent.emit(StudyUiEvent.ShowToast("Review logged — next session scheduled"))
        }
    }

    fun regenerateFlashcard(note: StudyNote) {
        viewModelScope.launch {
            _aiGenerationState.value = AiGenerationState.Loading
            _regeneratingNoteId.value = note.id
            regenerationCounter++
            repository.generateAiSummary(note.subject, note.topicNotes, styleIndex = regenerationCounter)
                .onSuccess { newSummary ->
                    repository.update(
                        note.copy(
                            aiFlashcardSummary = newSummary,
                            updatedAt = System.currentTimeMillis(),
                        )
                    )
                    _aiGenerationState.value = AiGenerationState.Success
                    _uiEvent.emit(StudyUiEvent.ShowToast("AI Flashcard refreshed"))
                }
                .onFailure { e ->
                    val msg = e.message ?: "Regeneration failed"
                    _aiGenerationState.value = AiGenerationState.Error(msg)
                    _uiEvent.emit(StudyUiEvent.ShowToast(msg))
                }
            _regeneratingNoteId.value = null
        }
    }

    private data class QueryMeta(
        val query: String,
        val filter: NoteFilter,
        val sort: SortOrder,
        val searchActive: Boolean,
    )

    private data class AiUiMeta(
        val aiState: AiGenerationState,
        val regenId: Int?,
        val expandedId: Int?,
    )

    private data class DialogMeta(
        val addSheet: Boolean,
        val editNote: StudyNote?,
        val statsSheet: Boolean,
        val deleteNote: StudyNote?,
    )

    class Factory(private val repository: StudyRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            StudyViewModel(repository) as T
    }
}

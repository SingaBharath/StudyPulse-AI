package com.bharath.studypulseai.presentation.ui.screen

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharath.studypulseai.domain.model.NoteFilter
import com.bharath.studypulseai.domain.model.SortOrder
import com.bharath.studypulseai.domain.model.StudyNote
import com.bharath.studypulseai.domain.model.StudyStats
import com.bharath.studypulseai.presentation.ui.components.AddNoteBottomSheet
import com.bharath.studypulseai.presentation.ui.components.EmptyState
import com.bharath.studypulseai.presentation.ui.components.NoteCardSkeleton
import com.bharath.studypulseai.presentation.ui.components.RingProgress
import com.bharath.studypulseai.presentation.ui.components.StudyNoteCard
import com.bharath.studypulseai.presentation.viewmodel.AiGenerationState
import com.bharath.studypulseai.presentation.viewmodel.NotesUiState
import com.bharath.studypulseai.presentation.viewmodel.StudyUiEvent
import com.bharath.studypulseai.presentation.viewmodel.StudyViewModel
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: StudyViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val showExtendedFab by remember { derivedStateOf { !listState.isScrollInProgress } }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collectLatest { event ->
            when (event) {
                is StudyUiEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
                is StudyUiEvent.ShowUndoSnackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoCompletion(
                            noteId = event.noteId,
                            previousCompleted = event.previousCompleted,
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CalmStudyTopBar(
                isSearchActive = uiState.isSearchActive,
                searchQuery = uiState.searchQuery,
                onSearchQuery = viewModel::onSearchQueryChange,
                onSearchToggle = viewModel::onToggleSearch,
                onSortClick = { showSortMenu = true },
                sortMenu = {
                    SortDropdownMenu(
                        expanded = showSortMenu,
                        currentSort = uiState.sortOrder,
                        onSelect = {
                            viewModel.onSortChange(it)
                            showSortMenu = false
                        },
                        onDismiss = { showSortMenu = false },
                    )
                },
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !uiState.isSearchActive,
                enter = scaleIn(tween(200)) + fadeIn(tween(200)),
                exit = scaleOut(tween(150)) + fadeOut(tween(150)),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.onShowAddSheet(true) },
                    icon = { Icon(Icons.Outlined.Add, "New note") },
                    text = { Text("New Study Note") },
                    expanded = showExtendedFab,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.large,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pv ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = pv.calculateTopPadding(), bottom = pv.calculateBottomPadding())
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = 100.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "dashboard") {
                    ProgressDashboard(
                        stats = uiState.stats,
                        onStatsClick = { viewModel.onShowStatsSheet(true) },
                    )
                }

                if (uiState.overdueItems.isNotEmpty()) {
                    item(key = "overdue_section") {
                        OverdueChecklistCard(
                            items = uiState.overdueItems,
                            onToggleComplete = viewModel::toggleCompletion,
                        )
                    }
                }

                item(key = "due_today_section") {
                    DueTodayChecklistCard(
                        items = uiState.dueTodayItems,
                        stats = uiState.stats,
                        onToggleComplete = viewModel::toggleCompletion,
                    )
                }

                if (uiState.aiGenerationState is AiGenerationState.Error) {
                    item(key = "ai_error") {
                        ErrorBanner((uiState.aiGenerationState as AiGenerationState.Error).message)
                    }
                }

                item(key = "filters") {
                    FilterRow(
                        activeFilter = uiState.activeFilter,
                        onFilterChange = viewModel::onFilterChange,
                        stats = uiState.stats,
                    )
                }

                when (val state = uiState.notesState) {
                    is NotesUiState.Loading -> {
                        items(4, key = { "sk_$it" }) { NoteCardSkeleton() }
                    }

                    is NotesUiState.Empty -> {
                        item(key = "empty") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                EmptyState(
                                    icon = if (uiState.searchQuery.isNotBlank()) {
                                        Icons.Outlined.SearchOff
                                    } else {
                                        Icons.AutoMirrored.Outlined.LibraryBooks
                                    },
                                    title = if (uiState.searchQuery.isNotBlank()) {
                                        "No results for \"${uiState.searchQuery}\""
                                    } else {
                                        "No study topics yet"
                                    },
                                    subtitle = if (uiState.searchQuery.isNotBlank()) {
                                        "Try a different search term"
                                    } else {
                                        "Tap the button below to create your first AI-powered flashcard"
                                    },
                                )
                            }
                        }
                    }

                    is NotesUiState.Success -> {
                        items(
                            items = state.notes,
                            key = { it.id },
                            contentType = { "note" },
                        ) { note ->
                            StudyNoteCard(
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(220),
                                    fadeOutSpec = tween(180),
                                    placementSpec = tween(300, easing = EaseOutCubic),
                                ),
                                note = note,
                                isExpanded = uiState.expandedNoteId == note.id,
                                onToggleExpand = { viewModel.onToggleExpandNote(note.id) },
                                onToggleComplete = { viewModel.toggleCompletion(note) },
                                onEditRequest = { viewModel.onEditNote(note) },
                                onDeleteRequest = { viewModel.onRequestDeleteNote(note) },
                                onReviewMark = { viewModel.markReviewed(note) },
                                onTogglePin = { viewModel.togglePin(note) },
                                onRegenerateAi = { viewModel.regenerateFlashcard(note) },
                                isRegenerating = uiState.regeneratingNoteId == note.id,
                            )
                        }
                    }

                    is NotesUiState.Error -> {
                        item(key = "error") { ErrorBanner(state.message) }
                    }
                }
            }

            if (uiState.isGeneratingAi) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer,
                )
            }
        }
    }

    if (uiState.showAddSheet) {
        AddNoteBottomSheet(
            isGenerating = uiState.isGeneratingAi,
            editingNote = uiState.editingNote,
            onSave = { subject, notes, difficulty, dueDate ->
                viewModel.saveNote(subject, notes, difficulty, dueDate)
            },
            onDismiss = { viewModel.onShowAddSheet(false) },
        )
    }

    if (uiState.showStatsSheet) {
        StatsBottomSheet(
            stats = uiState.stats,
            onDismiss = { viewModel.onShowStatsSheet(false) },
        )
    }

    uiState.notePendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = viewModel::onDismissDeleteNote,
            icon = {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp),
                )
            },
            title = { Text("Remove topic?") },
            text = {
                Text(
                    "\"${note.subject}\" will be permanently deleted from this device.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmDeleteNote,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = MaterialTheme.shapes.small,
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissDeleteNote) { Text("Keep") }
            },
            shape = MaterialTheme.shapes.large,
        )
    }
}

@Composable
private fun DueTodayChecklistCard(
    items: List<StudyNote>,
    stats: StudyStats,
    onToggleComplete: (StudyNote) -> Unit,
) {
    val animatedDueProgress by animateFloatAsState(
        targetValue = stats.dueTodayProgress,
        animationSpec = tween(500, easing = EaseOutCubic),
        label = "due_today_progress",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Due Today",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = if (stats.dueTodayRemaining == 0) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Text(
                        text = if (stats.dueTodayTotal > 0) {
                            "${stats.dueTodayCompleted} of ${stats.dueTodayTotal} done"
                        } else {
                            "0 remaining"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (stats.dueTodayRemaining == 0) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (stats.dueTodayTotal > 0) {
                LinearProgressIndicator(
                    progress = { animatedDueProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    strokeCap = StrokeCap.Round,
                )
            }

            if (stats.dueTodayRemaining == 0) {
                val celebrationScale by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = tween(420, easing = EaseOutBack),
                    label = "celebration_scale",
                )
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(celebrationScale),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TaskAlt,
                            contentDescription = "All done for today",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "All done for today",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                DueChecklistRow(
                    note = item,
                    onToggleComplete = { onToggleComplete(item) },
                )
            }
        }
    }
}

@Composable
private fun OverdueChecklistCard(
    items: List<StudyNote>,
    onToggleComplete: (StudyNote) -> Unit,
) {
    val shortDateFormatter = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Overdue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                Text(
                    text = "${items.size} item${if (items.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
                }
                val dueStr = item.dueDate?.let { shortDateFormatter.format(Date(it)) }.orEmpty()
                DueChecklistRow(
                    note = item,
                    subtitle = if (dueStr.isNotBlank()) "Was due $dueStr" else null,
                    onToggleComplete = { onToggleComplete(item) },
                )
            }
        }
    }
}

@Composable
private fun DueChecklistRow(
    note: StudyNote,
    subtitle: String? = null,
    onToggleComplete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleComplete() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = note.isCompleted,
            onCheckedChange = { onToggleComplete() },
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                checkmarkColor = Color.White,
            ),
        )
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = note.subject,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (note.isCompleted) TextDecoration.LineThrough else null,
                color = if (note.isCompleted) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalmStudyTopBar(
    isSearchActive: Boolean,
    searchQuery: String,
    onSearchQuery: (String) -> Unit,
    onSearchToggle: () -> Unit,
    onSortClick: () -> Unit,
    sortMenu: @Composable () -> Unit,
) {
    TopAppBar(
        windowInsets = WindowInsets(0.dp),
        title = {
            AnimatedContent(
                targetState = isSearchActive,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "topbar",
            ) { searching ->
                if (searching) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQuery,
                        placeholder = { Text("Search topics, notes...") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                } else {
                    Column {
                        Text(
                            "CalmWeek",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            "Study Notes & AI Flashcards",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        actions = {
            Box {
                sortMenu()
                IconButton(onClick = onSortClick) {
                    Icon(Icons.Outlined.SwapVert, "Sort", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onSearchToggle) {
                Icon(
                    if (isSearchActive) Icons.Outlined.Close else Icons.Outlined.Search,
                    if (isSearchActive) "Close" else "Search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
private fun SortDropdownMenu(
    expanded: Boolean,
    currentSort: SortOrder,
    onSelect: (SortOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        SortOrder.entries.forEach { order ->
            DropdownMenuItem(
                text = { Text(order.label, style = MaterialTheme.typography.bodyMedium) },
                onClick = { onSelect(order) },
                leadingIcon = if (order == currentSort) {
                    {
                        Icon(
                            Icons.Outlined.Check,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else null,
            )
        }
    }
}

@Composable
private fun ProgressDashboard(stats: StudyStats, onStatsClick: () -> Unit) {
    val animProg by animateFloatAsState(
        targetValue = stats.progressFraction,
        animationSpec = tween(900, easing = EaseOutCubic),
        label = "progress",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(0.dp),
        onClick = onStatsClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        0f to MaterialTheme.colorScheme.primaryContainer,
                        1f to MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    )
                )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Study Progress",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            "${stats.completed} of ${stats.total} topics mastered",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                    }
                    RingProgress(
                        progress = animProg,
                        label = "${(animProg * 100).toInt()}%",
                        size = 64.dp,
                        strokeWidth = 6.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    )
                }

                LinearProgressIndicator(
                    progress = { animProg },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    strokeCap = StrokeCap.Round,
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    StatItem("Total", "${stats.total}", Icons.AutoMirrored.Outlined.LibraryBooks)
                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    )
                    StatItem("Pending", "${stats.pendingCount}", Icons.Outlined.HourglassEmpty)
                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    )
                    StatItem("Mastered", "${stats.completed}", Icons.Outlined.TaskAlt)
                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    )
                    StatItem("Due Today", "${stats.dueTodayRemaining}", Icons.Outlined.Replay)
                }
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, icon: ImageVector) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            icon,
            null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun FilterRow(
    activeFilter: NoteFilter,
    onFilterChange: (NoteFilter) -> Unit,
    stats: StudyStats,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        NoteFilter.entries.forEach { filter ->
            val count = when (filter) {
                NoteFilter.ALL -> stats.total
                NoteFilter.PENDING -> stats.pendingCount
                NoteFilter.COMPLETED -> stats.completed
                NoteFilter.PINNED -> null
                NoteFilter.DUE -> stats.dueTodayRemaining
            }
            FilterChip(
                selected = activeFilter == filter,
                onClick = { onFilterChange(filter) },
                label = {
                    Text(
                        if (count != null) "${filter.label} ($count)" else filter.label,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                leadingIcon = if (activeFilter == filter) {
                    { Icon(Icons.Outlined.Check, null, Modifier.size(14.dp)) }
                } else null,
                shape = MaterialTheme.shapes.extraLarge,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

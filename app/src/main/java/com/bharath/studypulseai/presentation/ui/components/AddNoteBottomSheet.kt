package com.bharath.studypulseai.presentation.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.bharath.studypulseai.domain.model.Difficulty
import com.bharath.studypulseai.domain.model.StudyNote
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddNoteBottomSheet(
    isGenerating: Boolean,
    editingNote: StudyNote? = null,
    onSave: (subject: String, notes: String, difficulty: Difficulty, dueDate: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    var subject by remember(editingNote) { mutableStateOf(editingNote?.subject.orEmpty()) }
    var rawNotes by remember(editingNote) { mutableStateOf(editingNote?.topicNotes.orEmpty()) }
    var difficulty by remember(editingNote) { mutableStateOf(editingNote?.difficulty ?: Difficulty.MEDIUM) }
    var dueDate by remember(editingNote) { mutableStateOf<Long?>(editingNote?.dueDate ?: localNoonForDayOffset(0)) }
    var showDatePicker by remember { mutableStateOf(false) }

    var subjectError by remember { mutableStateOf(false) }
    var notesError by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }

    LaunchedEffect(editingNote) {
        if (editingNote == null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun validate(): Boolean {
        subjectError = subject.isBlank()
        notesError = rawNotes.isBlank()
        return !subjectError && !notesError
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (editingNote == null) "New Study Note" else "Edit Study Note",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "AI generates bullets & flashcards exclusively from your subject and notes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedTextField(
                value = subject,
                onValueChange = {
                    subject = it
                    subjectError = false
                },
                label = { Text("Subject or topic title") },
                placeholder = { Text("e.g. English Grammar, Organic Chemistry, World History") },
                leadingIcon = {
                    Icon(
                        Icons.AutoMirrored.Outlined.MenuBook,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                isError = subjectError,
                supportingText = if (subjectError) {
                    { Text("Subject is required") }
                } else null,
                singleLine = true,
                enabled = !isGenerating,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            OutlinedTextField(
                value = rawNotes,
                onValueChange = {
                    rawNotes = it
                    notesError = false
                },
                label = { Text("Study notes or syllabus bullets") },
                placeholder = { Text("Paste or type definitions, rules, dates, formulas, or concepts...") },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.EditNote,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                isError = notesError,
                supportingText = if (notesError) {
                    { Text("Notes content is required") }
                } else null,
                minLines = 4,
                maxLines = 8,
                enabled = !isGenerating,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (validate() && !isGenerating) {
                            onSave(subject.trim(), rawNotes.trim(), difficulty, dueDate)
                        }
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            // Due Date selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Due Date",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = dueDate?.let { dateFormatter.format(Date(it)) } ?: "No due date",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    SuggestionChip(
                        onClick = { if (!isGenerating) dueDate = localNoonForDayOffset(0) },
                        label = { Text("Today") },
                        shape = MaterialTheme.shapes.extraLarge,
                    )
                    SuggestionChip(
                        onClick = { if (!isGenerating) dueDate = localNoonForDayOffset(1) },
                        label = { Text("Tomorrow") },
                        shape = MaterialTheme.shapes.extraLarge,
                    )
                    SuggestionChip(
                        onClick = { if (!isGenerating) showDatePicker = true },
                        icon = { Icon(Icons.Outlined.CalendarToday, null, Modifier.size(15.dp)) },
                        label = { Text("Pick Date") },
                        shape = MaterialTheme.shapes.extraLarge,
                    )
                    if (dueDate != null) {
                        SuggestionChip(
                            onClick = { if (!isGenerating) dueDate = null },
                            icon = { Icon(Icons.Outlined.Close, null, Modifier.size(15.dp)) },
                            label = { Text("Clear") },
                            shape = MaterialTheme.shapes.extraLarge,
                        )
                    }
                }
            }

            // Difficulty Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Difficulty",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { d ->
                        val selected = difficulty == d
                        val (bg, fg) = when (d) {
                            Difficulty.EASY -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            Difficulty.MEDIUM -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                            Difficulty.HARD -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        }
                        FilterChip(
                            selected = selected,
                            enabled = !isGenerating,
                            onClick = { difficulty = d },
                            label = { Text(d.label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Outlined.Check, null, Modifier.size(14.dp)) }
                            } else null,
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = bg,
                                selectedLabelColor = fg,
                                selectedLeadingIconColor = fg,
                            ),
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Processes your notes offline (or via Gemini when configured) to extract key bullets and flashcards.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isGenerating,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("Cancel") }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        if (validate() && !isGenerating) {
                            onSave(subject.trim(), rawNotes.trim(), difficulty, dueDate)
                        }
                    },
                    enabled = !isGenerating,
                    modifier = Modifier.weight(2f),
                    shape = MaterialTheme.shapes.small,
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Generating...")
                    } else {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingNote == null) "Generate & Save" else "Update Note")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueDate ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMillis ->
                            dueDate = utcDatePickerMillisToLocalNoon(utcMillis)
                        }
                        showDatePicker = false
                    }
                ) { Text("Set Date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private fun localNoonForDayOffset(offsetDays: Int): Long {
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, offsetDays)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun utcDatePickerMillisToLocalNoon(utcMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMillis
    }
    return Calendar.getInstance().apply {
        set(
            utcCal.get(Calendar.YEAR),
            utcCal.get(Calendar.MONTH),
            utcCal.get(Calendar.DAY_OF_MONTH),
            12,
            0,
            0,
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

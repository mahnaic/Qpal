package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WhereToVote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DeviceCalendarEvent
import com.example.data.model.ExtractedTaskDraft
import com.example.data.model.MeetingNote
import com.example.data.model.NoteSentiment
import com.example.data.model.TaskPriority
import com.example.ui.components.CalendarDateField
import com.example.ui.components.CalendarTimeField
import com.example.ui.components.DealPulseDatePickerDialog
import com.example.ui.components.DealPulseTimePickerDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetaLinkChip
import com.example.ui.components.OptionalEntitySelectorRow
import com.example.ui.components.StatusPill
import com.example.ui.components.colors
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald900
import com.example.ui.util.FormatUtils
import com.example.viewmodel.AiExtractionUiState
import java.util.Locale

private enum class NotesFilter(val label: String) {
    ALL("All"),
    MEETINGS("Meetings"),
    VISITS("Visits"),
}

@Composable
fun MeetingNotesScreen(
    notes: List<MeetingNote>,
    upcomingCalendarEvents: List<DeviceCalendarEvent>,
    onNewNote: () -> Unit,
    onNewNoteFromCalendarEvent: (DeviceCalendarEvent) -> Unit,
    onDraftFollowUpForNote: (MeetingNote) -> Unit,
    onDeleteNote: (MeetingNote) -> Unit,
) {
    var selectedFilter by remember { mutableStateOf(NotesFilter.ALL) }
    val visitCount = remember(notes) { notes.count { it.isVisitCheckIn } }
    val meetingCount = notes.size - visitCount
    val visibleNotes = remember(notes, selectedFilter) {
        when (selectedFilter) {
            NotesFilter.ALL -> notes
            NotesFilter.MEETINGS -> notes.filter { !it.isVisitCheckIn }
            NotesFilter.VISITS -> notes.filter { it.isVisitCheckIn }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // AI Note-to-Task Highlight Banner
        item(key = "notes_ai_banner") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Meeting Notes -> Follow-Up Tasks",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Capture call notes and let Gemini extract action items, due dates, and calendar blocks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }

        // Quick capture from synced calendar meetings
        if (upcomingCalendarEvents.isNotEmpty()) {
            item(key = "calendar_meetings_strip") {
                Column {
                    Text(
                        text = "Capture Notes from Calendar",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(upcomingCalendarEvents.take(8), key = { "${it.eventId}_${it.startMillis}" }) { event ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .width(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNewNoteFromCalendarEvent(event) },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = Emerald600,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = FormatUtils.formatDateTimeShort(event.startMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = event.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Tap to log notes",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (visitCount > 0) {
            item(key = "notes_type_filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NotesFilter.entries) { filter ->
                        val count = when (filter) {
                            NotesFilter.ALL -> notes.size
                            NotesFilter.MEETINGS -> meetingCount
                            NotesFilter.VISITS -> visitCount
                        }
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text("${filter.label} · $count") },
                            modifier = Modifier.testTag("notes_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        if (visibleNotes.isEmpty()) {
            item(key = "notes_empty") {
                EmptyStateCard(
                    icon = Icons.Rounded.Description,
                    title = if (notes.isEmpty()) {
                        "Turn every call into clear next steps"
                    } else {
                        "No ${selectedFilter.label.lowercase()} logged yet"
                    },
                    subtitle = if (notes.isEmpty()) {
                        "Write or paste sales call notes, extract follow-up tasks with AI, and sync them straight to your calendar."
                    } else {
                        "Switch filters or capture a new note."
                    },
                    actionLabel = "Capture Meeting Note",
                    actionTestTag = "empty_add_note_button",
                    onAction = onNewNote,
                )
            }
        } else {
            items(visibleNotes, key = { it.id }) { note ->
                MeetingNoteCard(
                    note = note,
                    onDraftFollowUp = { onDraftFollowUpForNote(note) },
                    onDelete = { onDeleteNote(note) },
                )
            }
        }
    }
}

@Composable
private fun MeetingNoteCard(
    note: MeetingNote,
    onDraftFollowUp: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val (sentBg, sentFg) = note.parsedSentiment.colors()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("meeting_note_card_${note.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (note.isVisitCheckIn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WhereToVote,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "FIELD VISIT CHECK-IN",
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald600,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${FormatUtils.formatDateTimeShort(note.meetingDateMillis)} · ${note.authorName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = note.parsedSentiment.label,
                    containerColor = if (note.isVisitCheckIn && note.parsedSentiment == NoteSentiment.POSITIVE) Emerald100 else sentBg,
                    contentColor = if (note.isVisitCheckIn && note.parsedSentiment == NoteSentiment.POSITIVE) Emerald900 else sentFg,
                )
            }

            if (note.dealTitle.isNotBlank() || note.contactName.isNotBlank() || note.tasksGeneratedCount > 0L) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (note.dealTitle.isNotBlank()) {
                        MetaLinkChip(Icons.Rounded.TrendingUp, note.dealTitle)
                    }
                    if (note.contactName.isNotBlank()) {
                        MetaLinkChip(Icons.Rounded.Person, note.contactName)
                    }
                    if (note.tasksGeneratedCount > 0L) {
                        MetaLinkChip(
                            Icons.Rounded.TaskAlt,
                            "${note.tasksGeneratedCount} task${if (note.tasksGeneratedCount == 1L) "" else "s"}",
                        )
                    }
                }
            }

            if (note.aiSummary.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "AI Summary",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = note.aiSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (expanded) "Hide raw notes" else "View full notes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onDraftFollowUp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("draft_followup_for_note_${note.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Emerald600,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Draft Follow-Up",
                            style = MaterialTheme.typography.labelMedium,
                            color = Emerald600,
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete meeting note",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = note.rawNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeetingNoteComposerSheet(
    deals: List<Deal>,
    contacts: List<Contact>,
    preselectedDeal: Deal?,
    preselectedContact: Contact?,
    preselectedCalendarEvent: DeviceCalendarEvent?,
    aiState: AiExtractionUiState,
    hasCalendarPermission: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onExtractWithAi: (title: String, rawNotes: String, deal: Deal?, contact: Contact?) -> Unit,
    onToggleDraftSelected: (Int) -> Unit,
    onUpdateDraft: (Int, ExtractedTaskDraft) -> Unit,
    onSaveNoteAndTasks: (
        title: String,
        rawNotes: String,
        deal: Deal?,
        contact: Contact?,
        meetingDateMillis: Long,
        calendarEventId: String,
        autoSyncCalendar: Boolean,
        drafts: List<ExtractedTaskDraft>,
        aiSummary: String,
        sentiment: NoteSentiment,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingDraftIndex by remember { mutableStateOf<Int?>(null) }
    var title by remember(preselectedDeal, preselectedContact, preselectedCalendarEvent) {
        mutableStateOf(
            when {
                preselectedCalendarEvent != null -> preselectedCalendarEvent.title.take(140)
                preselectedDeal != null -> "${preselectedDeal.title} — Sync".take(140)
                preselectedContact != null -> "Call with ${preselectedContact.fullName}".take(140)
                else -> ""
            }
        )
    }
    var rawNotes by remember(preselectedCalendarEvent) {
        mutableStateOf(preselectedCalendarEvent?.description?.take(4000).orEmpty())
    }
    var selectedDeal by remember(preselectedDeal) { mutableStateOf(preselectedDeal) }
    var selectedContact by remember(preselectedContact, preselectedDeal, contacts) {
        mutableStateOf(
            preselectedContact ?: contacts.firstOrNull { it.id == preselectedDeal?.contactId }
        )
    }
    var autoSyncCalendar by remember(hasCalendarPermission) { mutableStateOf(hasCalendarPermission) }
    var meetingDateMillis by remember(preselectedCalendarEvent) {
        mutableLongStateOf(preselectedCalendarEvent?.startMillis ?: System.currentTimeMillis())
    }
    var showMeetingDatePicker by remember { mutableStateOf(false) }
    var showMeetingTimePicker by remember { mutableStateOf(false) }
    var voiceStatusMessage by remember { mutableStateOf<String?>(null) }
    var voiceStatusIsError by remember { mutableStateOf(false) }
    val calendarEventId = preselectedCalendarEvent?.eventId.orEmpty()

    val voiceDictationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val spoken = activityResult.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                rawNotes = if (rawNotes.isBlank()) {
                    spoken.take(10000)
                } else {
                    val separator = if (rawNotes.endsWith("\n") || rawNotes.endsWith(" ")) "" else "\n"
                    "$rawNotes$separator$spoken".take(10000)
                }
                voiceStatusIsError = false
                voiceStatusMessage = "Voice recap added — dictate more or extract AI tasks below."
            }
        }
    }

    val readyResult = (aiState as? AiExtractionUiState.Ready)?.result
    val selectedTaskCount = readyResult?.tasks?.count { it.selected } ?: 0

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("meeting_note_composer"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Log Sales Meeting Note",
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(140) },
                label = { Text("Meeting Title *") },
                placeholder = { Text("e.g., Q4 Security & Pricing Review") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_title_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CalendarDateField(
                    label = "Meeting Date",
                    valueText = FormatUtils.formatDateMedium(meetingDateMillis),
                    onClick = { showMeetingDatePicker = true },
                    modifier = Modifier.weight(1.25f),
                    testTag = "note_meeting_date_field",
                )
                CalendarTimeField(
                    label = "Time",
                    valueText = FormatUtils.formatTimeOnly(meetingDateMillis).ifBlank { "10:00 AM" },
                    onClick = { showMeetingTimePicker = true },
                    modifier = Modifier.weight(0.95f),
                    testTag = "note_meeting_time_field",
                )
            }

            if (deals.isNotEmpty()) {
                OptionalEntitySelectorRow(
                    label = "Link to Deal",
                    items = deals,
                    selectedId = selectedDeal?.id,
                    idOf = { it.id },
                    labelOf = { it.title },
                    onSelect = { deal ->
                        selectedDeal = deal
                        if (selectedContact == null && deal != null && deal.contactId.isNotBlank()) {
                            selectedContact = contacts.firstOrNull { it.id == deal.contactId }
                        }
                    },
                )
            }

            if (contacts.isNotEmpty()) {
                OptionalEntitySelectorRow(
                    label = "Link to Contact",
                    items = contacts,
                    selectedId = selectedContact?.id,
                    idOf = { it.id },
                    labelOf = { it.fullName },
                    onSelect = { selectedContact = it },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Call Recap & Notes",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            voiceStatusMessage = null
                            voiceStatusIsError = false
                            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your sales call recap...")
                            }
                            runCatching {
                                voiceDictationLauncher.launch(speechIntent)
                            }.onFailure { err ->
                                voiceStatusIsError = true
                                voiceStatusMessage = if (err is ActivityNotFoundException) {
                                    "Voice dictation isn't available on this device. Type or paste notes below."
                                } else {
                                    "Unable to launch voice dictation right now."
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("dictate_meeting_note_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Dictate meeting notes",
                            tint = Emerald600,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (rawNotes.isBlank()) "Dictate Note" else "Dictate More",
                            style = MaterialTheme.typography.labelMedium,
                            color = Emerald600,
                        )
                    }
                }

                OutlinedTextField(
                    value = rawNotes,
                    onValueChange = {
                        rawNotes = it.take(10000)
                        if (voiceStatusMessage != null) voiceStatusMessage = null
                    },
                    label = { Text("Meeting Notes *") },
                    placeholder = {
                        Text("Dictate or paste rough call notes, objections, deliverables, and timelines. Example: Send SOC2 report by Thursday, schedule technical demo with DevOps lead next Tuesday.")
                    },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_body_input"),
                )

                voiceStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (voiceStatusIsError) MaterialTheme.colorScheme.error else Emerald600,
                    )
                }
            }

            // AI Extraction Trigger
            Button(
                onClick = { onExtractWithAi(title, rawNotes, selectedDeal, selectedContact) },
                enabled = rawNotes.trim().length >= 10 && aiState !is AiExtractionUiState.Extracting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald600,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("extract_ai_tasks_button"),
            ) {
                if (aiState is AiExtractionUiState.Extracting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSecondary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Analyzing notes with Gemini AI...")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Extract Follow-Up Tasks with AI")
                }
            }

            // Authentic Error Surface
            if (aiState is AiExtractionUiState.Error) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = aiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // AI Extraction Preview & Interactive Task Checklist
            if (readyResult != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, Emerald600.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Emerald600,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("AI Analysis Ready", style = MaterialTheme.typography.titleSmall)
                            }
                            val (sBg, sFg) = readyResult.sentiment.colors()
                            StatusPill(readyResult.sentiment.label, sBg, sFg)
                        }

                        if (readyResult.summary.isNotBlank()) {
                            Text(
                                text = readyResult.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        if (readyResult.recommendedNextStep.isNotBlank()) {
                            Text(
                                text = "Next step: ${readyResult.recommendedNextStep}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = "Follow-Up Tasks ($selectedTaskCount selected)",
                            style = MaterialTheme.typography.labelLarge,
                        )

                        readyResult.tasks.forEachIndexed { index, draft ->
                            val (pBg, pFg) = draft.priority.colors()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onToggleDraftSelected(index) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Checkbox(
                                        checked = draft.selected,
                                        onCheckedChange = { onToggleDraftSelected(index) },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = draft.title,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        if (draft.details.isNotBlank()) {
                                            Text(
                                                text = draft.details,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            StatusPill(draft.priority.label, pBg, pFg)
                                            StatusPill(
                                                text = if (draft.dueInDays == 0) "Due today" else "In ${draft.dueInDays}d · ${draft.durationMinutes}m",
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { editingDraftIndex = index },
                                        modifier = Modifier.testTag("edit_draft_task_$index"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Edit extracted task",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (readyResult.tasks.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-sync tasks to Calendar", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = if (hasCalendarPermission) {
                                            "Adds 15m calendar reminders automatically."
                                        } else {
                                            "Connect calendar on Tasks tab for direct sync."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = autoSyncCalendar && hasCalendarPermission,
                                    onCheckedChange = { autoSyncCalendar = it },
                                    enabled = hasCalendarPermission,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(0.9f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSaveNoteAndTasks(
                            title,
                            rawNotes,
                            selectedDeal,
                            selectedContact,
                            meetingDateMillis,
                            calendarEventId,
                            autoSyncCalendar,
                            readyResult?.tasks.orEmpty(),
                            readyResult?.summary.orEmpty(),
                            readyResult?.sentiment ?: NoteSentiment.NEUTRAL,
                        )
                    },
                    enabled = title.isNotBlank() && rawNotes.isNotBlank() && !isSaving,
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("save_note_and_tasks_button"),
                ) {
                    Text(
                        text = if (selectedTaskCount > 0) {
                            "Save Note & $selectedTaskCount Task${if (selectedTaskCount == 1) "" else "s"}"
                        } else {
                            "Save Meeting Note"
                        }
                    )
                }
            }
        }
    }

    val draftIdx = editingDraftIndex
    val draftBeingEdited = if (draftIdx != null) readyResult?.tasks?.getOrNull(draftIdx) else null
    if (draftIdx != null && draftBeingEdited != null) {
        ExtractedTaskEditDialog(
            draft = draftBeingEdited,
            onDismiss = { editingDraftIndex = null },
            onSave = { updated ->
                onUpdateDraft(draftIdx, updated)
                editingDraftIndex = null
            },
        )
    }

    if (showMeetingDatePicker) {
        DealPulseDatePickerDialog(
            initialLocalMillis = meetingDateMillis,
            onDismiss = { showMeetingDatePicker = false },
            onDateSelected = { chosenMillis ->
                meetingDateMillis = chosenMillis
                showMeetingDatePicker = false
            },
        )
    }

    if (showMeetingTimePicker) {
        DealPulseTimePickerDialog(
            title = "Select Meeting Time",
            initialLocalMillis = meetingDateMillis,
            onDismiss = { showMeetingTimePicker = false },
            onTimeSelected = { chosenMillis ->
                meetingDateMillis = chosenMillis
                showMeetingTimePicker = false
            },
        )
    }
}

@Composable
private fun ExtractedTaskEditDialog(
    draft: ExtractedTaskDraft,
    onDismiss: () -> Unit,
    onSave: (ExtractedTaskDraft) -> Unit,
) {
    var draftTitle by remember(draft) { mutableStateOf(draft.title) }
    var draftDetails by remember(draft) { mutableStateOf(draft.details) }
    var draftPriority by remember(draft) { mutableStateOf(draft.priority) }
    var draftDueInDays by remember(draft) { mutableIntStateOf(draft.dueInDays) }
    var draftDuration by remember(draft) { mutableIntStateOf(draft.durationMinutes) }
    var showDraftDatePicker by remember { mutableStateOf(false) }
    val draftDueDateMillis = remember(draftDueInDays) {
        FormatUtils.millisDaysFromNowAtMorning(draftDueInDays, hourOfDay = 10)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Follow-Up Draft") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it.take(160) },
                    label = { Text("Task Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draftDetails,
                    onValueChange = { draftDetails = it.take(1000) },
                    label = { Text("Details") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = draftPriority == p,
                            onClick = { draftPriority = p },
                            label = { Text(p.label) },
                        )
                    }
                }
                Text("Due Date", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0 to "Today", 1 to "1d", 3 to "3d", 7 to "7d")) { (days, label) ->
                        FilterChip(
                            selected = draftDueInDays == days,
                            onClick = { draftDueInDays = days },
                            label = { Text(label) },
                        )
                    }
                }
                CalendarDateField(
                    label = "Pick Due Date",
                    valueText = FormatUtils.formatDateMedium(draftDueDateMillis),
                    supportingText = if (draftDueInDays == 0) "Due today" else "In $draftDueInDays day${if (draftDueInDays == 1) "" else "s"}",
                    onClick = { showDraftDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "draft_task_due_date_field",
                )
                Text("Duration", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        FilterChip(
                            selected = draftDuration == mins,
                            onClick = { draftDuration = mins },
                            label = { Text("${mins}m") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        draft.copy(
                            title = draftTitle.trim(),
                            details = draftDetails.trim(),
                            priority = draftPriority,
                            dueInDays = draftDueInDays,
                            durationMinutes = draftDuration,
                        )
                    )
                },
                enabled = draftTitle.isNotBlank(),
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (showDraftDatePicker) {
        DealPulseDatePickerDialog(
            initialLocalMillis = draftDueDateMillis,
            onDismiss = { showDraftDatePicker = false },
            onDateSelected = { chosenMillis ->
                draftDueInDays = FormatUtils.daysFromTodayForLocalMillis(chosenMillis)
                showDraftDatePicker = false
            },
        )
    }
}

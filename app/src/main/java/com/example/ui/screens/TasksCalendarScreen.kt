package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Calendar
import com.example.data.model.Contact
import com.example.data.model.Deal
import com.example.data.model.DeviceCalendarEvent
import com.example.data.model.FollowUpTask
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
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

private enum class TasksViewMode(val label: String) {
    LIST("List"),
    CALENDAR("Calendar"),
}

private enum class TaskFilter(val label: String) {
    OPEN("Open"),
    SYNCED("Synced"),
    COMPLETED("Done"),
    ALL("All"),
}

@Composable
fun TasksCalendarScreen(
    tasks: List<FollowUpTask>,
    hasCalendarPermission: Boolean,
    upcomingCalendarEvents: List<DeviceCalendarEvent>,
    calendarWindowEvents: List<DeviceCalendarEvent>,
    onRequestCalendarPermission: () -> Unit,
    onRefreshCalendar: () -> Unit,
    onSyncAllTasks: () -> Unit,
    onSyncTask: (FollowUpTask) -> Unit,
    onOpenTaskInCalendar: (FollowUpTask) -> Unit,
    onToggleTaskDone: (FollowUpTask) -> Unit,
    onEditTask: (FollowUpTask) -> Unit,
    onDeleteTask: (FollowUpTask) -> Unit,
    onAddTask: () -> Unit,
    onAddTaskForDate: (Long) -> Unit,
    onCaptureNoteForCalendarEvent: (DeviceCalendarEvent) -> Unit,
) {
    var viewMode by remember { mutableStateOf(TasksViewMode.LIST) }
    var filter by remember { mutableStateOf(TaskFilter.OPEN) }

    val openUnsyncedCount = remember(tasks) {
        tasks.count { it.parsedStatus == TaskStatus.OPEN && !it.syncedToCalendar }
    }
    val syncedCount = remember(tasks) {
        tasks.count { it.syncedToCalendar }
    }
    val openCount = remember(tasks) {
        tasks.count { it.parsedStatus == TaskStatus.OPEN }
    }

    val filteredTasks = remember(tasks, filter) {
        when (filter) {
            TaskFilter.OPEN -> tasks.filter { it.parsedStatus == TaskStatus.OPEN }
            TaskFilter.SYNCED -> tasks.filter { it.syncedToCalendar }
            TaskFilter.COMPLETED -> tasks.filter { it.parsedStatus == TaskStatus.DONE }
            TaskFilter.ALL -> tasks
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Segmented Switch: List | Calendar + quick task summary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TasksViewModeToggle(
                selected = viewMode,
                onSelect = { viewMode = it },
            )
            Text(
                text = "$openCount open · $syncedCount synced",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (viewMode == TasksViewMode.CALENDAR) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                InbuiltTasksCalendarView(
                    tasks = tasks,
                    calendarWindowEvents = calendarWindowEvents,
                    hasCalendarPermission = hasCalendarPermission,
                    onRequestCalendarPermission = onRequestCalendarPermission,
                    onRefreshCalendar = onRefreshCalendar,
                    onAddTaskForDate = onAddTaskForDate,
                    onToggleTaskDone = onToggleTaskDone,
                    onEditTask = onEditTask,
                    onSyncTask = onSyncTask,
                    onOpenTaskInCalendar = onOpenTaskInCalendar,
                    onDeleteTask = onDeleteTask,
                    onCaptureNoteForCalendarEvent = onCaptureNoteForCalendarEvent,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Calendar Sync Control Center
                item(key = "calendar_sync_card") {
                    CalendarSyncCard(
                        hasPermission = hasCalendarPermission,
                        openUnsyncedCount = openUnsyncedCount,
                        syncedCount = syncedCount,
                        upcomingEventCount = upcomingCalendarEvents.size,
                        onConnectCalendar = onRequestCalendarPermission,
                        onRefreshCalendar = onRefreshCalendar,
                        onSyncAllTasks = onSyncAllTasks,
                    )
                }

                // Upcoming Device Calendar Events
                if (upcomingCalendarEvents.isNotEmpty()) {
                    item(key = "upcoming_calendar_events") {
                        Column {
                            Text(
                                text = "Upcoming Device Calendar (${upcomingCalendarEvents.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(upcomingCalendarEvents.take(10), key = { "${it.eventId}_${it.startMillis}" }) { event ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .width(220.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onCaptureNoteForCalendarEvent(event) },
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = FormatUtils.formatDateTimeShort(event.startMillis),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Emerald600,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = event.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Tap to log meeting note",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter Chips
                item(key = "task_filters") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TaskFilter.entries) { candidate ->
                            val count = when (candidate) {
                                TaskFilter.OPEN -> openCount
                                TaskFilter.SYNCED -> syncedCount
                                TaskFilter.COMPLETED -> tasks.count { it.parsedStatus == TaskStatus.DONE }
                                TaskFilter.ALL -> tasks.size
                            }
                            FilterChip(
                                selected = filter == candidate,
                                onClick = { filter = candidate },
                                label = { Text("${candidate.label} ($count)") },
                            )
                        }
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item(key = "tasks_empty") {
                        EmptyStateCard(
                            icon = Icons.Rounded.TaskAlt,
                            title = if (tasks.isEmpty()) "No follow-up tasks yet" else "No tasks in ${filter.label}",
                            subtitle = if (tasks.isEmpty()) {
                                "Create a follow-up manually or extract action items automatically from your sales meeting notes."
                            } else {
                                "Switch filters or add a new follow-up reminder."
                            },
                            actionLabel = "Add Follow-Up Task",
                            actionTestTag = "empty_add_task_button",
                            onAction = onAddTask,
                        )
                    }
                } else {
                    items(filteredTasks, key = { it.id }) { task ->
                        FollowUpTaskCard(
                            task = task,
                            onToggleDone = { onToggleTaskDone(task) },
                            onEdit = { onEditTask(task) },
                            onSyncToCalendar = { onSyncTask(task) },
                            onOpenInCalendar = { onOpenTaskInCalendar(task) },
                            onDelete = { onDeleteTask(task) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksViewModeToggle(
    selected: TasksViewMode,
    onSelect: (TasksViewMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            TasksViewMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("tasks_mode_${mode.label.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (mode == TasksViewMode.LIST) {
                            Icons.Rounded.FormatListBulleted
                        } else {
                            Icons.Rounded.CalendarMonth
                        },
                        contentDescription = "${mode.label} view",
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarSyncCard(
    hasPermission: Boolean,
    openUnsyncedCount: Int,
    syncedCount: Int,
    upcomingEventCount: Int,
    onConnectCalendar: () -> Unit,
    onRefreshCalendar: () -> Unit,
    onSyncAllTasks: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (hasPermission) Emerald600.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (hasPermission) Icons.Rounded.EventAvailable else Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = if (hasPermission) Emerald600 else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (hasPermission) "Device Calendar Connected" else "Sync with Device Calendar",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (hasPermission) {
                                "$syncedCount tasks synced · $upcomingEventCount upcoming meetings"
                            } else {
                                "Push follow-up reminders directly or open via Calendar app."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (hasPermission) {
                    IconButton(onClick = onRefreshCalendar) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh calendar")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (!hasPermission) {
                Button(
                    onClick = onConnectCalendar,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_calendar_button"),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Connect Device Calendar")
                }
            } else {
                Button(
                    onClick = onSyncAllTasks,
                    enabled = openUnsyncedCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald600,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_all_calendar_button"),
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (openUnsyncedCount > 0) {
                            "Sync $openUnsyncedCount Open Task${if (openUnsyncedCount == 1) "" else "s"} to Calendar"
                        } else {
                            "All Open Tasks Synced"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FollowUpTaskCard(
    task: FollowUpTask,
    onToggleDone: () -> Unit,
    onEdit: () -> Unit,
    onSyncToCalendar: () -> Unit,
    onOpenInCalendar: () -> Unit,
    onDelete: () -> Unit,
) {
    val isDone = task.parsedStatus == TaskStatus.DONE
    val (pBg, pFg) = task.parsedPriority.colors()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable { onEdit() }
            .testTag("task_card_${task.id}"),
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Checkbox(
                    checked = isDone,
                    onCheckedChange = { onToggleDone() },
                    modifier = Modifier.testTag("task_checkbox_${task.id}"),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(task.parsedPriority.label, pBg, pFg)
                    }

                    if (task.details.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = task.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MetaLinkChip(
                            icon = Icons.Rounded.Schedule,
                            text = "${FormatUtils.formatDateTimeShort(task.dueAtMillis)} · ${task.durationMinutes}m",
                        )
                        if (task.dealTitle.isNotBlank()) {
                            MetaLinkChip(Icons.Rounded.TrendingUp, task.dealTitle)
                        } else if (task.contactName.isNotBlank()) {
                            MetaLinkChip(Icons.Rounded.Person, task.contactName)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (task.syncedToCalendar) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = Emerald100,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = Emerald900,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Synced to Calendar",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Emerald900,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onOpenInCalendar,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else {
                            TextButton(
                                onClick = onSyncToCalendar,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.testTag("sync_task_button_${task.id}"),
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add to Calendar", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.testTag("edit_task_button_${task.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Edit task",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(onClick = onDelete) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete task",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    existingTask: FollowUpTask? = null,
    initialDueAtMillis: Long? = null,
    deals: List<Deal>,
    contacts: List<Contact>,
    defaultAssignee: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        details: String,
        priority: TaskPriority,
        status: TaskStatus,
        dueAtMillis: Long,
        durationMinutes: Int,
        assigneeName: String,
        deal: Deal?,
        contact: Contact?,
        autoSyncCalendar: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = existingTask != null

    var title by remember(existingTask?.id) { mutableStateOf(existingTask?.title.orEmpty()) }
    var details by remember(existingTask?.id) { mutableStateOf(existingTask?.details.orEmpty()) }
    var priority by remember(existingTask?.id) {
        mutableStateOf(existingTask?.parsedPriority ?: TaskPriority.MEDIUM)
    }
    var status by remember(existingTask?.id) {
        mutableStateOf(existingTask?.parsedStatus ?: TaskStatus.OPEN)
    }
    var dueAtMillis by remember(existingTask?.id, initialDueAtMillis) {
        mutableLongStateOf(
            existingTask?.dueAtMillis?.takeIf { it > 0L }
                ?: initialDueAtMillis?.takeIf { it > 0L }
                ?: FormatUtils.millisDaysFromNowAtMorning(1, hourOfDay = 10)
        )
    }
    var durationMinutes by remember(existingTask?.id) {
        mutableIntStateOf(existingTask?.durationMinutes?.toInt()?.coerceIn(5, 480) ?: 30)
    }
    var assigneeName by remember(existingTask?.id, defaultAssignee) {
        mutableStateOf(existingTask?.assigneeName?.ifBlank { defaultAssignee } ?: defaultAssignee)
    }
    var selectedDeal by remember(existingTask?.id, deals) {
        mutableStateOf(deals.firstOrNull { it.id == existingTask?.dealId })
    }
    var selectedContact by remember(existingTask?.id, contacts) {
        mutableStateOf(contacts.firstOrNull { it.id == existingTask?.contactId })
    }
    var autoSyncCalendar by remember(existingTask?.id) {
        mutableStateOf(
            when {
                existingTask == null -> true
                existingTask.syncedToCalendar -> true
                else -> false
            }
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val durationOptions = remember(durationMinutes) {
        (listOf(15, 30, 45, 60) + durationMinutes).distinct().sorted()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isEditing) "Edit Follow-Up Task" else "New Follow-Up Task",
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(160) },
                label = { Text("Task Title *") },
                placeholder = { Text("e.g., Send revised MSA to legal team") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input"),
            )

            OutlinedTextField(
                value = details,
                onValueChange = { details = it.take(1000) },
                label = { Text("Details & Context") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_details_input"),
            )

            if (isEditing) {
                Column {
                    Text(
                        text = "Status",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = status == TaskStatus.OPEN,
                            onClick = { status = TaskStatus.OPEN },
                            label = { Text("Open") },
                        )
                        FilterChip(
                            selected = status == TaskStatus.DONE,
                            onClick = { status = TaskStatus.DONE },
                            label = { Text("Done") },
                        )
                    }
                }
            }

            Column {
                Text("Priority", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) },
                        )
                    }
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Due Schedule", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = FormatUtils.formatDateTimeShort(dueAtMillis),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                val scheduleOptions = listOf(0 to "Today", 1 to "Tomorrow", 3 to "In 3 Days", 7 to "Next Week")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(scheduleOptions) { (days, label) ->
                        FilterChip(
                            selected = isSameCalendarDayOffset(dueAtMillis, days),
                            onClick = {
                                dueAtMillis = applyDayOffsetPreservingTime(dueAtMillis, days)
                            },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalendarDateField(
                        label = "Due Date",
                        valueText = FormatUtils.formatDateMedium(dueAtMillis),
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1.25f),
                        testTag = "task_pick_date_button",
                    )
                    CalendarTimeField(
                        label = "Time",
                        valueText = FormatUtils.formatTimeOnly(dueAtMillis).ifBlank { "10:00 AM" },
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(0.95f),
                        testTag = "task_pick_time_button",
                    )
                }
            }

            Column {
                Text("Calendar Block Duration", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(durationOptions) { mins ->
                        FilterChip(
                            selected = durationMinutes == mins,
                            onClick = { durationMinutes = mins },
                            label = { Text("${mins}m") },
                        )
                    }
                }
            }

            if (deals.isNotEmpty()) {
                OptionalEntitySelectorRow(
                    label = "Linked Deal",
                    items = deals,
                    selectedId = selectedDeal?.id,
                    idOf = { it.id },
                    labelOf = { it.title },
                    onSelect = { selectedDeal = it },
                )
            }

            if (contacts.isNotEmpty()) {
                OptionalEntitySelectorRow(
                    label = "Linked Contact",
                    items = contacts,
                    selectedId = selectedContact?.id,
                    idOf = { it.id },
                    labelOf = { it.fullName },
                    onSelect = { selectedContact = it },
                )
            }

            OutlinedTextField(
                value = assigneeName,
                onValueChange = { assigneeName = it.take(80) },
                label = { Text("Assignee") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (existingTask?.syncedToCalendar == true) {
                            "Update Calendar event on save"
                        } else {
                            "Sync to Calendar on save"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = if (existingTask?.syncedToCalendar == true) {
                            "Updates the linked reminder block in your calendar."
                        } else {
                            "Schedules a 15m reminder block in your calendar."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoSyncCalendar,
                    onCheckedChange = { autoSyncCalendar = it },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            title,
                            details,
                            priority,
                            status,
                            dueAtMillis,
                            durationMinutes,
                            assigneeName,
                            selectedDeal,
                            selectedContact,
                            autoSyncCalendar,
                        )
                    },
                    enabled = title.isNotBlank() && !isSaving,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_task_button"),
                ) {
                    Text(if (isEditing) "Update Task" else "Save Task")
                }
            }
        }
    }

    if (showDatePicker) {
        DealPulseDatePickerDialog(
            initialLocalMillis = dueAtMillis,
            onDismiss = { showDatePicker = false },
            onDateSelected = { chosenMillis ->
                dueAtMillis = chosenMillis
                showDatePicker = false
            },
        )
    }

    if (showTimePicker) {
        DealPulseTimePickerDialog(
            title = "Select Due Time",
            initialLocalMillis = dueAtMillis,
            onDismiss = { showTimePicker = false },
            onTimeSelected = { chosenMillis ->
                dueAtMillis = chosenMillis
                showTimePicker = false
            },
        )
    }
}

private fun isSameCalendarDayOffset(millis: Long, daysFromToday: Int): Boolean {
    if (millis <= 0L) return false
    val target = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, daysFromToday) }
    val actual = Calendar.getInstance().apply { timeInMillis = millis }
    return target.get(Calendar.YEAR) == actual.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == actual.get(Calendar.DAY_OF_YEAR)
}

private fun applyDayOffsetPreservingTime(currentMillis: Long, daysFromToday: Int): Long {
    val existing = Calendar.getInstance().apply {
        timeInMillis = if (currentMillis > 0L) currentMillis else FormatUtils.millisDaysFromNowAtMorning(1, 10)
    }
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, daysFromToday.coerceAtLeast(0))
        set(Calendar.HOUR_OF_DAY, existing.get(Calendar.HOUR_OF_DAY))
        set(Calendar.MINUTE, existing.get(Calendar.MINUTE))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DeviceCalendarEvent
import com.example.data.model.FollowUpTask
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.ui.components.MetaLinkChip
import com.example.ui.components.StatusPill
import com.example.ui.components.colors
import com.example.ui.theme.Amber600
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald900
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SlateInk500
import com.example.ui.util.FormatUtils
import java.util.Calendar

private data class LocalDayKey(
    val year: Int,
    val monthZeroBased: Int,
    val dayOfMonth: Int,
) {
    fun toLocalMillis(hourOfDay: Int = 10, minute: Int = 0): Long =
        FormatUtils.localMillisForDate(year, monthZeroBased, dayOfMonth, hourOfDay, minute)

    companion object {
        fun today(): LocalDayKey {
            val cal = Calendar.getInstance()
            return LocalDayKey(
                year = cal.get(Calendar.YEAR),
                monthZeroBased = cal.get(Calendar.MONTH),
                dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            )
        }

        fun fromMillis(millis: Long): LocalDayKey? {
            if (millis <= 0L) return null
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            return LocalDayKey(
                year = cal.get(Calendar.YEAR),
                monthZeroBased = cal.get(Calendar.MONTH),
                dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            )
        }
    }
}

private sealed interface CalendarAgendaItem {
    val startMillis: Long
    val uniqueKey: String

    data class TaskItem(
        val task: FollowUpTask,
        override val startMillis: Long,
    ) : CalendarAgendaItem {
        override val uniqueKey: String = "task_${task.id}"
    }

    data class DeviceMeetingItem(
        val event: DeviceCalendarEvent,
        override val startMillis: Long,
    ) : CalendarAgendaItem {
        override val uniqueKey: String = "meeting_${event.eventId}_${event.startMillis}"
    }
}

private val WEEKDAY_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun InbuiltTasksCalendarView(
    tasks: List<FollowUpTask>,
    calendarWindowEvents: List<DeviceCalendarEvent>,
    hasCalendarPermission: Boolean,
    onRequestCalendarPermission: () -> Unit,
    onRefreshCalendar: () -> Unit,
    onAddTaskForDate: (Long) -> Unit,
    onToggleTaskDone: (FollowUpTask) -> Unit,
    onEditTask: (FollowUpTask) -> Unit,
    onSyncTask: (FollowUpTask) -> Unit,
    onOpenTaskInCalendar: (FollowUpTask) -> Unit,
    onDeleteTask: (FollowUpTask) -> Unit,
    onCaptureNoteForCalendarEvent: (DeviceCalendarEvent) -> Unit,
) {
    val today = remember { LocalDayKey.today() }
    var displayedYear by remember { mutableIntStateOf(today.year) }
    var displayedMonth by remember { mutableIntStateOf(today.monthZeroBased) }
    var selectedDay by remember { mutableStateOf(today) }

    // Group tasks and deduplicated device meetings by LocalDayKey
    val agendaByDay = remember(tasks, calendarWindowEvents) {
        val groupedTasks = mutableMapOf<LocalDayKey, MutableList<FollowUpTask>>()
        val linkedCalendarIdsByDay = mutableMapOf<LocalDayKey, MutableSet<String>>()

        tasks.forEach { task ->
            val key = LocalDayKey.fromMillis(task.dueAtMillis) ?: return@forEach
            groupedTasks.getOrPut(key) { mutableListOf() }.add(task)
            if (task.calendarEventId.isNotBlank()) {
                linkedCalendarIdsByDay.getOrPut(key) { mutableSetOf() }.add(task.calendarEventId)
            }
        }

        val combined = mutableMapOf<LocalDayKey, MutableList<CalendarAgendaItem>>()
        groupedTasks.forEach { (dayKey, dayTasks) ->
            val items = combined.getOrPut(dayKey) { mutableListOf() }
            dayTasks.forEach { task ->
                items.add(CalendarAgendaItem.TaskItem(task = task, startMillis = task.dueAtMillis))
            }
        }

        calendarWindowEvents.forEach { event ->
            val key = LocalDayKey.fromMillis(event.startMillis) ?: return@forEach
            val alreadyLinked = event.eventId.isNotBlank() &&
                linkedCalendarIdsByDay[key]?.contains(event.eventId) == true
            if (!alreadyLinked) {
                combined.getOrPut(key) { mutableListOf() }.add(
                    CalendarAgendaItem.DeviceMeetingItem(event = event, startMillis = event.startMillis)
                )
            }
        }

        combined.mapValues { (_, list) -> list.sortedBy { it.startMillis } }
    }

    val selectedDayAgenda = agendaByDay[selectedDay].orEmpty()
    val showTodayShortcut = displayedYear != today.year ||
        displayedMonth != today.monthZeroBased ||
        selectedDay != today

    fun shiftMonth(delta: Int) {
        val cal = Calendar.getInstance().apply {
            clear()
            set(displayedYear, displayedMonth, 1)
            add(Calendar.MONTH, delta)
        }
        displayedYear = cal.get(Calendar.YEAR)
        displayedMonth = cal.get(Calendar.MONTH)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("inbuilt_tasks_calendar_view"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Optional subtle Device Calendar prompt when not yet connected
        if (!hasCalendarPermission) {
            item(key = "calendar_connect_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onRequestCalendarPermission)
                        .testTag("calendar_view_connect_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = Emerald600,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Connect Device Calendar to show meetings on dates",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Connect",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Interactive Month Card
        item(key = "month_grid_card") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                    // Month Navigation Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { shiftMonth(-1) },
                                modifier = Modifier.testTag("calendar_prev_month_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Previous month",
                                )
                            }
                            Text(
                                text = FormatUtils.formatMonthYear(displayedYear, displayedMonth),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("calendar_month_title"),
                            )
                            IconButton(
                                onClick = { shiftMonth(1) },
                                modifier = Modifier.testTag("calendar_next_month_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Next month",
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showTodayShortcut) {
                                TextButton(
                                    onClick = {
                                        displayedYear = today.year
                                        displayedMonth = today.monthZeroBased
                                        selectedDay = today
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("calendar_jump_today_button"),
                                ) {
                                    Text("Today", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            if (hasCalendarPermission) {
                                IconButton(
                                    onClick = onRefreshCalendar,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Refresh device calendar",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Weekday Labels Row
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WEEKDAY_LABELS.forEach { weekday ->
                            Text(
                                text = weekday,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Animated Month Grid
                    AnimatedContent(
                        targetState = displayedYear to displayedMonth,
                        label = "month_grid_transition",
                    ) { (year, month) ->
                        MonthDaysGrid(
                            year = year,
                            monthZeroBased = month,
                            today = today,
                            selectedDay = selectedDay,
                            agendaByDay = agendaByDay,
                            onSelectDay = { dayKey -> selectedDay = dayKey },
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Compact Color Legend
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDotItem(color = Crimson600, label = "High")
                        LegendDotItem(color = Amber600, label = "Medium")
                        LegendDotItem(color = Cobalt600, label = "Low")
                        LegendDotItem(color = Emerald600, label = "Meeting")
                    }
                }
            }
        }

        // Selected Day Header + Quick "+ Add Task" button
        item(key = "selected_day_header") {
            val dayLabel = FormatUtils.formatDayHeader(
                selectedDay.year,
                selectedDay.monthZeroBased,
                selectedDay.dayOfMonth,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("calendar_selected_day_title"),
                        )
                        if (selectedDay == today) {
                            StatusPill(
                                text = "Today",
                                containerColor = Emerald100,
                                contentColor = Emerald900,
                            )
                        }
                    }
                    Text(
                        text = when (selectedDayAgenda.size) {
                            0 -> "No scheduled items"
                            1 -> "1 scheduled item"
                            else -> "${selectedDayAgenda.size} scheduled items"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Button(
                    onClick = { onAddTaskForDate(selectedDay.toLocalMillis(hourOfDay = 10, minute = 0)) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("calendar_add_task_for_day_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Add Task", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Selected Day Agenda Items or Empty State
        if (selectedDayAgenda.isEmpty()) {
            item(key = "empty_day_card") {
                val shortDayLabel = FormatUtils.formatDateShort(selectedDay.toLocalMillis())
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Event,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "No tasks or meetings on $shortDayLabel",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Schedule a follow-up call or reminder right on this date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onAddTaskForDate(selectedDay.toLocalMillis(hourOfDay = 10, minute = 0)) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("empty_day_add_task_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Task for $shortDayLabel")
                        }
                    }
                }
            }
        } else {
            items(selectedDayAgenda, key = { it.uniqueKey }) { agendaItem ->
                when (agendaItem) {
                    is CalendarAgendaItem.TaskItem -> {
                        CalendarTaskAgendaCard(
                            task = agendaItem.task,
                            onToggleDone = { onToggleTaskDone(agendaItem.task) },
                            onEdit = { onEditTask(agendaItem.task) },
                            onSyncToCalendar = { onSyncTask(agendaItem.task) },
                            onOpenInCalendar = { onOpenTaskInCalendar(agendaItem.task) },
                            onDelete = { onDeleteTask(agendaItem.task) },
                        )
                    }
                    is CalendarAgendaItem.DeviceMeetingItem -> {
                        CalendarDeviceMeetingCard(
                            event = agendaItem.event,
                            onTapToLogNote = { onCaptureNoteForCalendarEvent(agendaItem.event) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthDaysGrid(
    year: Int,
    monthZeroBased: Int,
    today: LocalDayKey,
    selectedDay: LocalDayKey,
    agendaByDay: Map<LocalDayKey, List<CalendarAgendaItem>>,
    onSelectDay: (LocalDayKey) -> Unit,
) {
    val cells = remember(year, monthZeroBased) {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, monthZeroBased, 1)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1 = Sun .. 7 = Sat
        val leadingBlanks = (firstDayOfWeek - Calendar.SUNDAY).coerceIn(0, 6)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        buildList<LocalDayKey?> {
            repeat(leadingBlanks) { add(null) }
            for (day in 1..daysInMonth) {
                add(LocalDayKey(year, monthZeroBased, day))
            }
            val remainder = size % 7
            if (remainder != 0) {
                repeat(7 - remainder) { add(null) }
            }
        }
    }

    val weeks = remember(cells) { cells.chunked(7) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        weeks.forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { dayKey ->
                    if (dayKey == null) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        )
                    } else {
                        val isToday = dayKey == today
                        val isSelected = dayKey == selectedDay
                        val dayItems = agendaByDay[dayKey].orEmpty()
                        val dots = remember(dayItems) {
                            buildDayIndicatorDots(dayItems)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .padding(horizontal = 2.dp, vertical = 1.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectDay(dayKey) }
                                .testTag("calendar_day_${dayKey.year}_${dayKey.monthZeroBased + 1}_${dayKey.dayOfMonth}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                else -> Color.Transparent
                                            }
                                        )
                                        .then(
                                            if (isToday && !isSelected) {
                                                Modifier.border(1.5.dp, Emerald600, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = dayKey.dayOfMonth.toString(),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isToday -> Emerald600
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }

                                Spacer(Modifier.height(3.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.height(6.dp),
                                ) {
                                    dots.forEach { dotColor ->
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildDayIndicatorDots(items: List<CalendarAgendaItem>): List<Color> {
    if (items.isEmpty()) return emptyList()
    val colors = mutableListOf<Color>()
    var hasHigh = false
    var hasMedium = false
    var hasLow = false
    var hasDone = false
    var hasMeeting = false

    items.forEach { item ->
        when (item) {
            is CalendarAgendaItem.TaskItem -> {
                if (item.task.parsedStatus == TaskStatus.DONE) {
                    hasDone = true
                } else {
                    when (item.task.parsedPriority) {
                        TaskPriority.HIGH -> hasHigh = true
                        TaskPriority.MEDIUM -> hasMedium = true
                        TaskPriority.LOW -> hasLow = true
                    }
                }
            }
            is CalendarAgendaItem.DeviceMeetingItem -> hasMeeting = true
        }
    }

    if (hasHigh) colors.add(Crimson600)
    if (hasMedium) colors.add(Amber600)
    if (hasLow) colors.add(Cobalt600)
    if (hasMeeting) colors.add(Emerald600)
    if (colors.isEmpty() && hasDone) colors.add(SlateInk500)
    return colors.take(3)
}

@Composable
private fun LegendDotItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CalendarTaskAgendaCard(
    task: FollowUpTask,
    onToggleDone: () -> Unit,
    onEdit: () -> Unit,
    onSyncToCalendar: () -> Unit,
    onOpenInCalendar: () -> Unit,
    onDelete: () -> Unit,
) {
    val isDone = task.parsedStatus == TaskStatus.DONE
    val (pBg, pFg) = task.parsedPriority.colors()
    val priorityBarColor = when {
        isDone -> SlateInk500
        task.parsedPriority == TaskPriority.HIGH -> Crimson600
        task.parsedPriority == TaskPriority.MEDIUM -> Amber600
        else -> Cobalt600
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onEdit)
            .testTag("calendar_agenda_task_${task.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Left Time Rail
            Column(
                modifier = Modifier.width(68.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = FormatUtils.formatTimeOnly(task.dueAtMillis).ifBlank { "10:00 AM" },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${task.durationMinutes}m",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(priorityBarColor)
                )
            }

            Spacer(Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = isDone,
                        onCheckedChange = { onToggleDone() },
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusPill(task.parsedPriority.label, pBg, pFg)
                }

                if (task.details.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = task.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (task.dealTitle.isNotBlank() || task.contactName.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task.dealTitle.isNotBlank()) {
                            MetaLinkChip(Icons.Rounded.TrendingUp, task.dealTitle)
                        }
                        if (task.contactName.isNotBlank()) {
                            MetaLinkChip(Icons.Rounded.Person, task.contactName)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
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
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Emerald900,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Synced",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Emerald900,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            TextButton(
                                onClick = onOpenInCalendar,
                                contentPadding = PaddingValues(horizontal = 6.dp),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Open", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        TextButton(
                            onClick = onSyncToCalendar,
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Edit task",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete task",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDeviceMeetingCard(
    event: DeviceCalendarEvent,
    onTapToLogNote: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Emerald600.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onTapToLogNote)
            .testTag("calendar_agenda_meeting_${event.eventId}_${event.startMillis}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.width(68.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = FormatUtils.formatTimeOnly(event.startMillis),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Emerald600,
                )
                if (event.endMillis > event.startMillis) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = FormatUtils.formatTimeOnly(event.endMillis),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Emerald600)
                )
            }

            Spacer(Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        text = "Calendar",
                        containerColor = Emerald100,
                        contentColor = Emerald900,
                    )
                }

                if (event.location.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = event.location,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tap to log meeting note",
                    style = MaterialTheme.typography.labelSmall,
                    color = Emerald600,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

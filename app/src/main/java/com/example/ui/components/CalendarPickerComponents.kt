package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.util.FormatUtils
import java.util.Calendar
import java.util.TimeZone

/**
 * Tappable read-only date field that opens a visual Calendar picker whenever tapped
 * without ever popping up the soft keyboard.
 */
@Composable
fun CalendarDateField(
    label: String,
    valueText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    testTag: String = "calendar_date_field",
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = valueText,
            onValueChange = {},
            readOnly = true,
            enabled = false,
            singleLine = true,
            label = { Text(label) },
            supportingText = supportingText?.let { text -> { Text(text) } },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = "Open calendar for $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTrailingIconColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .semantics {
                    role = Role.Button
                    contentDescription = "$label: $valueText. Tap to open calendar."
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .testTag(testTag),
        )
    }
}

/**
 * Tappable read-only time field that opens a visual clock TimePicker whenever tapped.
 */
@Composable
fun CalendarTimeField(
    label: String,
    valueText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "calendar_time_field",
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = valueText,
            onValueChange = {},
            readOnly = true,
            enabled = false,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = "Select time for $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTrailingIconColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .semantics {
                    role = Role.Button
                    contentDescription = "$label: $valueText. Tap to pick time."
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .testTag(testTag),
        )
    }
}

/**
 * Timezone-safe Material 3 Calendar DatePickerDialog that preserves the existing
 * local time-of-day from [initialLocalMillis].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DealPulseDatePickerDialog(
    initialLocalMillis: Long,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit,
    defaultHourOfDay: Int = 10,
) {
    val safeInitialMillis = remember(initialLocalMillis) {
        if (initialLocalMillis > 0L) initialLocalMillis else System.currentTimeMillis()
    }
    val initialUtcDateMillis = remember(safeInitialMillis) {
        val localCal = Calendar.getInstance().apply { timeInMillis = safeInitialMillis }
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
            )
        }.timeInMillis
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcDateMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedUtc = datePickerState.selectedDateMillis
                    if (selectedUtc != null) {
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = selectedUtc
                        }
                        val localCal = Calendar.getInstance().apply {
                            timeInMillis = safeInitialMillis
                            if (initialLocalMillis <= 0L) {
                                set(Calendar.HOUR_OF_DAY, defaultHourOfDay)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                        }
                        onDateSelected(localCal.timeInMillis)
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("date_picker_confirm_button"),
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

/**
 * Convenience Calendar DatePickerDialog for fields persisted as ISO strings ("YYYY-MM-DD").
 */
@Composable
fun DealPulseIsoDatePickerDialog(
    initialIsoDate: String,
    onDismiss: () -> Unit,
    onIsoDateSelected: (String) -> Unit,
) {
    val initialLocalMillis = remember(initialIsoDate) {
        FormatUtils.parseIsoDateToLocalMillis(initialIsoDate) ?: System.currentTimeMillis()
    }
    DealPulseDatePickerDialog(
        initialLocalMillis = initialLocalMillis,
        onDismiss = onDismiss,
        onDateSelected = { chosenMillis ->
            onIsoDateSelected(FormatUtils.formatIsoDateFromMillis(chosenMillis))
        },
    )
}

/**
 * Material 3 Clock TimePicker dialog that updates the local hour & minute of [initialLocalMillis].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DealPulseTimePickerDialog(
    title: String,
    initialLocalMillis: Long,
    onDismiss: () -> Unit,
    onTimeSelected: (Long) -> Unit,
) {
    val safeInitial = remember(initialLocalMillis) {
        if (initialLocalMillis > 0L) initialLocalMillis else System.currentTimeMillis()
    }
    val currentCal = remember(safeInitial) {
        Calendar.getInstance().apply { timeInMillis = safeInitial }
    }
    val timePickerState = rememberTimePickerState(
        initialHour = currentCal.get(Calendar.HOUR_OF_DAY),
        initialMinute = currentCal.get(Calendar.MINUTE),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = timePickerState) },
        confirmButton = {
            TextButton(
                onClick = {
                    val updated = Calendar.getInstance().apply {
                        timeInMillis = safeInitial
                        set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                        set(Calendar.MINUTE, timePickerState.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    onTimeSelected(updated)
                },
                modifier = Modifier.testTag("time_picker_confirm_button"),
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

package com.example.data.calendar

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.DeviceCalendarEvent
import com.example.data.model.FollowUpTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.TimeZone

private const val TAG = "CalendarSyncManager"

sealed interface CalendarSyncResult {
    data class SyncedDirectly(val calendarEventId: String, val calendarName: String) : CalendarSyncResult
    data class NeedsCalendarIntentFallback(val reason: String) : CalendarSyncResult
    data class Error(val message: String) : CalendarSyncResult
}

class CalendarSyncManager(private val context: Context) {

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun hasFullCalendarPermissions(): Boolean = hasReadPermission() && hasWritePermission()

    /**
     * Queries upcoming events in the next [daysAhead] days from Android CalendarProvider.
     */
    suspend fun fetchUpcomingMeetings(daysAhead: Int = 7): List<DeviceCalendarEvent> =
        fetchCalendarEvents(daysBack = 0, daysAhead = daysAhead, maxEvents = 20)

    /**
     * Queries calendar event instances across a wider past/future window for the inbuilt month calendar.
     */
    suspend fun fetchCalendarEvents(
        daysBack: Int = 30,
        daysAhead: Int = 90,
        maxEvents: Int = 120,
    ): List<DeviceCalendarEvent> =
        withContext(Dispatchers.IO) {
            if (!hasReadPermission()) return@withContext emptyList()
            val results = mutableListOf<DeviceCalendarEvent>()
            val now = System.currentTimeMillis()
            val startWindow = if (daysBack > 0) {
                now - daysBack * 24L * 60L * 60L * 1000L
            } else {
                now - 2L * 60L * 60L * 1000L
            }
            val endWindow = now + daysAhead * 24L * 60L * 60L * 1000L

            try {
                val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
                    android.content.ContentUris.appendId(this, startWindow)
                    android.content.ContentUris.appendId(this, endWindow)
                }.build()

                val projection = arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.EVENT_LOCATION,
                    CalendarContract.Instances.DESCRIPTION,
                )

                context.contentResolver.query(
                    uri,
                    projection,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                    val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                    val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                    val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                    val locIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                    val descIdx = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)

                    while (cursor.moveToNext() && results.size < maxEvents) {
                        val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                        if (title.isBlank()) continue
                        val eventId = if (idIdx >= 0) cursor.getLong(idIdx).toString() else ""
                        val begin = if (beginIdx >= 0) cursor.getLong(beginIdx) else now
                        val end = if (endIdx >= 0) cursor.getLong(endIdx) else begin + 30L * 60L * 1000L
                        val location = if (locIdx >= 0) cursor.getString(locIdx).orEmpty() else ""
                        val desc = if (descIdx >= 0) cursor.getString(descIdx).orEmpty() else ""
                        results.add(
                            DeviceCalendarEvent(
                                eventId = eventId,
                                title = title,
                                startMillis = begin,
                                endMillis = end,
                                location = location,
                                description = desc,
                            )
                        )
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Calendar read permission denied", e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed reading calendar instances", e)
            }
            results
        }

    /**
     * Inserts a follow-up task directly into the device's primary writable calendar (Google Calendar / synced calendar)
     * with a 15-minute reminder.
     */
    suspend fun syncTaskToDeviceCalendar(task: FollowUpTask): CalendarSyncResult =
        withContext(Dispatchers.IO) {
            if (!hasWritePermission()) {
                return@withContext CalendarSyncResult.NeedsCalendarIntentFallback(
                    "Grant Calendar permission for direct sync, or open your Calendar app."
                )
            }

            try {
                val primaryCalendar = findWritableCalendar()
                    ?: return@withContext CalendarSyncResult.NeedsCalendarIntentFallback(
                        "No writable calendar account found on this device. Opening Calendar app instead."
                    )

                val startMillis = if (task.dueAtMillis > 0L) {
                    task.dueAtMillis
                } else {
                    System.currentTimeMillis() + 24L * 60L * 60L * 1000L
                }
                val durationMs = task.durationMinutes.coerceIn(15L, 240L) * 60L * 1000L
                val endMillis = startMillis + durationMs

                val description = buildEventDescription(task)
                val existingEventIdLong = task.calendarEventId.toLongOrNull()
                if (existingEventIdLong != null && existingEventIdLong > 0L) {
                    val updateValues = ContentValues().apply {
                        put(CalendarContract.Events.DTSTART, startMillis)
                        put(CalendarContract.Events.DTEND, endMillis)
                        put(CalendarContract.Events.TITLE, "[Qpal] ${task.title}")
                        put(CalendarContract.Events.DESCRIPTION, description)
                        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    }
                    val updateUri = android.content.ContentUris.withAppendedId(
                        CalendarContract.Events.CONTENT_URI,
                        existingEventIdLong,
                    )
                    val rowsUpdated = runCatching {
                        context.contentResolver.update(updateUri, updateValues, null, null)
                    }.getOrDefault(0)
                    if (rowsUpdated > 0) {
                        return@withContext CalendarSyncResult.SyncedDirectly(
                            calendarEventId = task.calendarEventId,
                            calendarName = primaryCalendar.second,
                        )
                    }
                }

                val values = ContentValues().apply {
                    put(CalendarContract.Events.DTSTART, startMillis)
                    put(CalendarContract.Events.DTEND, endMillis)
                    put(CalendarContract.Events.TITLE, "[Qpal] ${task.title}")
                    put(CalendarContract.Events.DESCRIPTION, description)
                    put(CalendarContract.Events.CALENDAR_ID, primaryCalendar.first)
                    put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    put(CalendarContract.Events.HAS_ALARM, 1)
                }

                val insertedUri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                val eventId = insertedUri?.lastPathSegment
                    ?: return@withContext CalendarSyncResult.Error("Calendar provider did not return an event ID.")

                // Attach a 15-minute reminder notification
                val reminderValues = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, eventId.toLongOrNull() ?: 0L)
                    put(CalendarContract.Reminders.MINUTES, 15)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                runCatching {
                    context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminderValues)
                }

                CalendarSyncResult.SyncedDirectly(
                    calendarEventId = eventId,
                    calendarName = primaryCalendar.second
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "Calendar write permission rejected", e)
                CalendarSyncResult.NeedsCalendarIntentFallback("Calendar permission denied.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed inserting calendar event", e)
                CalendarSyncResult.Error(e.localizedMessage ?: "Failed syncing to calendar.")
            }
        }

    private fun findWritableCalendar(): Pair<Long, String>? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        var fallback: Pair<Long, String>? = null
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
            val nameIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val primaryIdx = cursor.getColumnIndex(CalendarContract.Calendars.IS_PRIMARY)

            while (cursor.moveToNext()) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().ifBlank { "Primary Calendar" } else "Primary Calendar"
                val isPrimary = primaryIdx >= 0 && cursor.getInt(primaryIdx) == 1
                if (isPrimary) {
                    return id to name
                }
                if (fallback == null) {
                    fallback = id to name
                }
            }
        }
        return fallback
    }

    /**
     * Zero-permission fallback Intent that opens the user's Calendar app pre-filled with the task.
     */
    fun buildInsertCalendarIntent(task: FollowUpTask): Intent {
        val startMillis = if (task.dueAtMillis > 0L) {
            task.dueAtMillis
        } else {
            System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        }
        val endMillis = startMillis + task.durationMinutes.coerceIn(15L, 240L) * 60L * 1000L

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.TITLE, "[Qpal] ${task.title}")
            putExtra(CalendarContract.Events.DESCRIPTION, buildEventDescription(task))
        }
    }

    private fun buildEventDescription(task: FollowUpTask): String = buildString {
        if (task.details.isNotBlank()) appendLine(task.details)
        if (task.dealTitle.isNotBlank()) appendLine("Deal: ${task.dealTitle}")
        if (task.contactName.isNotBlank()) appendLine("Contact: ${task.contactName}")
        appendLine("Priority: ${task.parsedPriority.label}")
        append("Synced from Qpal")
    }
}

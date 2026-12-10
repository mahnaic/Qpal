package com.example.ui.util

import com.example.data.model.DealCurrency
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val usNumberFormat: NumberFormat
        get() = NumberFormat.getIntegerInstance(Locale.US)

    private val indiaNumberFormat: NumberFormat
        get() = NumberFormat.getIntegerInstance(Locale.Builder().setLanguage("en").setRegion("IN").build())

    fun formatUsd(amountUsd: Long): String = formatCurrency(amountUsd, DealCurrency.USD)

    fun formatCompactUsd(amountUsd: Long): String = formatCompactCurrency(amountUsd, DealCurrency.USD)

    fun formatCurrency(amount: Long, currency: DealCurrency): String {
        val formattedNumber = if (currency == DealCurrency.INR) {
            indiaNumberFormat.format(amount)
        } else {
            usNumberFormat.format(amount)
        }
        return "${currency.symbol}$formattedNumber"
    }

    fun formatCompactCurrency(amount: Long, currency: DealCurrency): String {
        val sym = currency.symbol
        if (currency == DealCurrency.INR) {
            return when {
                amount >= 10_000_000L -> String.format(Locale.US, "%s%.2fCr", sym, amount / 10_000_000.0)
                amount >= 100_000L -> String.format(Locale.US, "%s%.1fL", sym, amount / 100_000.0)
                amount >= 1_000L -> String.format(Locale.US, "%s%.1fK", sym, amount / 1_000.0)
                else -> formatCurrency(amount, currency)
            }
        }
        return when {
            amount >= 1_000_000_000L -> String.format(Locale.US, "%s%.1fB", sym, amount / 1_000_000_000.0)
            amount >= 1_000_000L -> String.format(Locale.US, "%s%.1fM", sym, amount / 1_000_000.0)
            amount >= 10_000L -> String.format(Locale.US, "%s%.0fK", sym, amount / 1_000.0)
            amount >= 1_000L -> String.format(Locale.US, "%s%.1fK", sym, amount / 1_000.0)
            else -> formatCurrency(amount, currency)
        }
    }

    fun formatDateShort(millis: Long): String {
        if (millis <= 0L) return "No date"
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun formatDateMedium(millis: Long): String {
        if (millis <= 0L) return "Select date"
        val fmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun formatDateTimeShort(millis: Long): String {
        if (millis <= 0L) return "Unscheduled"
        val fmt = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun formatTimeOnly(millis: Long): String {
        if (millis <= 0L) return ""
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, monthZeroBased, 1)
        }
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun formatDayHeader(year: Int, monthZeroBased: Int, dayOfMonth: Int): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(year, monthZeroBased, dayOfMonth)
        }
        return SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun formatIsoDateDaysFromNow(daysFromNow: Int): String {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, daysFromNow)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun formatIsoDateFromMillis(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun parseIsoDateToLocalMillis(isoDate: String, hourOfDay: Int = 10): Long? {
        val trimmed = isoDate.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split("-")
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (year !in 1970..2200 || month !in 1..12 || day !in 1..31) return null
        return Calendar.getInstance().apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hourOfDay, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.runCatching { timeInMillis }.getOrNull()
    }

    fun formatIsoDateFriendly(isoDate: String): String {
        val millis = parseIsoDateToLocalMillis(isoDate)
        return if (millis != null) {
            formatDateMedium(millis)
        } else {
            isoDate.ifBlank { "Select date" }
        }
    }

    fun localMillisForDate(
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int,
        hourOfDay: Int = 10,
        minute: Int = 0,
    ): Long = Calendar.getInstance().apply {
        clear()
        set(year, monthZeroBased, dayOfMonth, hourOfDay, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun daysFromTodayForLocalMillis(millis: Long): Int {
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetCal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffDays = kotlin.math.round(
            (targetCal.timeInMillis - todayCal.timeInMillis) / (24.0 * 60.0 * 60.0 * 1000.0)
        ).toInt()
        return diffDays.coerceIn(0, 365)
    }

    fun millisDaysFromNowAtMorning(daysFromNow: Int, hourOfDay: Int = 10): Long {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, daysFromNow.coerceAtLeast(0))
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                timeInMillis = System.currentTimeMillis() + 60L * 60L * 1000L
            }
        }
        return cal.timeInMillis
    }

    fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }
}

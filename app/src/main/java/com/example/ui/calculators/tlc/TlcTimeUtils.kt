package com.example.ui.calculators.tlc

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Pure JVM time calculation and formatting helpers for TLC reaction monitoring.
 * Computes elapsed reaction time (`t = ...`) directly from a reaction start timestamp
 * and each TLC plate's clock timestamp.
 */
object TlcTimeUtils {

    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MINUTES_PER_HOUR = 60L
    private const val HOURS_PER_DAY = 24L
    private const val MINUTES_PER_DAY = MINUTES_PER_HOUR * HOURS_PER_DAY

    /**
     * Zeroes out seconds and milliseconds so clock-based elapsed calculations are exact to the minute.
     */
    fun truncateToMinute(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Formats elapsed time between [startMillis] and [plateMillis] into a compact lab label:
     * - `plateMillis <= startMillis` (or within 1 minute): `"t = 0m"`
     * - `< 60 min`: `"t = 45m"`
     * - `1h..23h 59m`: `"t = 5h 56m"` (or `"t = 2h"` when minutes == 0)
     * - `>= 24h`: `"t = 1d 4h 15m"` (or `"t = 2d 3h"` when minutes == 0, `"t = 1d"` when both 0)
     */
    fun formatElapsedReactionTime(startMillis: Long, plateMillis: Long): String {
        val diffMs = plateMillis - startMillis
        if (diffMs < MILLIS_PER_MINUTE) {
            return "t = 0m"
        }

        val totalMinutes = diffMs / MILLIS_PER_MINUTE
        if (totalMinutes < MINUTES_PER_HOUR) {
            return "t = ${totalMinutes}m"
        }

        val days = totalMinutes / MINUTES_PER_DAY
        val hours = (totalMinutes % MINUTES_PER_DAY) / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR

        return if (days == 0L) {
            if (minutes == 0L) "t = ${hours}h" else "t = ${hours}h ${minutes}m"
        } else {
            buildString {
                append("t = ${days}d")
                if (hours > 0L) append(" ${hours}h")
                if (minutes > 0L) append(" ${minutes}m")
            }
        }
    }

    /**
     * Formats a timestamp as 24-hour clock time (e.g., `"09:30"`, `"15:26"`).
     */
    fun formatClockTime(millis: Long): String {
        return SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))
    }

    /**
     * Formats a timestamp as a concise calendar date (e.g., `"Dec 23"`).
     */
    fun formatDateShort(millis: Long): String {
        return SimpleDateFormat("MMM d", Locale.US).format(Date(millis))
    }

    /**
     * Formats a timestamp as concise date + 24-hour clock time (e.g., `"Dec 23, 09:30"`).
     */
    fun formatDateAndTime(millis: Long): String {
        return SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(millis))
    }

    /**
     * Formats the combined display label used on plate cards and status banners
     * (e.g., `"15:26 • t = 5h 56m"`).
     */
    fun formatPlateDisplayLabel(startMillis: Long, plateMillis: Long): String {
        return "${formatClockTime(plateMillis)} • ${formatElapsedReactionTime(startMillis, plateMillis)}"
    }

    /**
     * Resolves the effective reaction start timestamp for a profile, safely falling back to
     * earliest plate timestamp or [TlcReactionProfile.createdAt] for legacy profiles/backups.
     */
    fun resolveEffectiveStartMillis(
        profile: TlcReactionProfile,
        profilePlates: List<TlcPlateEntry>
    ): Long {
        if (profile.reactionStartMillis > 0L) return profile.reactionStartMillis
        val earliestPlateTs = profilePlates.minOfOrNull { it.timestamp }?.takeIf { it > 0L }
        return earliestPlateTs ?: profile.createdAt
    }

    /**
     * Computes the non-negative local calendar-day offset between [startMillis] and [plateMillis]
     * (`0` = same day, `1` = +1d, `2` = +2d, etc.).
     */
    fun computeDayOffset(startMillis: Long, plateMillis: Long): Int {
        val startDay = startOfLocalDay(startMillis)
        val plateDay = startOfLocalDay(plateMillis)
        val diffDays = ((plateDay - startDay) / (24L * 60L * 60L * 1000L)).toInt()
        return diffDays.coerceAtLeast(0)
    }

    /**
     * Returns `true` when picking ([hourOfDay], [minute]) on the same calendar day as
     * [startMillis] would fall strictly before [startMillis] (suggesting an overnight `+1d` plate).
     */
    fun shouldSuggestNextDay(startMillis: Long, hourOfDay: Int, minute: Int): Boolean {
        val sameDayCandidate = resolvePlateTimestampWithDayOffset(
            startMillis = startMillis,
            hourOfDay = hourOfDay,
            minute = minute,
            dayOffset = 0
        )
        return sameDayCandidate < truncateToMinute(startMillis)
    }

    /**
     * Builds a timestamp anchored to [startMillis]'s local calendar date plus [dayOffset] days,
     * with the given 24-hour [hourOfDay] and [minute].
     */
    fun resolvePlateTimestampWithDayOffset(
        startMillis: Long,
        hourOfDay: Int,
        minute: Int,
        dayOffset: Int
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, dayOffset.coerceAtLeast(0))
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Builds a timestamp from an explicit calendar date and 24-hour clock time.
     */
    fun buildTimestamp(
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int,
        hourOfDay: Int,
        minute: Int
    ): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Builds a timestamp anchored to today's local date at the given 24-hour clock time.
     */
    fun todayAt(hourOfDay: Int, minute: Int, dayOffset: Int = 0): Long {
        val now = System.currentTimeMillis()
        return resolvePlateTimestampWithDayOffset(
            startMillis = now,
            hourOfDay = hourOfDay,
            minute = minute,
            dayOffset = dayOffset
        )
    }

    /**
     * Parses a 24-hour clock string such as `"09:30"`, `"9:30"`, or `"15:26"` into `(hour, minute)`.
     * Returns `null` if invalid.
     */
    fun parseClockTime(raw: String): Pair<Int, Int>? {
        val trimmed = raw.trim()
        val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(trimmed) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    private fun startOfLocalDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}

package com.example.ui.wellness.timetracker

import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared visual tokens matching Lab Timeline & Routine Scheduler and Lab Wellness & Focus.
 */
internal object TimeTrackerPalette {
    val LightCanvas = Color(0xFFF8F9FA)
    val LightCard = Color(0xFFFFFFFF)
    val SubtleBorder = Color(0xFFE2E8F0)

    // Hero Timer Card (Lab Timeline dark instrument styling)
    val HeroNavy = Color(0xFF0F172A)
    val HeroSurface = Color(0xFF1E293B)
    val HeroBorder = Color(0xFF334155)
    val HeroMuted = Color(0xFF94A3B8)

    // Primary Semantic Accents
    val Emerald = Color(0xFF10B981)
    val EmeraldDeep = Color(0xFF065F46)
    val PurplePrimary = Color(0xFF6D28D9)
    val PurpleAccent = Color(0xFF7C3AED)
    val PurpleSoftBg = Color(0xFFEDE9FE)
    val Amber = Color(0xFFF59E0B)
    val AmberDeep = Color(0xFF78350F)
    val Rose = Color(0xFFF43F5E)
    val RoseDeep = Color(0xFF881337)
    val SlateText = Color(0xFF475569)

    val ProjectColorOptions: List<String> = listOf(
        "#7C3AED", // Purple
        "#10B981", // Emerald
        "#3B82F6", // Royal Blue
        "#F59E0B", // Amber
        "#EC4899", // Pink
        "#06B6D4", // Cyan
        "#EF4444", // Crimson
        "#6366F1"  // Indigo
    )
}

internal enum class TimeTrackerTab(val label: String) {
    TIMER("Timer & Tasks"),
    ANALYTICS("Analytics"),
    PROJECTS("Projects")
}

internal fun parseProjectColor(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Exception) {
    TimeTrackerPalette.PurpleAccent
}

internal fun formatDigitalClock(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

internal fun formatCompactDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    return when {
        h > 0L && m > 0L -> "${h}h ${m}m"
        h > 0L -> "${h}h"
        m > 0L -> "${m}m"
        else -> "${safe}s"
    }
}

internal fun formatShortDate(millis: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(millis))

internal fun formatTimeOfDay(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

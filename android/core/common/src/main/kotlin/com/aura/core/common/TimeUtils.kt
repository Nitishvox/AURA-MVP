package com.aura.core.common

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object TimeUtils {
    private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val dayShort = DateTimeFormatter.ofPattern("EEE", Locale.US)
    private val dateMedium = DateTimeFormatter.ofPattern("d MMM", Locale.US)
    private val dateTime = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.US)

    fun startOfDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        startOfDay(epochMillis, zone) + 24L * 60 * 60 * 1000

    fun startOfToday(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfTomorrow(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfWeek(zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfWeek(zone: ZoneId = ZoneId.systemDefault()): Long =
        startOfWeek(zone) + 7L * 24 * 60 * 60 * 1000

    fun startOfDaysAgo(days: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDate.now(zone).minusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()

    fun dayIndexInWeek(epochMillis: Long, weekStartMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int? {
        val startDate = Instant.ofEpochMilli(weekStartMillis).atZone(zone).toLocalDate()
        val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val diff = ChronoUnit.DAYS.between(startDate, date).toInt()
        return diff.takeIf { it in 0..6 }
    }

    fun weekdayLabels(): List<String> = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun clockTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime().format(clock)

    fun shortDate(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().format(dateMedium)

    fun dateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).format(dateTime)

    fun dayLabel(epochMillis: Long, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            today.plusDays(1) -> "Tomorrow"
            else -> date.format(dateMedium)
        }
    }

    fun dueLabel(dueAt: Long?, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (dueAt == null) return "No due time"
        val date = Instant.ofEpochMilli(dueAt).atZone(zone)
        return "${dayLabel(dueAt, nowMillis, zone)}, ${date.format(clock)}"
    }

    fun localDateToday(zone: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDate.now(zone)

    fun atLocalTime(date: LocalDate, hour: Int, minute: Int = 0, zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    fun formatMl(ml: Double): String = if (ml % 1.0 == 0.0) ml.toInt().toString() else String.format(Locale.US, "%.0f", ml)
}

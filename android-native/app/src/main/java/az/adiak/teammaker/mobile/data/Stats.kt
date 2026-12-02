package az.adiak.teammaker.mobile.data

import az.adiak.teammaker.mobile.i18n.I18n
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Postgres timestamptz text -> Instant; tolerant of "Z" and "+00:00" suffixes. */
fun parseInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(raw).toInstant() }
        .recoverCatching { Instant.parse(raw) }
        .getOrNull()
}

fun ago(raw: String?, now: Instant = Instant.now()): String {
    val at = parseInstant(raw) ?: return ""
    val seconds = Duration.between(at, now).seconds.coerceAtLeast(0)
    return when {
        seconds < 60 -> I18n.t("just now")
        seconds < 3600 -> I18n.t("{n} min ago", "n" to (seconds / 60).toString())
        seconds < 86400 -> I18n.t("{n} h ago", "n" to (seconds / 3600).toString())
        else -> I18n.t("{n} d ago", "n" to (seconds / 86400).toString())
    }
}

/** Timestamp of a chat bubble: device-local HH:mm (web uses the same short form). */
fun clock(raw: String?, zone: ZoneId = ZoneId.systemDefault()): String {
    val at = parseInstant(raw) ?: return ""
    return at.atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
}

/** Human byte size for an attachment chip. */
fun sizeText(bytes: Int?): String {
    val n = bytes ?: return ""
    return when {
        n >= 1_048_576 -> String.format(Locale.US, "%.1f MB", n / 1_048_576.0)
        n >= 1024 -> "${n / 1024} KB"
        else -> "$n B"
    }
}

data class DayBar(val label: String, val value: Int)

data class HistoryPoint(val label: String, val total: Int)

/** Point events of the signed-in student, newest first (same rows Home/Profile show). */
fun Snapshot.myPointEvents(): List<PointEvent> = pointEvents.filter { it.userId == me.id }

/** Sum of points earned in the last [days] days. */
fun Snapshot.gainSince(days: Int = 7, now: Instant = Instant.now()): Int {
    val from = now.minus(Duration.ofDays(days.toLong()))
    return myPointEvents().sumOf { event ->
        val at = parseInstant(event.createdAt) ?: return@sumOf 0
        if (at.isAfter(from)) event.amount else 0
    }
}

/** One bar per day, oldest first, for the last [days] days. */
fun Snapshot.weekBars(days: Int = 7, zone: ZoneId = ZoneId.systemDefault()): List<DayBar> {
    val today = LocalDate.now(zone)
    val buckets = LinkedHashMap<LocalDate, Int>()
    for (i in (days - 1) downTo 0) buckets[today.minusDays(i.toLong())] = 0
    myPointEvents().forEach { event ->
        val at = parseInstant(event.createdAt) ?: return@forEach
        val day = at.atZone(zone).toLocalDate()
        if (buckets.containsKey(day)) buckets[day] = buckets.getValue(day) + event.amount
    }
    return buckets.map { (day, value) ->
        DayBar(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("az")), value)
    }
}

/** Running total after each event, oldest first, capped to the last [limit] events. */
fun Snapshot.runningTotal(limit: Int = 40): List<HistoryPoint> {
    val events = myPointEvents().sortedBy { it.id }.takeLast(limit)
    if (events.isEmpty()) return emptyList()
    var total = me.points - events.sumOf { it.amount }
    return events.map { event ->
        total += event.amount
        HistoryPoint(ago(event.createdAt), total)
    }
}

package be.marche.travaux.core

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// The app is in French whatever the language of the phone.
private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
private val dayWithYearFormat = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)
private val dayMonthFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private val dayMonthYearFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
private val dateTimeFormat = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH:mm", Locale.FRENCH)

/** "mercredi 15 avril" */
fun LocalDate.formatDay(): String = format(dayFormat)

/** "mercredi 15 avril 2026" */
fun LocalDate.formatDayWithYear(): String = format(dayWithYearFormat)

/** "15 avril 2026" */
fun LocalDate.formatDate(): String = format(dayMonthYearFormat)

fun LocalDate.startOfWeek(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** "13 – 19 avril 2026" or "30 mars – 5 avril 2026", from the Monday. */
fun LocalDate.formatWeek(): String {
    val sunday = plusDays(6)
    val start = when {
        year != sunday.year -> format(dayMonthYearFormat)
        month != sunday.month -> format(dayMonthFormat)
        else -> dayOfMonth.toString()
    }
    return "$start – ${sunday.format(dayMonthYearFormat)}"
}

/** "45 min", "2 h" or "2 h 05" */
fun formatDuration(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> "$rest min"
        rest == 0 -> "$hours h"
        else -> "$hours h ${rest.toString().padStart(2, '0')}"
    }
}

/** "10 mars 2026 à 10:30", at the time of [zone]. */
fun OffsetDateTime.formatDateTime(zone: ZoneId = ZoneId.systemDefault()): String =
    atZoneSameInstant(zone).format(dateTimeFormat)

/** "820 o", "471 Ko" or "1,2 Mo", in units of 1024 as the server counts its 7 MB. */
fun formatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes o"
    bytes < 1024 * 1024 -> "${(bytes + 512) / 1024} Ko"
    else -> String.format(Locale.FRENCH, "%.1f Mo", bytes / (1024.0 * 1024.0))
}

private val diacritics = Regex("\\p{Mn}+")

/** Key to search names whatever the case and the accents. */
fun String.searchKey(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(diacritics, "").lowercase(Locale.FRENCH)

package app.ticked.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val short = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val shortYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
private val long = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

/** "Dec 18", with the year only when it is not this year. Unreadable dates come back as written. */
fun shortDate(iso: String): String = try {
    val d = LocalDate.parse(iso)
    d.format(if (d.year == LocalDate.now().year) short else shortYear)
} catch (e: Exception) {
    iso
}

fun longDate(iso: String): String = try { LocalDate.parse(iso).format(long) } catch (e: Exception) { iso }

fun isoDay(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toString()

/** "4 min", "1 h 12 min", "2 days". Null under a minute. */
fun duration(ms: Long): String? {
    val min = ms / 60_000
    return when {
        min < 1 -> null
        min < 60 -> "$min min"
        min < 60 * 24 -> "${min / 60} h" + if (min % 60 > 0) " ${min % 60} min" else ""
        else -> (min / (60 * 24)).let { "$it ${if (it == 1L) "day" else "days"}" }
    }
}

package app.aaru.feature.title

import android.text.format.DateFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A date alone is midnight UTC of that date, so it is read in UTC. */
private fun OffsetDateTime.on(zone: ZoneId, timeKnown: Boolean) =
    atZoneSameInstant(if (timeKnown) zone else ZoneOffset.UTC)

/** "Dec 19", in the reader's order. */
internal fun shortDay(at: OffsetDateTime, zone: ZoneId, locale: Locale, timeKnown: Boolean = true): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
        .format(at.on(zone, timeKnown))

/** "Dec 19, 2026", and the time when [timeKnown] and [withTime]. */
internal fun day(
    at: OffsetDateTime,
    zone: ZoneId,
    locale: Locale,
    timeKnown: Boolean = true,
    withTime: Boolean = false
): String {
    val style = if (timeKnown && withTime) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    } else {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
    return style.withLocale(locale).format(at.on(zone, timeKnown))
}

package app.aaru.widgets

import android.content.Context
import android.text.format.DateFormat
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.design.R as DesignR
import app.aaru.rules.AirDay
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.Temporal
import java.util.Locale

// The app's own words, read without its composition: a widget has another.

/** "S1 · E2". */
internal fun Context.code(episode: EpisodeRef): String =
    getString(DesignR.string.episode_code, episode.season, episode.number)

/** "6 left". */
internal fun Context.left(count: Int): String = resources.getQuantityString(DesignR.plurals.left, count, count)

/** "45m", "5h", "5h 40m". */
internal fun Context.duration(minutes: Int): String {
    val hours = minutes / HOUR
    val rest = minutes % HOUR
    return when {
        hours == 0 -> getString(DesignR.string.duration_minutes, rest)
        rest == 0 -> getString(DesignR.string.duration_hours, hours)
        else -> getString(DesignR.string.duration_hours_minutes, hours, rest)
    }
}

private const val HOUR = 60

/** Both with a dot between, or the one there is. */
internal fun Context.parts(first: String, second: String?): String =
    if (second == null) first else getString(R.string.widget_parts, first, second)

private val Context.locale: Locale get() = resources.configuration.locales[0]

internal fun Context.number(count: Int): String = NumberFormat.getIntegerInstance(locale).format(count)

/** [parts] is a skeleton, as for the app's own `dayWords`. */
internal fun Context.dayWords(day: Temporal, parts: String): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale).format(day)

/** "9:00 PM". */
private fun Context.clock(at: OffsetDateTime, zone: ZoneId): String = DateTimeFormatter
    .ofLocalizedTime(FormatStyle.SHORT)
    .withLocale(locale)
    .format(at.atZoneSameInstant(zone))

/** "Thursday", or "Thursday 9:00 PM" when the time is known. */
internal fun Context.whenWords(day: AirDay, airing: CalendarEntry, zone: ZoneId): String {
    val words = when (day) {
        AirDay.Today -> getString(R.string.widget_today)
        AirDay.Tomorrow -> getString(DesignR.string.airs_tomorrow)
        is AirDay.Weekday -> day.day.getDisplayName(TextStyle.FULL, locale)
        is AirDay.On -> dayWords(day.date, if (day.near) "MMMd" else "yMMMd")
    }
    return if (airing.airTimeKnown) getString(R.string.widget_day_time, words, clock(airing.airsAt, zone)) else words
}

/** "HBO · 9:00 PM", or the one that is known. */
internal fun Context.whereAndWhen(airing: CalendarEntry, zone: ZoneId): String? {
    val time = if (airing.airTimeKnown) clock(airing.airsAt, zone) else null
    val network = airing.title.network ?: return time
    return parts(network, time)
}

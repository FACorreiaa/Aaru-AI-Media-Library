package app.aaru.design

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.rules.AiringTime
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.Temporal

/** "45m", "5h", "5h 40m". */
@Composable
@ReadOnlyComposable
public fun durationWords(minutes: Int): String {
    val hours = minutes / HOUR
    val rest = minutes % HOUR
    return when {
        hours == 0 -> stringResource(R.string.duration_minutes, rest)
        rest == 0 -> stringResource(R.string.duration_hours, hours)
        else -> stringResource(R.string.duration_hours_minutes, hours, rest)
    }
}

private const val HOUR = 60

/** "In 3 hours", "Today · New", "Tomorrow". */
@Composable
@ReadOnlyComposable
public fun airingWords(time: AiringTime): String = when (time) {
    is AiringTime.Minutes -> stringResource(R.string.airs_minutes, time.count)
    is AiringTime.Hours -> pluralStringResource(R.plurals.airs_hours, time.count, time.count)
    AiringTime.Today -> stringResource(R.string.airs_today)
    AiringTime.Tomorrow -> stringResource(R.string.airs_tomorrow)
    is AiringTime.Days -> pluralStringResource(R.plurals.airs_days, time.count, time.count)
}

/** "9:00 PM", where the user is. */
@Composable
@ReadOnlyComposable
public fun clockWords(at: OffsetDateTime, zone: ZoneId): String = DateTimeFormatter
    .ofLocalizedTime(FormatStyle.SHORT)
    .withLocale(LocalLocale.current.platformLocale)
    .format(at.atZoneSameInstant(zone))

/** "9:00 PM", for a time that is the same wherever it is read. */
@Composable
@ReadOnlyComposable
public fun clockWords(time: LocalTime): String = DateTimeFormatter
    .ofLocalizedTime(FormatStyle.SHORT)
    .withLocale(LocalLocale.current.platformLocale)
    .format(time)

/** [day] as the reader's language orders its parts. [parts] is a skeleton: "EEEdMMM" is "Thu, Dec 24". */
@Composable
@ReadOnlyComposable
public fun dayWords(day: Temporal, parts: String): String {
    val locale = LocalLocale.current.platformLocale
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale).format(day)
}

/** "Just now", "5 minutes ago", "Yesterday", and the date after a week. */
@Composable
@ReadOnlyComposable
public fun agoWords(at: Instant, now: Instant): String = if (Duration.between(at, now) < Duration.ofMinutes(1)) {
    stringResource(R.string.just_now)
} else {
    DateUtils.getRelativeTimeSpanString(at.toEpochMilli(), now.toEpochMilli(), DateUtils.MINUTE_IN_MILLIS).toString()
}

/** "6 left". */
@Composable
@ReadOnlyComposable
public fun leftWords(count: Int): String = pluralStringResource(R.plurals.left, count, count)

package app.aaru.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.design.BETWEEN
import app.aaru.design.dayWords
import app.aaru.design.durationWords
import app.aaru.design.episodeCode
import app.aaru.rules.CalendarView
import app.aaru.rules.MissedShow
import app.aaru.rules.episode
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
@ReadOnlyComposable
internal fun viewWords(view: CalendarView): String = stringResource(
    when (view) {
        CalendarView.Week -> R.string.calendar_week
        CalendarView.Month -> R.string.calendar_month
        CalendarView.Missed -> R.string.calendar_missed
    }
)

@Composable
@ReadOnlyComposable
internal fun countWords(count: Int): String = if (count == 0) {
    stringResource(R.string.calendar_no_episodes)
} else {
    pluralStringResource(R.plurals.calendar_count, count, count)
}

/** A day of the strip or the grid in full: "Thursday, December 24, 2026, Today, 2 episodes". */
@Composable
@ReadOnlyComposable
internal fun dayInFull(day: LocalDate, isToday: Boolean, count: Int): String = listOfNotNull(
    dayWords(day, "EEEEdMMMMyyyy"),
    if (isToday) stringResource(R.string.calendar_today) else null,
    countWords(count)
).joinToString()

/** "Thu, Dec 24", and that it is today. */
@Composable
@ReadOnlyComposable
internal fun dayHeading(day: LocalDate, isToday: Boolean): String = listOfNotNull(
    dayWords(day, "EEEdMMM"),
    if (isToday) stringResource(R.string.calendar_today) else null
).joinToString(BETWEEN)

@Composable
@ReadOnlyComposable
internal fun weekdayWords(day: LocalDate): String =
    day.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, LocalLocale.current.platformLocale)

/** "S2 · E5 · Goodbye, Mrs. Selvig". */
@Composable
@ReadOnlyComposable
internal fun episodeWords(entry: CalendarEntry): String =
    listOfNotNull(episodeCode(entry.episode), entry.episodeName).joinToString(BETWEEN)

/** "3 episodes · 2h 15m", the length only while every one of them is known. */
@Composable
@ReadOnlyComposable
internal fun missedWords(show: MissedShow): String = listOfNotNull(
    countWords(show.episodes.size),
    show.minutes?.let { durationWords(it) }
).joinToString(BETWEEN)

/** "Dec 24". */
@Composable
@ReadOnlyComposable
internal fun shortDay(day: LocalDate): String = dayWords(day, "dMMM")

package app.aaru.feature.home

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.UnfinishedEntry
import app.aaru.design.BETWEEN
import app.aaru.design.clockWords
import app.aaru.design.durationWords
import app.aaru.design.episodeCode
import app.aaru.design.leftWords
import app.aaru.rules.Daypart
import app.aaru.rules.Pick
import app.aaru.rules.Release
import app.aaru.rules.badge
import app.aaru.rules.weeks
import app.aaru.shelf.badgeWords
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

internal fun List<String?>.line(): String = filterNotNull().joinToString(BETWEEN)

/** "Thursday evening · 3 in progress · 2 airing today". A phone's lists say what is in progress themselves. */
@Composable
@ReadOnlyComposable
internal fun fieldWords(now: ZonedDateTime, rows: HomeContent.Rows, countsInProgress: Boolean): String {
    val weekday = now.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, LocalLocale.current.platformLocale)
    val heading = when (Daypart.of(now.hour)) {
        Daypart.Morning -> stringResource(R.string.field_morning, weekday)
        Daypart.Day -> weekday
        Daypart.Evening -> stringResource(R.string.field_evening, weekday)
        Daypart.Night -> stringResource(R.string.field_night, weekday)
    }
    val inProgress = rows.counts?.inProgress?.takeIf { countsInProgress } ?: 0
    val airing = rows.airingToday
    return listOf(
        heading,
        if (inProgress > 0) pluralStringResource(R.plurals.field_in_progress, inProgress, inProgress) else null,
        if (airing > 0) pluralStringResource(R.plurals.field_airing, airing, airing) else null
    ).line()
}

/** "S4 · E3 · Hello". Empty for a book or a film. */
@Composable
@ReadOnlyComposable
internal fun episodeWords(pick: Pick): String = listOf(pick.episode?.let { episodeCode(it) }, pick.episodeName).line()

@Composable
@ReadOnlyComposable
internal fun episodeWords(card: ContinueEntry): String = listOf(episodeCode(card.next), card.nextName).line()

/** Why it is here: "47m · 3 left · Season finale", "Airs 9:00 PM · 44m · Premiere", or the server's words. */
@Composable
@ReadOnlyComposable
internal fun reasonWords(pick: Pick, now: ZonedDateTime): String = when (pick) {
    is Pick.Ranked -> pick.pick.reason

    is Pick.Continuing -> listOf(
        length(pick.next.nextRuntimeMinutes),
        if (pick.next.remainingCount > 1) leftWords(pick.next.remainingCount) else stringResource(R.string.last_aired),
        if (pick.next.isFinale) stringResource(R.string.season_finale) else null
    ).line()

    is Pick.Airing -> listOf(
        if (pick.entry.airTimeKnown) {
            stringResource(R.string.airs_at, clockWords(pick.entry.airsAt, now.zone))
        } else {
            stringResource(R.string.airs_at_some_time_today)
        },
        length(pick.entry.runtimeMinutes),
        pick.entry.badge?.let { badgeWords(it) }
    ).line()
}

/** Null when it is not known. */
@Composable
@ReadOnlyComposable
internal fun length(minutes: Int?): String? = minutes?.takeIf { it > 0 }?.let { durationWords(it) }

/** "3 left · 2h 20m". */
@Composable
@ReadOnlyComposable
internal fun remainsWords(card: ContinueEntry): String =
    listOf(leftWords(card.remainingCount), length(card.remainingMinutes)).line()

/** "Dropped", "Paused 6 weeks". */
@Composable
@ReadOnlyComposable
internal fun whyWords(entry: UnfinishedEntry, now: ZonedDateTime): String? = when (entry.reason) {
    UnfinishedEntry.Reason.dropped -> stringResource(app.aaru.design.R.string.status_dropped)

    UnfinishedEntry.Reason.stalled -> entry.weeks(now.toOffsetDateTime()).let {
        pluralStringResource(R.plurals.paused, it, it)
    }

    UnfinishedEntry.Reason.unknown -> null
}

/** "Out now", "In 3 days", "Nov 14", "Nov 2027". */
@Composable
@ReadOnlyComposable
internal fun releaseWords(release: Release): String = when (release) {
    Release.Out -> stringResource(R.string.release_out)
    Release.Today -> stringResource(R.string.release_today)
    Release.Tomorrow -> stringResource(app.aaru.design.R.string.airs_tomorrow)
    is Release.InDays -> pluralStringResource(app.aaru.design.R.plurals.airs_days, release.count, release.count)
    is Release.On -> dateWords(release.date, if (release.thisYear) "MMMd" else "MMMy")
}

/** [date] with the [parts] of it to show, in the order the reader's language has them. */
@Composable
@ReadOnlyComposable
internal fun dateWords(date: LocalDate, parts: String): String {
    val locale = LocalLocale.current.platformLocale
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale).format(date)
}

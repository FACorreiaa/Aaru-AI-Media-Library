package app.aaru.feature.library

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.WatchingItem
import app.aaru.design.BETWEEN
import app.aaru.design.R as Design
import app.aaru.design.episodeCode
import app.aaru.rules.AiringTime
import app.aaru.rules.NowItem
import app.aaru.rules.Position
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * What the group page says under a title's progress, a line each and empty ones left out: "Apple TV+ ·
 * Returning series", "Next S1 · E4 · Who Is Alive", "6 left · 5h", "Airs S2 · E1 · Tomorrow · 9:00 PM".
 * The server's facts are about the first watch, so a rewatch leaves out what is left of it.
 */
@Composable
@ReadOnlyComposable
internal fun factLines(item: NowItem, facts: WatchingItem?, now: ZonedDateTime): List<String> {
    val title = item.entry.title
    if (title.byline != null && item.next == null && facts == null) return listOfNotNull(title.byline)
    val first = item.run == null
    val channel = listOfNotNull(title.network, facts?.showStatus?.label?.let { stringResource(it) })
    val next = item.next?.let {
        listOfNotNull(stringResource(R.string.now_next, episodeCode(it)), facts?.nextName?.takeIf { first })
    }
    val aired = item.position as? Position.Episodes
    val caughtUp = first && item.next == null && aired != null
    return listOfNotNull(
        channel.joinToString(BETWEEN).ifEmpty { null },
        next?.joinToString(BETWEEN),
        facts?.takeIf { first }?.let { leftWords(it) },
        facts?.let { airsWords(it, now) },
        if (caughtUp) stringResource(R.string.now_caught_up) else null
    )
}

@Composable
@ReadOnlyComposable
private fun leftWords(facts: WatchingItem): String? {
    val count = facts.remainingCount?.takeIf { it > 0 } ?: return null
    val minutes = facts.remainingMinutes ?: 0
    return listOfNotNull(
        pluralStringResource(R.plurals.now_left, count, count),
        if (minutes > 0) duration(minutes) else null
    ).joinToString(BETWEEN)
}

/** "45m", "5h", "5h 40m". */
@Composable
@ReadOnlyComposable
private fun duration(minutes: Int): String {
    val hours = minutes / HOUR
    val rest = minutes % HOUR
    return when {
        hours == 0 -> stringResource(R.string.duration_minutes, rest)
        rest == 0 -> stringResource(R.string.duration_hours, hours)
        else -> stringResource(R.string.duration_hours_minutes, hours, rest)
    }
}

private const val HOUR = 60

@Composable
@ReadOnlyComposable
private fun airsWords(facts: WatchingItem, now: ZonedDateTime): String? {
    val airing = facts.nextAiring ?: return null
    val at = if (airing.airTimeKnown) {
        DateTimeFormatter
            .ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(LocalLocale.current.platformLocale)
            .format(airing.airsAt.atZoneSameInstant(now.zone))
    } else {
        null
    }
    return listOfNotNull(
        stringResource(R.string.now_airs, episodeCode(EpisodeRef(airing.season, airing.number))),
        words(AiringTime.of(airing.airsAt, airing.airTimeKnown, now)),
        at
    ).joinToString(BETWEEN)
}

@Composable
@ReadOnlyComposable
private fun words(time: AiringTime): String = when (time) {
    is AiringTime.Minutes -> stringResource(R.string.airs_minutes, time.count)
    is AiringTime.Hours -> pluralStringResource(R.plurals.airs_hours, time.count, time.count)
    AiringTime.Today -> stringResource(R.string.airs_today)
    AiringTime.Tomorrow -> stringResource(R.string.airs_tomorrow)
    is AiringTime.Days -> pluralStringResource(R.plurals.airs_days, time.count, time.count)
}

/** Null for a status added later. */
@get:StringRes
private val WatchingItem.ShowStatus.label: Int?
    get() = when (this) {
        WatchingItem.ShowStatus.upcoming -> Design.string.show_upcoming
        WatchingItem.ShowStatus.returning -> Design.string.show_returning
        WatchingItem.ShowStatus.ended -> Design.string.show_ended
        WatchingItem.ShowStatus.canceled -> Design.string.show_canceled
        WatchingItem.ShowStatus.unknown -> null
    }

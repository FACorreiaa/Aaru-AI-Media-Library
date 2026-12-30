package app.aaru.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import app.aaru.design.episodeCode
import app.aaru.rules.AirDay
import app.aaru.rules.WatchingLine
import app.aaru.rules.WatchingRow
import app.aaru.shelf.R as Shelf
import app.aaru.shelf.progressWords
import java.time.format.TextStyle

/** "S4 · E1 · The Arrival", "S2 · E3 airs Tuesday", "Caught up", "Rewatching · 3 of 9 episodes". */
@Composable
@ReadOnlyComposable
internal fun lineWords(row: WatchingRow): String = when (val line = row.line) {
    is WatchingLine.Next -> listOf(episodeCode(line.episode), line.name).line()
    is WatchingLine.Airs -> airsWords(episodeCode(line.episode), line.day)
    WatchingLine.CaughtUp -> stringResource(Shelf.string.now_caught_up)
    WatchingLine.Progress -> progressWords(row.item)
}

@Composable
@ReadOnlyComposable
private fun airsWords(code: String, day: AirDay): String = when (day) {
    AirDay.Today -> stringResource(R.string.watching_airs_today, code)

    AirDay.Tomorrow -> stringResource(R.string.watching_airs_tomorrow, code)

    is AirDay.Weekday -> {
        val weekday = day.day.getDisplayName(TextStyle.FULL, LocalLocale.current.platformLocale)
        stringResource(R.string.watching_airs, code, weekday)
    }

    is AirDay.On -> stringResource(R.string.watching_airs, code, dateWords(day.date, if (day.near) "MMMd" else "yMMMd"))
}

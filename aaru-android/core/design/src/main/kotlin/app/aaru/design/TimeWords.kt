package app.aaru.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.rules.AiringTime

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

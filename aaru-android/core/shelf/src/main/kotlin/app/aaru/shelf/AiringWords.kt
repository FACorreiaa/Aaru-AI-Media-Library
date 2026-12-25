package app.aaru.shelf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.design.BETWEEN
import app.aaru.design.clockWords
import app.aaru.design.dayWords
import app.aaru.design.durationWords
import app.aaru.rules.AiringBadge
import app.aaru.rules.day
import app.aaru.rules.hasAired
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
@ReadOnlyComposable
public fun badgeWords(badge: AiringBadge): String = stringResource(
    when (badge) {
        AiringBadge.Premiere -> R.string.airing_premiere
        AiringBadge.NewSeason -> R.string.airing_new_season
        AiringBadge.Finale -> R.string.airing_finale
    }
)

/** "HBO · 9:00 PM", either alone, or null. A date alone has no time to show. */
@Composable
@ReadOnlyComposable
public fun whereWords(entry: CalendarEntry, zone: ZoneId): String? {
    val at = if (entry.airTimeKnown) clockWords(entry.airsAt, zone) else null
    return listOfNotNull(entry.title.network, at).ifEmpty { null }?.joinToString(BETWEEN)
}

/** "Airs Thursday, December 24, 9:00 PM on Netflix · 50m". */
@Composable
@ReadOnlyComposable
internal fun whenWords(entry: CalendarEntry, now: ZonedDateTime): String {
    val day = dayWords(entry.day(now.zone), "EEEEdMMMM")
    val at = if (entry.airTimeKnown) {
        stringResource(R.string.airing_day_and_time, day, clockWords(entry.airsAt, now.zone))
    } else {
        day
    }
    val airs = if (entry.hasAired(now.toInstant())) at else stringResource(R.string.airing_to_come, at)
    val where = entry.title.network?.let { stringResource(R.string.airing_on_channel, airs, it) } ?: airs
    val length = entry.runtimeMinutes?.takeIf { it > 0 }?.let { durationWords(it) }
    return listOfNotNull(where, length).joinToString(BETWEEN)
}

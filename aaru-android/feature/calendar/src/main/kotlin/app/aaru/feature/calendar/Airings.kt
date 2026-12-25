package app.aaru.feature.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.card
import app.aaru.design.clockWords
import app.aaru.design.dayWords
import app.aaru.design.episodeCode
import app.aaru.rules.MediaKind
import app.aaru.rules.badge
import app.aaru.rules.byChannel
import app.aaru.rules.canMark
import app.aaru.rules.day
import app.aaru.rules.episode
import app.aaru.rules.key
import app.aaru.rules.kind
import app.aaru.shelf.AiringBadgeChip
import app.aaru.shelf.R as Shelf
import app.aaru.shelf.whereWords
import app.aaru.shelf.writing

@Composable
private fun Modifier.opens(entry: CalendarEntry, on: CalendarCallbacks): Modifier =
    clickable(onClickLabel = stringResource(Shelf.string.airing_open)) { on.onAiring(entry) }

/** The round tick. What has not aired has none to take. */
@Composable
internal fun MarkButton(entry: CalendarEntry, state: CalendarState, on: CalendarCallbacks) {
    val can = entry.canMark(state.now.toInstant())
    val words = stringResource(if (entry.watched) Shelf.string.airing_watched else R.string.calendar_not_watched)
    IconToggleButton(
        entry.watched,
        { on.onMark(entry, it) },
        enabled = can && entry.writing !in state.pending
    ) {
        Icon(
            painterResource(if (entry.watched) Design.drawable.ic_check_circle else Design.drawable.ic_circle),
            entry.title.title + BETWEEN + episodeCode(entry.episode),
            Modifier.semantics { stateDescription = words },
            tint = when {
                !can -> AaruTheme.colors.lineStrong
                entry.watched -> AaruTheme.colors.accent
                else -> AaruTheme.colors.muted
            }
        )
    }
}

/** An episode under its show's art, for a day of the week. Dimmed once it is watched. */
@Composable
internal fun AiringCard(
    entry: CalendarEntry,
    state: CalendarState,
    on: CalendarCallbacks,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .card()
            .opens(entry, on)
    ) {
        Box {
            // The still would give away what happens.
            Backdrop(
                entry.title.backdropUrl ?: entry.title.posterUrl,
                Modifier.alpha(if (entry.watched) AaruAlpha.half else 1f)
            )
            entry.badge?.let { AiringBadgeChip(it, Modifier.padding(AaruSpace.small)) }
        }
        Row(
            Modifier.padding(start = AaruSpace.medium, top = AaruSpace.small, bottom = AaruSpace.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Name(entry.title.title)
                Muted(episodeWords(entry), small = true)
                whereWords(entry, state.now.zone)?.let { Muted(it, small = true) }
            }
            MarkButton(entry, state, on)
        }
    }
}

/** An episode beside its show's poster, for a list. [showsDay] where no heading says it. */
@Composable
internal fun AiringRow(
    entry: CalendarEntry,
    state: CalendarState,
    on: CalendarCallbacks,
    modifier: Modifier = Modifier,
    showsDay: Boolean = false
) {
    val zone = state.now.zone
    Row(
        modifier
            .fillMaxWidth()
            .opens(entry, on)
            .padding(start = AaruSpace.large, end = AaruSpace.small, top = AaruSpace.small, bottom = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Poster(entry.title.posterUrl, entry.title.kind ?: MediaKind.Show, Modifier.width(44.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Name(entry.title.title)
            Muted(episodeWords(entry), small = true)
            // By channel, the heading says where.
            val at = if (showsDay) dayAndTime(entry, state) else whereWords(entry, zone)
            at?.let { Muted(it, small = true) }
            entry.badge?.let { AiringBadgeChip(it) }
        }
        MarkButton(entry, state, on)
    }
}

@Composable
private fun dayAndTime(entry: CalendarEntry, state: CalendarState): String = listOfNotNull(
    dayWords(entry.day(state.now.zone), "EEEdMMM"),
    if (entry.airTimeKnown) clockWords(entry.airsAt, state.now.zone) else null
).joinToString(BETWEEN)

@Composable
internal fun Name(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

/** A heading for each channel, the busiest first, and what airs there (CAL-005). */
internal fun LazyListScope.channels(entries: List<CalendarEntry>, state: CalendarState, on: CalendarCallbacks) {
    entries.byChannel().forEach { channel ->
        stickyHeader("channel ${channel.name}", contentType = "heading") {
            Heading(
                (channel.name ?: stringResource(R.string.calendar_other_channel)) +
                    BETWEEN + countWords(channel.entries.size)
            )
        }
        items(channel.entries, { it.key.toString() }, { "airing" }) { AiringRow(it, state, on, showsDay = true) }
    }
}

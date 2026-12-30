package app.aaru.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.TitleSummary
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.ArtChip
import app.aaru.design.BETWEEN
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.airingWords
import app.aaru.design.episodeCode
import app.aaru.rules.AiringTime
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.badge
import app.aaru.rules.episode
import app.aaru.rules.kind
import app.aaru.shelf.NowCard
import app.aaru.shelf.R as Shelf
import app.aaru.shelf.TitleTaps
import app.aaru.shelf.badgeWords
import app.aaru.shelf.whereWords
import java.time.ZonedDateTime
import java.util.UUID

/** The next episode of each show in progress, as cards: a phone lists them instead. */
internal fun LazyListScope.continueRow(rows: HomeContent.Rows, state: HomeState, sizes: CardSizes, on: HomeCallbacks) {
    val open = on.to.onOpen
    row("continue", rows.watching.first) { cards ->
        HomeRow(
            stringResource(R.string.row_continue),
            cards,
            { it.libraryItemId.toString() },
            more = if (rows.watching.hasMore) stringResource(R.string.home_all, rows.watching.all) else null,
            onMore = { on.to.onGroup(NowGroup.Watching, null, false) }
        ) { card ->
            ContinueCard(card, card.libraryItemId in state.pending, open, {
                on.marks.onTick(card)
            }, Modifier.width(sizes.wide))
        }
    }
}

/** What is being read and listened to, and what airs next, each only when there is some. */
internal fun LazyListScope.shelfRows(rows: HomeContent.Rows, state: HomeState, sizes: CardSizes, on: HomeCallbacks) {
    val open = on.to.onOpen
    row("reading", rows.reading.first) { items ->
        HomeRow(
            stringResource(R.string.row_reading),
            items,
            { it.entry.id.toString() },
            more = if (rows.reading.hasMore) stringResource(R.string.home_all, rows.reading.all) else null,
            onMore = { on.to.onGroup(NowGroup.Reading, null, false) }
        ) { item ->
            NowCard(
                item,
                item.entry.id in state.pending,
                TitleTaps({ open(it.id) }),
                { on.onStep(item, it) },
                Modifier.width(sizes.wide)
            )
        }
    }
    row("listening", rows.listening.first) { items ->
        HomeRow(
            stringResource(R.string.row_listening),
            items,
            { it.entry.id.toString() },
            more = if (rows.listening.hasMore) stringResource(R.string.home_all, rows.listening.all) else null,
            onMore = { on.to.onGroup(NowGroup.Listening, null, false) }
        ) { (entry) ->
            PosterCard(entry.title, sizes.poster, entry.title.year?.toString(), entry.title.byline) { open(entry.id) }
        }
    }
    row("airing", rows.airing) { airings ->
        HomeRow(
            stringResource(R.string.row_airing),
            airings,
            { "${it.libraryItemId} ${it.season} ${it.number}" },
            more = stringResource(R.string.home_calendar),
            onMore = on.to.beyond.onCalendar
        ) { AiringCard(it, state.now, on.airing.onOpen, Modifier.width(sizes.banner)) }
    }
}

/** What was never started, and what was left. */
internal fun LazyListScope.laterRows(rows: HomeContent.Rows, state: HomeState, sizes: CardSizes, open: (UUID) -> Unit) {
    row("start", rows.start) { titles ->
        HomeRow(stringResource(R.string.row_start), titles, { it.libraryItemId.toString() }) {
            PosterCard(it.title, sizes.poster, length(it.runtimeMinutes), line = null) { open(it.libraryItemId) }
        }
    }
    row("unfinished", rows.unfinished) { titles ->
        HomeRow(stringResource(R.string.row_unfinished), titles, { it.libraryItemId.toString() }) { entry ->
            PosterCard(
                entry.title,
                sizes.poster,
                whyWords(entry, state.now),
                entry.next?.let { stringResource(R.string.resume_at, episodeCode(it)) }
            ) { open(entry.libraryItemId) }
        }
    }
}

private fun <T> LazyListScope.row(key: String, items: List<T>, row: @Composable (List<T>) -> Unit) {
    if (items.isNotEmpty()) item(key) { row(items) }
}

/** The next aired episode of a show in progress. The check marks it, and the card moves on. */
@Composable
private fun ContinueCard(
    card: ContinueEntry,
    pending: Boolean,
    onOpen: (UUID) -> Unit,
    onTick: () -> Unit,
    modifier: Modifier
) {
    Column(modifier) {
        Column(
            Modifier
                .clip(MaterialTheme.shapes.large)
                .opens { onOpen(card.libraryItemId) }
        ) {
            Box {
                Backdrop(card.title.backdropUrl ?: card.title.posterUrl, Modifier.clip(MaterialTheme.shapes.large))
                Row(Modifier.align(Alignment.BottomStart)) {
                    length(card.nextRuntimeMinutes)?.let { ArtChip(it) }
                    if (card.isFinale) ArtChip(stringResource(Shelf.string.airing_finale), strong = true)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .opens { onOpen(card.libraryItemId) }
                    .padding(vertical = AaruSpace.small),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                CardName(card.title.title)
                Muted(episodeWords(card), small = true)
                Muted(remainsWords(card), small = true)
            }
            IconButton(onTick, enabled = !pending) {
                Icon(
                    painterResource(Design.drawable.ic_check_circle),
                    stringResource(R.string.tonight_mark_of, card.title.title, episodeCode(card.next)),
                    tint = if (pending) AaruTheme.colors.muted else AaruTheme.colors.accent
                )
            }
        }
    }
}

/** An episode of the user's shows still to air. It opens up close, as the calendar's do. */
@Composable
private fun AiringCard(entry: CalendarEntry, now: ZonedDateTime, onOpen: (CalendarEntry) -> Unit, modifier: Modifier) {
    val time = AiringTime.of(entry.airsAt, entry.airTimeKnown, now)
    val soon = time is AiringTime.Minutes || time is AiringTime.Hours || time == AiringTime.Today
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(Shelf.string.airing_open)) { onOpen(entry) },
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        Box {
            Backdrop(
                entry.title.backdropUrl ?: entry.title.posterUrl,
                Modifier
                    .aspectRatio(BANNER)
                    .clip(MaterialTheme.shapes.medium)
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ArtChip(airingWords(time), strong = soon)
                entry.badge?.let { ArtChip(badgeWords(it)) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CardName(entry.title.title)
            Muted(listOfNotNull(episodeCode(entry.episode), entry.episodeName).joinToString(BETWEEN), small = true)
            whereWords(entry, now.zone)?.let { Muted(it, small = true) }
        }
    }
}

/** A title by its poster, with a word or two on it and under its name. */
@Composable
private fun PosterCard(title: TitleSummary, width: Dp, chip: String?, line: String?, onOpen: () -> Unit) {
    val kind = title.kind ?: MediaKind.Film
    Column(
        Modifier
            .width(width)
            .clip(MaterialTheme.shapes.medium)
            .opens(onOpen),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        Box(contentAlignment = Alignment.BottomStart) {
            Poster(title.posterUrl, kind, Modifier.fillMaxWidth())
            chip?.let { ArtChip(it) }
        }
        CardName(title.title, Modifier.padding(top = 2.dp))
        line?.let { Muted(it, small = true) }
    }
}

@Composable
internal fun Modifier.opens(onOpen: () -> Unit): Modifier =
    clickable(onClickLabel = stringResource(R.string.home_open), onClick = onOpen)

private const val BANNER = 8f / 3f

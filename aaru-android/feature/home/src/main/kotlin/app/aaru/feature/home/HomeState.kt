package app.aaru.feature.home

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.StartEntry
import app.aaru.api.generated.models.Stats
import app.aaru.api.generated.models.UnfinishedEntry
import app.aaru.api.generated.models.UpNext
import app.aaru.data.CallResult
import app.aaru.data.home.HomeParts
import app.aaru.rules.LibraryIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem
import app.aaru.rules.Release
import app.aaru.rules.TonightPicks
import app.aaru.rules.WatchingList
import app.aaru.rules.airingToday
import app.aaru.rules.discoverForHome
import app.aaru.rules.isFor
import app.aaru.rules.key
import app.aaru.rules.kind
import app.aaru.rules.nowTitles
import app.aaru.rules.total
import app.aaru.rules.upcoming
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

internal sealed interface HomeContent {
    data object Loading : HomeContent

    /** There is nothing from before to show either. */
    data class Failed(val why: CallResult.Failure) : HomeContent

    /**
     * Everything Home can show, for a phone's window and for a wide one: the screen knows which it is.
     *
     * @property lists what a phone opens on instead of [tonight] and [watching].
     */
    data class Rows(
        val lists: WatchingList = WatchingList(),
        val tonight: TonightPicks? = null,
        val watching: MoreOf<ContinueEntry> = MoreOf(),
        val reading: MoreOf<NowItem> = MoreOf(),
        val listening: MoreOf<NowItem> = MoreOf(),
        val airing: List<CalendarEntry> = emptyList(),
        val start: List<StartEntry> = emptyList(),
        val unfinished: List<UnfinishedEntry> = emptyList(),
        val airingToday: Int = 0,
        val counts: LibraryCounts? = null,
        val week: Stats? = null,
        val sides: Sides = Sides(),
        val discover: List<DiscoverShelf> = emptyList()
    ) : HomeContent {
        /** Nothing in the library yet, which is not the same as nothing to go on with. */
        val isBlank: Boolean get() = counts?.total == 0

        /** None of the user's own rows holds anything. */
        val isEmpty: Boolean
            get() = tonight == null &&
                listOf(watching.first, reading.first, listening.first, airing, start, unfinished).all { it.isEmpty() }

        /** Nothing for a phone to list: it leaves out what was not started and what was left. */
        val isEmptyOnPhone: Boolean
            get() = lists.isEmpty && listOf(reading.first, listening.first, airing).all { it.isEmpty() }
    }
}

/** A row's [first] few, and how many there are in [all]. */
internal data class MoreOf<T>(val first: List<T> = emptyList(), val all: Int = first.size) {
    val hasMore: Boolean get() = all > first.size
}

private fun <T> List<T>.few() = MoreOf(take(MOST_IN_A_ROW), size)

/** One of Discover's rows. */
internal data class DiscoverShelf(val row: DiscoverRow, val cards: List<DiscoverCard>)

/** [item]: the library's own, when it has the title. */
internal data class DiscoverCard(
    val hit: CatalogHit,
    val kind: MediaKind,
    val item: UUID?,
    val adding: Boolean,
    val release: Release?
)

/**
 * @property behind why the rows are from an earlier load.
 * @property pending the titles with a write on its way.
 * @property opened the airing seen up close.
 * @property now what the rows were made for: today's airings are not tomorrow's.
 */
internal data class HomeState(
    val now: ZonedDateTime,
    val content: HomeContent = HomeContent.Loading,
    val loading: Boolean = false,
    val behind: CallResult.Failure? = null,
    val pending: Set<UUID> = emptySet(),
    val opened: CalendarEntry? = null
)

private const val MOST_IN_A_ROW = 12

/** What a write to a title from the catalog waits under: it has no library item yet. */
internal val CatalogHit.writing: UUID get() = UUID.nameUUIDFromBytes(key.toByteArray())

internal fun homeState(
    parts: HomeParts,
    entries: List<LibraryEntry>,
    pending: Set<UUID>,
    now: ZonedDateTime,
    opened: CalendarEntry? = null,
    sides: Sides = Sides()
): HomeState {
    val upNext = parts.upNext
    val problem = parts.problem
    val content = when {
        upNext != null -> rows(upNext, parts, entries, pending, now).copy(sides = sides)
        problem != null && !parts.loading -> HomeContent.Failed(problem)
        else -> HomeContent.Loading
    }
    // One that has left the list since, as when its mark finished the show, stays as it was last seen.
    val airing = opened?.let { last -> parts.airing?.find { it.key == last.key } ?: last }
    return HomeState(now, content, parts.loading, problem.takeIf { upNext != null }, pending, airing)
}

private fun rows(
    upNext: UpNext,
    parts: HomeParts,
    entries: List<LibraryEntry>,
    pending: Set<UUID>,
    now: ZonedDateTime
): HomeContent.Rows {
    val today = now.toLocalDate()
    val airing = parts.airing.orEmpty()
    val airingToday = airing.airingToday(now)
    val continuing = upNext.continueWatching
    val tonight = parts.tonight?.takeIf { it.isFor(today) }
        ?.let { TonightPicks.ranked(it.picks, continuing, parts.hidden) }
        ?: TonightPicks.composed(continuing, airingToday, parts.hidden).takeIf { parts.tonight?.isFor(today) != true }
    // What Tonight leads with is already there to be marked.
    val lead = tonight?.first?.next?.libraryItemId
    val inProgress = nowTitles(entries).associateBy { it.group }
    val facts = parts.watching.orEmpty().associateBy { it.entry.id }
    return HomeContent.Rows(
        lists = WatchingList.of(inProgress[NowGroup.Watching], facts, now),
        tonight = tonight,
        watching = continuing.filter { it.libraryItemId != lead }.few(),
        reading = inProgress[NowGroup.Reading]?.active.orEmpty().few(),
        listening = inProgress[NowGroup.Listening]?.active.orEmpty().few(),
        airing = airing.upcoming(now).take(MOST_IN_A_ROW),
        start = upNext.startWatching.filter { it.title.kind != MediaKind.Music },
        unfinished = upNext.unfinished.orEmpty(),
        airingToday = airingToday.size,
        counts = upNext.counts,
        week = parts.week?.takeIf { it.isOf(today) },
        discover = discover(parts.discover.orEmpty(), entries, pending, today)
    )
}

/** The last week kept from another day would show the wrong seven days. */
private fun Stats.isOf(today: LocalDate): Boolean = buckets.lastOrNull()?.start == today.toString()

private fun discover(
    rows: List<DiscoverRow>,
    entries: List<LibraryEntry>,
    pending: Set<UUID>,
    today: LocalDate
): List<DiscoverShelf> {
    val library = LibraryIndex(entries)
    return discoverForHome(rows, entries.mapNotNull { it.title.kind }).map { row ->
        val cards = row.items.distinctBy { it.key }.mapNotNull { hit ->
            hit.kind?.let {
                DiscoverCard(
                    hit,
                    it,
                    library.find(hit),
                    hit.writing in pending,
                    Release.of(hit.releaseDate, row.id, today)
                )
            }
        }
        DiscoverShelf(row, cards)
    }
}

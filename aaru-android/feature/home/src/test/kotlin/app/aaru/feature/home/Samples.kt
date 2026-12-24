package app.aaru.feature.home

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.StartEntry
import app.aaru.api.generated.models.Stats
import app.aaru.api.generated.models.StatsBucket
import app.aaru.api.generated.models.StatsRatings
import app.aaru.api.generated.models.StatsTotals
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.Tonight
import app.aaru.api.generated.models.TonightPick
import app.aaru.api.generated.models.UnfinishedEntry
import app.aaru.api.generated.models.UpNext
import app.aaru.data.home.HomeParts
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

/** Thursday evening. */
internal val now: ZonedDateTime = ZonedDateTime.parse("2026-12-24T18:30:00-05:00[America/New_York]")

internal fun id(name: String): UUID = UUID.nameUUIDFromBytes(name.toByteArray())

private fun title(name: String, type: MediaType = MediaType.show, year: Int? = null, byline: String? = null) =
    TitleSummary(id("title $name"), type, name, false, ExternalIds(tmdb = name), year = year, byline = byline)

internal val severance = ContinueEntry(
    id("Severance"),
    title("Severance").copy(network = "Apple TV+"),
    EpisodeRef(1, 8),
    remainingCount = 3,
    remainingMinutes = 140,
    isFinale = false,
    nextName = "What’s for Dinner?",
    nextRuntimeMinutes = 47
)

internal val wire = ContinueEntry(
    id("The Wire"),
    title("The Wire"),
    EpisodeRef(2, 12),
    remainingCount = 37,
    remainingMinutes = 2150,
    isFinale = true,
    nextName = "Port in a Storm",
    nextRuntimeMinutes = 58
)

internal val bear = ContinueEntry(id("The Bear"), title("The Bear"), EpisodeRef(1, 1), 28, 900, false)

private fun airing(name: String, at: String, known: Boolean, kind: CalendarEntry.Kind, network: String? = null) =
    CalendarEntry(
        id(name),
        title(name).copy(network = network),
        2,
        1,
        OffsetDateTime.parse(at),
        known,
        false,
        kind,
        episodeName = "The One Before",
        runtimeMinutes = 44
    )

internal val airings = listOf(
    airing("Slow Horses", "2026-12-24T21:00:00-05:00", true, CalendarEntry.Kind.premiere, "Apple TV+"),
    airing("Shrinking", "2026-12-25T00:00:00Z", false, CalendarEntry.Kind.regular),
    airing("Andor", "2026-12-30T00:00:00Z", false, CalendarEntry.Kind.finale, "Disney+")
)

private fun entry(title: TitleSummary, status: LibraryStatus = LibraryStatus.inProgress) =
    LibraryEntry(id(title.title), title, status, false, now.toOffsetDateTime(), now.toOffsetDateTime(), false)

internal val dune = entry(title("Dune", MediaType.book, 1965, "Frank Herbert"))
    .copy(bookProgress = BookProgress(percent = BigDecimal("42.5")))
internal val rainbows = entry(title("In Rainbows", MediaType.album, 2007, "Radiohead"))
internal val entries = listOf(dune, rainbows, entry(severance.title), entry(title("Arrival", MediaType.movie, 2016)))

private fun hit(name: String, out: String? = null, type: MediaType = MediaType.movie, byline: String? = null) =
    CatalogHit(type, name, false, ExternalIds(tmdb = name), year = 2026, byline = byline, releaseDate = out)

internal val inTheaters = DiscoverRow(
    "movies_in_theaters",
    DiscoverRowKind.film,
    "In theaters",
    listOf(hit("Arrival"), hit("The Odyssey", "2026-07-17"), hit("Avengers: Doomsday", "2026-12-27"))
)

internal val newAlbums = DiscoverRow(
    "music_new",
    DiscoverRowKind.album,
    "New albums",
    listOf(hit("Moon Shaped Room", type = MediaType.album, byline = "A Band")),
    note = "From ListenBrainz."
)

private val days = listOf(0, 95, 47, 0, 180, 60, 47)

internal val week = Stats(
    Stats.Span.last7,
    2026,
    "America/New_York",
    true,
    StatsTotals(8, 429, 5, 1, 0, 0, 1, 0),
    emptyList(),
    days.mapIndexed { day, minutes -> StatsBucket("2026-12-${18 + day}", minutes / 45, minutes, 0) },
    emptyList(),
    StatsRatings(0, emptyList()),
    emptyList()
)

internal val upNext = UpNext(
    listOf(severance, wire, bear),
    listOf(
        StartEntry(id("Arrival"), title("Arrival", MediaType.movie, 2016), 116),
        StartEntry(id("a"), title("An Album", MediaType.album))
    ),
    LibraryCounts(12, 4, 1, 1034, 2),
    listOf(
        UnfinishedEntry(
            id("Lost"),
            title("Lost"),
            UnfinishedEntry.Reason.dropped,
            now.toOffsetDateTime(),
            EpisodeRef(3, 2)
        ),
        UnfinishedEntry(
            id("Dark"),
            title("Dark"),
            UnfinishedEntry.Reason.stalled,
            now.minusDays(45).toOffsetDateTime(),
            EpisodeRef(2, 1)
        )
    )
)

private fun pick(card: ContinueEntry, reason: String) =
    TonightPick(card.libraryItemId, card.title, TonightPick.Kind.`continue`, false, reason, card.next, card.nextName)

internal val tonight =
    Tonight(
        LocalDate.of(2026, 12, 24),
        listOf(pick(wire, "58 min · Season finale"), pick(severance, "47 min · 3 left"))
    )

internal val everything = HomeParts(upNext, airings, week, listOf(inTheaters, newAlbums), tonight)

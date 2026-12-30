package app.aaru.feature.discover

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.OnAirChannel
import app.aaru.api.generated.models.OnAirEpisode
import app.aaru.api.generated.models.OnAirShow
import app.aaru.api.generated.models.SeasonPage
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.WatchProvider
import app.aaru.rules.LibraryIndex
import app.aaru.rules.Season
import app.aaru.rules.SeasonOfYear
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

internal val today: LocalDate = LocalDate.of(2026, 12, 30)
internal val zone: ZoneId = ZoneId.of("America/New_York")

internal fun hit(
    title: String,
    id: Int,
    type: MediaType = MediaType.show,
    anime: Boolean = false,
    released: String? = null
) = CatalogHit(
    type,
    title,
    anime,
    if (anime) ExternalIds(anilist = "$id") else ExternalIds(tmdb = "$id"),
    releaseDate = released
)

internal val severance = hit("Severance", 1)
internal val pluribus = hit("Pluribus", 2)
internal val frieren = hit("Frieren: Beyond Journey's End", 3, anime = true)
internal val chainsaw = hit("Chainsaw Man", 4, anime = true)
internal val dune = hit("Dune: Part Three", 5, MediaType.movie, released = "2026-12-18")
internal val avengers = hit("Avengers: Doomsday", 6, MediaType.movie, released = "2027-01-02")

internal val rows = listOf(
    DiscoverRow("tv_on_air", DiscoverRowKind.show, "On the air", listOf(severance, pluribus)),
    DiscoverRow("anime_season", DiscoverRowKind.anime, "Fall 2026 anime", listOf(frieren, chainsaw)),
    DiscoverRow(
        "books_trending",
        DiscoverRowKind.book,
        "Trending books",
        listOf(hit("Dune Messiah", 7, MediaType.book))
    ),
    DiscoverRow(
        "movies_in_theaters",
        DiscoverRowKind.film,
        "In theaters",
        listOf(dune, avengers),
        note = "Where you are"
    )
)

/** The library has Severance and nothing else. */
internal val inLibrary: UUID = UUID(0, 1)
private val added: OffsetDateTime = OffsetDateTime.parse("2026-12-01T12:00:00Z")
internal val entry = LibraryEntry(
    id = inLibrary,
    title = TitleSummary(UUID(0, 2), MediaType.show, "Severance", isAnime = false, ids = severance.ids),
    status = LibraryStatus.inProgress,
    isOwned = false,
    addedAt = added,
    updatedAt = added,
    inBacklog = false
)
internal val known = Known(LibraryIndex(listOf(entry)), today = today)

internal val channels = listOf(
    OnAirChannel(
        "Apple TV",
        listOf(
            OnAirShow(
                severance,
                OnAirEpisode(3, 5, OffsetDateTime.parse("2027-01-01T02:00:00Z"), airTimeKnown = true),
                streamsOn = listOf(WatchProvider("Hulu"), WatchProvider("Max")),
                watchLink = "https://www.themoviedb.org/tv/1/watch"
            ),
            OnAirShow(pluribus, OnAirEpisode(1, 9, OffsetDateTime.parse("2027-01-02T00:00:00Z"), airTimeKnown = false))
        )
    ),
    OnAirChannel(
        "TV Tokyo",
        listOf(OnAirShow(frieren, OnAirEpisode(2, 1, OffsetDateTime.parse("2027-01-02T14:00:00Z"), true)))
    )
)

internal val fall = SeasonOfYear(Season.Fall, 2026)

internal fun page(
    vararg hits: CatalogHit,
    number: Int = 1,
    more: Boolean = false,
    total: Int? = 84,
    unavailable: Boolean = false
) = SeasonPage(
    SeasonPage.Kind.anime,
    SeasonPage.Season.fall,
    2026,
    "2026-10-01",
    "2026-12-31",
    "Fall 2026",
    hits.toList(),
    number,
    more,
    unavailable,
    total
)

internal fun seasons(listing: Listing) = SeasonsState(fall, today).let { it.with(it.place) { listing } }

internal fun state(
    today: TodayState = TodayState(rows.filter { it.kind != DiscoverRowKind.book }, loading = false),
    onAir: OnAirState = OnAirState(zone, channels),
    seasons: SeasonsState = seasons(Listing(listOf(page(frieren, chainsaw, more = true)))),
    known: Known = app.aaru.feature.discover.known
) = DiscoverState(today, onAir, seasons, known)

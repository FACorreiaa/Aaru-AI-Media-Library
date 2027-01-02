package app.aaru.feature.title

import app.aaru.api.generated.models.AlbumTrack
import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.Episode
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryRun
import app.aaru.api.generated.models.LibraryRunSource
import app.aaru.api.generated.models.LibraryRunSummary
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MangaProgress
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Season
import app.aaru.api.generated.models.ShowProgress
import app.aaru.api.generated.models.TitleDetail
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.TitleWatch
import app.aaru.api.generated.models.WatchProvider
import app.aaru.rules.kind
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

internal val now: ZonedDateTime = ZonedDateTime.parse("2026-12-24T20:00:00-05:00[America/New_York]")
private val changed = OffsetDateTime.parse("2026-12-24T09:00:00Z")

private fun uuid(name: String) = UUID.nameUUIDFromBytes(name.toByteArray())

private fun entry(name: String, type: MediaType, year: Int, status: LibraryStatus, byline: String? = null) =
    LibraryEntry(
        id = uuid(name),
        title = TitleSummary(uuid("t $name"), type, name, false, ExternalIds(), year = year, byline = byline),
        status = status,
        isOwned = false,
        addedAt = changed,
        updatedAt = changed,
        inBacklog = false
    )

internal fun detail(entry: LibraryEntry, synopsis: String? = null) = with(entry.title) {
    TitleDetail(id, type, title, isAnime, ids, year = year, byline = byline, synopsis = synopsis)
}

private fun season(number: Int, from: String, count: Int) = Season(
    number,
    (1..count).map {
        val airs = OffsetDateTime.parse(from).plusWeeks(it - 1L)
        Episode(
            number,
            it,
            airTimeKnown = false,
            name = "Part $it",
            overview = "What happens in part $it.",
            airsAt = airs,
            runtimeMinutes = 48
        )
    }
)

/** Three of nine watched, a season on air with two of its six out, and two specials. */
internal val severance = entry("Severance", MediaType.show, 2022, LibraryStatus.inProgress).copy(
    progress = ShowProgress(3, 11, EpisodeRef(1, 4)),
    watchedEpisodes = (1..3).map { EpisodeRef(1, it) },
    rating = BigDecimal("8.5"),
    notes = "Watch the credits."
)
internal val severanceTitle = detail(severance, "Office workers have their memories split between work and home.").copy(
    status = TitleDetail.Status.returning,
    runtimeMinutes = 48,
    seasons = listOf(
        season(0, "2022-01-10T00:00:00Z", 2),
        season(1, "2022-02-18T00:00:00Z", 9),
        season(2, "2026-12-17T00:00:00Z", 6)
    )
)

private val rewatch = UUID(0, 1)

private fun run(id: UUID, startedDaysAgo: Long) =
    LibraryRun(id, uuid("Dark"), changed.minusDays(startedDaysAgo), LibraryRunSource.live)

/** Watched twice, and a third time begun. */
internal val dark = entry("Dark", MediaType.show, 2017, LibraryStatus.finished).copy(
    progress = ShowProgress(6, 6),
    watchedEpisodes = (1..6).map { EpisodeRef(1, it) },
    activeRun = LibraryRunSummary(rewatch, changed.minusDays(5), progress = ShowProgress(1, 6, EpisodeRef(1, 2))),
    runs = listOf(
        run(rewatch, startedDaysAgo = 5).copy(watchedEpisodes = listOf(EpisodeRef(1, 1))),
        run(UUID(0, 2), startedDaysAgo = 365).copy(finishedAt = changed.minusDays(340))
    ),
    revisitCount = 1,
    canRevisit = true
)
internal val darkTitle =
    detail(dark).copy(status = TitleDetail.Status.ended, seasons = listOf(season(1, "2017-12-01T00:00:00Z", 6)))

internal val arrival = entry("Arrival", MediaType.movie, 2016, LibraryStatus.finished).copy(canRevisit = true)

internal val dune = entry("Dune", MediaType.book, 1965, LibraryStatus.inProgress, "Frank Herbert").let {
    it.copy(title = it.title.copy(pageCount = 412), bookProgress = BookProgress(page = 120))
}

internal val berserk = entry("Berserk", MediaType.manga, 1989, LibraryStatus.inProgress, "Kentaro Miura")
    .copy(mangaProgress = MangaProgress(112, 12))

internal val album = entry("In Rainbows", MediaType.album, 2007, LibraryStatus.finished, "Radiohead")
internal val albumTitle = detail(album).copy(
    genres = listOf("art rock", "electronic"),
    tracks = listOf(
        AlbumTrack(1, 1, "15 Step", 237_000),
        AlbumTrack(1, 2, "Bodysnatchers", 242_000),
        AlbumTrack(2, 1, "Mk 1", 63_000)
    )
)

internal val places = TitleWatch(
    region = "US",
    streaming = listOf(WatchProvider("Apple TV Plus")),
    rent = emptyList(),
    buy = listOf(WatchProvider("Apple TV"), WatchProvider("Google Play Movies")),
    link = "https://www.themoviedb.org/tv/95396/watch?locale=US"
)

internal fun room(entry: LibraryEntry, title: TitleDetail? = detail(entry)) =
    TitleContent.Room(entry, checkNotNull(entry.title.kind), now, title)

private fun hit(entry: LibraryEntry, tmdb: String) = with(entry.title) {
    CatalogHit(type, title, isAnime, ExternalIds(tmdb = tmdb), year = year, byline = byline)
}

internal val severanceHit = hit(severance, "95396")
internal val albumHit = hit(album, "1")
internal val manga = hit(berserk, "2").copy(originalTitle = "ベルセルク")

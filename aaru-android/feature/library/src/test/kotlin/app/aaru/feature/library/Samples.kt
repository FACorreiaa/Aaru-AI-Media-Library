package app.aaru.feature.library

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryRunSummary
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MangaProgress
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ShowProgress
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.UpcomingEpisode
import app.aaru.api.generated.models.WatchingItem
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

private val changed = OffsetDateTime.parse("2026-12-24T09:00:00Z")

private fun entry(title: TitleSummary, status: LibraryStatus, age: Long) = LibraryEntry(
    id = UUID.nameUUIDFromBytes(title.title.toByteArray()),
    title = title,
    status = status,
    isOwned = false,
    addedAt = changed,
    updatedAt = changed.minusHours(age),
    inBacklog = false
)

private fun title(name: String, type: MediaType, year: Int, byline: String? = null, anime: Boolean = false) =
    TitleSummary(
        UUID.nameUUIDFromBytes("t $name".toByteArray()),
        type,
        name,
        anime,
        ExternalIds(),
        year = year,
        byline = byline
    )

internal val severance = entry(
    title("Severance", MediaType.show, 2022).copy(network = "Apple TV+"),
    LibraryStatus.inProgress,
    0
).copy(progress = ShowProgress(3, 9, EpisodeRef(1, 4)))

internal val dune = entry(title("Dune", MediaType.book, 1965, "Frank Herbert"), LibraryStatus.inProgress, 1)
    .copy(bookProgress = BookProgress(percent = BigDecimal("42.5")))

internal val berserk = entry(title("Berserk", MediaType.manga, 1989, "Kentaro Miura"), LibraryStatus.inProgress, 2)
    .copy(mangaProgress = MangaProgress(112, 12))

internal val dark = entry(title("Dark", MediaType.show, 2017), LibraryStatus.finished, 3).copy(
    progress = ShowProgress(8, 8),
    activeRun = LibraryRunSummary(UUID(0, 1), changed, progress = ShowProgress(1, 8, EpisodeRef(1, 2)))
)

internal val frieren = entry(
    title("Frieren: Beyond Journey’s End", MediaType.show, 2023, anime = true),
    LibraryStatus.inProgress,
    4
).copy(progress = ShowProgress(0, 28, EpisodeRef(1, 1)), inBacklog = true)

internal val arrival = entry(title("Arrival", MediaType.movie, 2016), LibraryStatus.wishlist, 5)

internal val album = entry(title("In Rainbows", MediaType.album, 2007, "Radiohead"), LibraryStatus.finished, 6)

internal val everything = listOf(severance, dune, berserk, dark, frieren, arrival, album)

internal val severanceFacts = WatchingItem(
    entry = severance,
    showStatus = WatchingItem.ShowStatus.returning,
    nextAiring = UpcomingEpisode(2, 1, OffsetDateTime.parse("2026-12-26T02:00:00Z"), true),
    nextName = "The You You Are",
    remainingCount = 6,
    remainingMinutes = 340
)

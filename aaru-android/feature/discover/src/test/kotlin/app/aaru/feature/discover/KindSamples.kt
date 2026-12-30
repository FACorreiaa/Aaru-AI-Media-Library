package app.aaru.feature.discover

import app.aaru.api.generated.models.BookProgress
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportStats
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.library.Shelf
import app.aaru.rules.LibraryIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.discoverOf
import java.time.OffsetDateTime
import java.util.UUID

private val changed = OffsetDateTime.parse("2026-12-20T12:00:00Z")

private fun kept(number: Long, title: String, by: String, type: MediaType, status: LibraryStatus, page: Int? = null) =
    LibraryEntry(
        id = UUID(1, number),
        title = TitleSummary(UUID(2, number), type, title, isAnime = false, ids = ExternalIds("$number"), byline = by),
        status = status,
        isOwned = false,
        addedAt = changed,
        updatedAt = changed,
        inBacklog = false,
        bookProgress = page?.let { BookProgress(page = it) }
    )

internal val piranesi = kept(1, "Piranesi", "Susanna Clarke", MediaType.book, LibraryStatus.inProgress, page = 120)
internal val emma = kept(2, "Emma", "Jane Austen", MediaType.book, LibraryStatus.wishlist)
internal val middlemarch = kept(3, "Middlemarch", "George Eliot", MediaType.book, LibraryStatus.wishlist)
internal val ulysses = kept(4, "Ulysses", "James Joyce", MediaType.book, LibraryStatus.onHold)
internal val beloved = kept(5, "Beloved", "Toni Morrison", MediaType.book, LibraryStatus.finished)
internal val rainbows = kept(6, "In Rainbows", "Radiohead", MediaType.album, LibraryStatus.inProgress)
internal val books = listOf(piranesi, emma, middlemarch, ulysses, beloved)

private fun out(title: String, id: String, type: MediaType, by: String, released: String? = null) =
    CatalogHit(type, title, false, ExternalIds(openLibrary = id), byline = by, year = 2026, releaseDate = released)

internal val hailMary = out("Project Hail Mary", "a", MediaType.book, "Andy Weir")
internal val kindRows = listOf(
    DiscoverRow(
        "books_trending",
        DiscoverRowKind.book,
        "Trending books",
        listOf(hailMary, out("Dungeon Crawler Carl", "b", MediaType.book, "Matt Dinniman"))
    ),
    DiscoverRow(
        "books_classics",
        DiscoverRowKind.book,
        "Classics",
        listOf(out("Dracula", "c", MediaType.book, "Bram Stoker")),
        kindPageOnly = true
    ),
    DiscoverRow(
        "music_new",
        DiscoverRowKind.album,
        "New albums",
        listOf(
            out("A Moon Shaped Pool", "d", MediaType.album, "Radiohead"),
            out("Kid A", "e", MediaType.album, "Radiohead", "2027-01-02")
        )
    )
)

internal fun waits(number: Long, state: ImportJob.State = ImportJob.State.planned) = ImportJob(
    UUID(8, number),
    ImportJob.Source.capture,
    state,
    ImportStats(5, 2, 0, 2),
    changed.plusDays(number),
    changed.plusDays(number),
    rowsTotal = 0,
    rowsMatched = 0
)

/** A page with [entries] on the shelf and the server's rows. */
internal fun page(
    kind: MediaKind,
    entries: List<LibraryEntry> = books + rainbows,
    rows: RowsState = RowsState(discoverOf(kindRows, kind), loading = false),
    waiting: List<ImportJob> = emptyList()
): KindState {
    val shelf = kindState(kind, Shelf(entries, synced = true))
    return shelf.copy(
        rows = rows,
        known = Known(LibraryIndex(entries), today = today),
        books = shelf.books?.copy(read = if (entries.isEmpty()) 0 else 23, waiting = waiting)
    )
}

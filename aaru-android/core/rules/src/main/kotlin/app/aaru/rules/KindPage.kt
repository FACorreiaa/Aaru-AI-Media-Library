package app.aaru.rules

import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus

/** The kinds with a page of their own (NAV-002). */
public val pagedKinds: List<MediaKind> = listOf(MediaKind.Book, MediaKind.Manga, MediaKind.Music)

/** One status of a kind's shelf: its [first] titles, of [all] there are. */
public data class KindShelf(val status: LibraryStatus, val first: List<LibraryEntry>, val all: Int)

/** A kind's own shelf, what the user is in the middle of first. A status with nothing in it is left out. */
public fun kindShelves(entries: List<LibraryEntry>, kind: MediaKind): List<KindShelf> {
    val ofKind = entries.filter { it.title.kind == kind }.groupBy { it.status }
    return statuses(kind).mapNotNull { status ->
        ofKind[status]?.let { KindShelf(status, it.take(MOST_ON_A_SHELF), it.size) }
    }
}

/** Books also keep what is paused and what was read (BOOK-002). */
private fun statuses(kind: MediaKind): List<LibraryStatus> = listOf(LibraryStatus.inProgress, LibraryStatus.wishlist) +
    if (kind == MediaKind.Book) listOf(LibraryStatus.onHold, LibraryStatus.finished) else emptyList()

/** Discover's rows of one [kind], in the server's order, also those for its own page only. */
public fun discoverOf(rows: List<DiscoverRow>, kind: MediaKind): List<DiscoverRow> =
    rows.filter { it.shelfKind == kind && it.items.isNotEmpty() }

private const val MOST_ON_A_SHELF = 12

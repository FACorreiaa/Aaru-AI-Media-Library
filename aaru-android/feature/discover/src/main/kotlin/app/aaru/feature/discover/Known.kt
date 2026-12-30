package app.aaru.feature.discover

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.library.Library
import app.aaru.data.library.Shelf
import app.aaru.rules.LibraryIndex
import app.aaru.rules.Release
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What the user has of what is out there. [pending]: the titles being added. */
internal data class Known(
    val library: LibraryIndex = LibraryIndex(emptyList()),
    val pending: Set<UUID> = emptySet(),
    val today: LocalDate = LocalDate.ofEpochDay(0)
) {
    /** [row] is where the title stands, which its badge goes by. Null for a kind this version does not know. */
    fun card(hit: CatalogHit, row: String? = null): CatalogCard? =
        CatalogCard.of(hit, library, pending, row?.let { Release.of(hit.releaseDate, it, today) })
}

/** The library as one screen has it: its shelf, the screen's own writes, and what both say of the catalog's titles. */
internal class Shelved @Inject constructor(
    private val library: Library,
    private val actions: LibraryActions,
    clock: Clock
) {
    val shelf: StateFlow<Shelf> = library.shelf
    val said: Flow<Said> = actions.said
    val known: Flow<Known> = combine(
        shelf.map { it.entries }.distinctUntilChanged { old, new -> old === new }.map(::LibraryIndex),
        actions.pending
    ) { index, pending -> Known(index, pending, LocalDate.now(clock)) }

    suspend fun sync() = library.sync()

    suspend fun add(card: CatalogCard, status: LibraryStatus) = actions.add(card.hit, card.kind, status)

    suspend fun undo(action: UUID) = actions.undo(action)
}

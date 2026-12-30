package app.aaru.data.library

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/**
 * The signed-in user's library as this device has it.
 *
 * @property entries newest change first.
 * @property synced a sync has succeeded since the app started, so an empty shelf is an empty library.
 * @property problem why the last sync failed. What was synced before stays.
 * @property changes grows with each change this app makes and each one a later sync brings in, so what was
 * read before it is out of date. The first sync is not one: it catches up with what is read beside it.
 */
public data class Shelf(
    val entries: List<LibraryEntry> = emptyList(),
    val syncing: Boolean = false,
    val synced: Boolean = false,
    val problem: CallResult.Failure? = null,
    val changes: Int = 0
)

/** A write as the server saved it. [action] takes it back, and is null when nothing changed. */
public data class Saved(val entry: LibraryEntry, val action: UUID?)

/** [episodes]: how many it ticked. */
public data class MarkedWatched(val entry: LibraryEntry, val episodes: Int, val action: UUID?)

/** The next step of a title in "Now", chosen. */
public sealed interface NowWrite {
    public data class Tick(val episode: EpisodeRef) : NowWrite

    public data class Page(val number: Int) : NowWrite

    public data class Chapter(val number: Int) : NowWrite

    public data object Finish : NowWrite
}

/** Every write needs the network, shows on the [shelf] once the server has it, and outlives its screen. */
public interface Library {
    public val shelf: StateFlow<Shelf>

    /** Brings in what changed since the last sync, and returns once the shelf has it. */
    public suspend fun sync()

    public suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry>

    /** Writes to the open rewatch or reread when there is one, and never then to the first watch. */
    public suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved>

    /** A film, or every aired episode of a show. */
    public suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched>

    public suspend fun remove(id: UUID): CallResult<Unit>

    public suspend fun undo(action: UUID): CallResult<Unit>

    /** What airs next and how much is left, for the shows being watched. The [shelf] is level with it after. */
    public suspend fun watching(): CallResult<List<WatchingItem>>
}

package app.aaru.data.title

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryRunPatch
import app.aaru.api.generated.models.TitleDetail
import app.aaru.api.generated.models.TitlePreview
import app.aaru.api.generated.models.TitleWatch
import app.aaru.data.CallResult
import java.util.UUID

/** One change from a title's page. [run]: the open rewatch it is for, and null for the first watch. */
public sealed interface TitleWrite {
    /** Status, rating, notes, owned, or how far a book or manga is. */
    public data class Item(val patch: LibraryItemPatch) : TitleWrite

    public data class Tick(val episode: EpisodeRef, val watched: Boolean, val run: UUID? = null) : TitleWrite

    /** Every aired episode of a season. */
    public data class Season(val number: Int, val run: UUID? = null) : TitleWrite

    /** Every aired episode of the show, which finishes it, or the rewatch. */
    public data class Show(val run: UUID? = null) : TitleWrite

    /** [log]: a rewatch or reread already done, in one tap. */
    public data class StartRun(val log: Boolean) : TitleWrite

    public data class Run(val run: UUID, val patch: LibraryRunPatch) : TitleWrite

    /** Stops the open run, or takes a finished one off the list. */
    public data class DeleteRun(val run: UUID) : TitleWrite
}

/**
 * A write as the server saved it, with every tick and run. [action] takes it back, and is null when
 * nothing changed. [episodes]: how many a whole show ticked.
 */
public data class Written(val entry: LibraryEntry, val action: UUID?, val episodes: Int = 0)

/** What a title's own page reads and writes. A write also shows on the library's shelf, and outlives the page. */
public interface TitlePages {
    /** The library item with every tick and run, which the shelf leaves out. */
    public suspend fun entry(id: UUID): CallResult<LibraryEntry>

    /** The title from the catalog, with its seasons or tracks. [id] is the title's, not the item's. */
    public suspend fun title(id: UUID): CallResult<TitleDetail>

    /** The page of a search result, which may be in the library already. Asking adds nothing to it. */
    public suspend fun resolve(hit: CatalogHit): CallResult<TitlePreview>

    /** Where a film or show can be watched in [region], two letters. Asked for each time and kept nowhere. */
    public suspend fun places(id: UUID, region: String): CallResult<TitleWatch>

    /** Writes go one at a time, in the order they were asked for. */
    public suspend fun write(id: UUID, write: TitleWrite): CallResult<Written>
}

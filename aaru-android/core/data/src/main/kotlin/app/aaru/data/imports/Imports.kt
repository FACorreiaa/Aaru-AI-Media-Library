package app.aaru.data.imports

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.StremioLink
import app.aaru.data.CallResult
import app.aaru.rules.ImportSource
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/**
 * The user's imports, newest first.
 *
 * @property jobs null until they first came, so none is only said when there are none.
 * @property problem why the last read did not come. What was read before it stays.
 */
public data class ImportsIndex(val jobs: List<ImportJob>? = null, val problem: CallResult.Failure? = null)

/** What starts an import. The server reads it now or in the background, and matches it in the background. */
public sealed interface ImportStart {
    public data class Export(val source: ImportSource, val file: ImportFile) : ImportStart

    /** A public list or listening history, by its [username]. */
    public data class Account(val source: ImportSource, val username: String) : ImportStart

    /** The user's own calendar link, which the server reads once and does not keep. */
    public data class CatLink(val url: String) : ImportStart

    /** Shows one per line, or a calendar file. */
    public class CatShows(public val text: ByteArray) : ImportStart

    /** From the account that is connected. */
    public data object Trakt : ImportStart
}

/** Every import and how far it is. */
public interface Imports {
    public val index: Flow<ImportsIndex>

    public suspend fun refresh()

    /** Reads them again and again for as long as the server is at work on one, and returns when it is not. */
    public suspend fun watch()

    /** The same for one import. Its rows can be thousands, so they are read once it is done, and not on the way. */
    public suspend fun settled(id: UUID)

    /** It is under way when this returns, also when the screen that asked is gone. */
    public suspend fun start(start: ImportStart): CallResult<ImportJob>
}

/** One import's plan, and what the user decides about it. Changes go one at a time, in the order they were made. */
public interface ImportPlans {
    /** The import with its rows as last read. Null until it first came. */
    public fun detail(id: UUID): Flow<ImportDetail?>

    public suspend fun read(id: UUID): CallResult<ImportDetail>

    /** Writes the plan as one action, whose id the answer has. The library and the lists catch up by themselves. */
    public suspend fun approve(id: UUID): CallResult<ImportJob>

    /** Forgets the import. What it added stays. */
    public suspend fun discard(id: UUID): CallResult<Unit>

    /** Takes a listening import's plays out of the log again, and the import with them. */
    public suspend fun undoListens(id: UUID): CallResult<Unit>

    /** Says which title a [row] means. Before approval it joins the plan, and after it goes in the library at once. */
    public suspend fun match(id: UUID, row: Int, hit: CatalogHit): CallResult<Unit>

    /** Guesses at as many unmatched rows as fit in one call, and answers how many are left to try. */
    public suspend fun guess(id: UUID): CallResult<Int>

    public suspend fun leaveOut(id: UUID, row: Int, leftOut: Boolean): CallResult<Unit>
}

/** Reading a Stremio library once, after the user approves a code on stremio.com (IMP-016). */
public interface StremioLinks {
    public suspend fun start(): CallResult<StremioLink>

    /** Whether the code was approved by now. Offline is not an end: the next one may get through. */
    public suspend fun poll(code: String): StremioPoll
}

public sealed interface StremioPoll {
    public data object Pending : StremioPoll

    public data class Approved(val job: ImportJob) : StremioPoll

    public data class Ended(val why: CallResult.Refused) : StremioPoll
}

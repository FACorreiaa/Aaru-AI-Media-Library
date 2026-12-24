package app.aaru.data.library

import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.library.SyncedShelf.Writer
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import retrofit2.Response

/** Sends a write and puts what the server saved on the shelf. */
internal class ShelfWrites @Inject constructor(
    private val synced: SyncedShelf,
    @param:ApplicationScope private val scope: CoroutineScope
) {
    /** [keep] puts the answer on the shelf, and says what the caller gets. */
    suspend fun <R, T : Any> write(
        request: suspend () -> Response<R>,
        keep: Writer.(Response<R>) -> T?
    ): CallResult<T> = outlivingTheScreen {
        val writer = synced.writer()
        call(request) { writer.keep(it) }
    }

    /**
     * Leaving the screen that asked must not lose what the server went on to save. Undispatched, [work] is
     * under way when this first suspends, so writes that wait their turn do so in the order they were made.
     */
    suspend fun <T> outlivingTheScreen(work: suspend () -> T): T =
        scope.async(start = CoroutineStart.UNDISPATCHED) { work() }.await()
}

/** The journaled action a write made, which an undo takes back. */
internal val Response<*>.action: UUID?
    get() = try {
        headers()["Aaru-Action"]?.let(UUID::fromString)
    } catch (_: IllegalArgumentException) {
        null
    }

package app.aaru.feature.title

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitleDetail
import app.aaru.api.generated.models.TitlePreview
import app.aaru.api.generated.models.TitleWatch
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleWrite
import app.aaru.data.title.Written
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** The server: each write waits for its turn in [gates], if it has one, and ends with [refusal] or the saved item. */
internal class FakePages(
    var saved: LibraryEntry,
    var detail: CallResult<TitleDetail>,
    private val shelf: MutableStateFlow<Shelf>
) : TitlePages {
    val writes = mutableListOf<TitleWrite>()
    val gates = mutableMapOf<TitleWrite, CompletableDeferred<Unit>>()
    var refusal: CallResult.Failure? = null
    var reads = 0
    var readFailure: CallResult.Failure? = null
    var readGate = CompletableDeferred(Unit)

    /** What the server makes of a write, when that is not what the page expects. */
    var answer: (LibraryEntry, TitleWrite) -> LibraryEntry = { entry, write ->
        entry.expecting(write, (detail as? CallResult.Done)?.value, now.toInstant())
    }

    override suspend fun entry(id: UUID): CallResult<LibraryEntry> {
        reads++
        val answer = readFailure ?: CallResult.Done(saved)
        readGate.await()
        return answer
    }

    override suspend fun title(id: UUID) = detail

    var preview: CallResult<TitlePreview> = CallResult.Offline
    var resolved = 0

    override suspend fun resolve(hit: CatalogHit): CallResult<TitlePreview> {
        resolved++
        readGate.await()
        return preview
    }

    override suspend fun places(id: UUID, region: String): CallResult<TitleWatch> =
        CallResult.Done(places.copy(region = region))

    override suspend fun write(id: UUID, write: TitleWrite): CallResult<Written> {
        writes += write
        gates[write]?.await()
        refusal?.let { return it }
        // To the second, as the server says it: two writes can carry the same time.
        saved = answer(saved, write)
        shelf.value = shelf.value.copy(entries = listOf(saved.copy(watchedEpisodes = null, runs = null)))
        return CallResult.Done(Written(saved, ACTION, episodes = 2))
    }

    companion object {
        val ACTION = UUID(0, 7)
    }
}

internal class FakeLibrary(override val shelf: MutableStateFlow<Shelf>) : Library {
    val asked = mutableListOf<String>()
    var onUndo: () -> Unit = {}
    var failure: CallResult.Failure? = null

    override suspend fun sync() {
        asked += "sync"
    }

    override suspend fun remove(id: UUID): CallResult<Unit> {
        asked += "remove"
        failure?.let { return it }
        shelf.value = shelf.value.copy(entries = emptyList())
        return CallResult.Done(Unit)
    }

    override suspend fun undo(action: UUID): CallResult<Unit> {
        asked += "undo $action"
        failure?.let { return it }
        onUndo()
        return CallResult.Done(Unit)
    }

    /** What the server answers an add with, once [addGate] opens. */
    var added: LibraryEntry? = null
    var addGate = CompletableDeferred(Unit)

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        asked += "add ${hit.title} $status"
        addGate.await()
        failure?.let { return it }
        val entry = checkNotNull(added)
        shelf.value = shelf.value.copy(entries = shelf.value.entries + entry)
        return CallResult.Done(entry)
    }

    override suspend fun write(item: NowItem, step: NowWrite) = error("not from a title's page")

    override suspend fun markWatched(entry: LibraryEntry) = error("not from a title's page")

    override suspend fun watching() = error("not from a title's page")
}

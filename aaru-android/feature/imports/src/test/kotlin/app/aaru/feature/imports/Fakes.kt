package app.aaru.feature.imports

import android.net.Uri
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportFile
import app.aaru.data.imports.ImportFiles
import app.aaru.data.imports.ImportPlans
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.Imports
import app.aaru.data.imports.ImportsIndex
import app.aaru.data.imports.PickedFile
import app.aaru.data.imports.TraktAccount
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

internal class FakeImports(vararg jobs: ImportJob) : Imports {
    override val index = MutableStateFlow(ImportsIndex(jobs.toList()))
    val asked = mutableListOf<String>()
    val started = mutableListOf<ImportStart>()

    /** A start waits for it, and ends as it says. */
    var answer = CompletableDeferred<CallResult<ImportJob>>(CallResult.Done(queued))
    var onSettled: () -> Unit = {}

    override suspend fun refresh() {
        asked += "refresh"
    }

    override suspend fun watch() {
        asked += "watch"
    }

    override suspend fun settled(id: UUID) {
        asked += "settled"
        onSettled()
    }

    override suspend fun start(start: ImportStart): CallResult<ImportJob> {
        started += start
        return answer.await()
    }
}

internal class FakePlans(detail: ImportDetail? = null) : ImportPlans {
    val held = MutableStateFlow(detail)
    val asked = mutableListOf<String>()
    var failure: CallResult.Failure? = null

    /** What each call to guess leaves to try. */
    val left = ArrayDeque<Int>()
    var gate = CompletableDeferred(Unit)

    private suspend fun <T> did(what: String, result: T): CallResult<T> {
        asked += what
        gate.await()
        return failure ?: CallResult.Done(result)
    }

    override fun detail(id: UUID): Flow<ImportDetail?> = held

    override suspend fun read(id: UUID): CallResult<ImportDetail> {
        asked += "read"
        return failure ?: CallResult.Done(checkNotNull(held.value))
    }

    override suspend fun approve(id: UUID) = did("approve", imported)
    override suspend fun discard(id: UUID) = did("discard", Unit)
    override suspend fun undoListens(id: UUID) = did("undo listens", Unit)
    override suspend fun match(id: UUID, row: Int, hit: CatalogHit) = error("not from here")
    override suspend fun guess(id: UUID) = did("guess", left.removeFirstOrNull() ?: 0)
    override suspend fun leaveOut(id: UUID, row: Int, leftOut: Boolean) = did("leave out $row $leftOut", Unit)
}

internal class FakeFiles(var answer: PickedFile = PickedFile.Read(ImportFile("ratings.csv", byteArrayOf(1)))) :
    ImportFiles {
    var most = 0

    override suspend fun read(picked: Uri, mostBytes: Int): PickedFile {
        most = mostBytes
        return answer
    }
}

internal class FakeTrakt : TraktAccount {
    override val connection = MutableStateFlow<TraktConnection?>(null)
    private val failed = Channel<Unit>(Channel.CONFLATED)
    override val failures = failed.receiveAsFlow()
    var page: CallResult<String> = CallResult.Done("https://trakt.tv/oauth/authorize")

    override suspend fun refresh() {
        connection.value = connection.value ?: TraktConnection(false)
    }

    override suspend fun page() = page

    override suspend fun disconnect(): CallResult<Unit> {
        connection.value = TraktConnection(false)
        return CallResult.Done(Unit)
    }

    override fun returned(result: String?) {
        failed.trySend(Unit)
    }
}

internal class FakeLibrary : Library {
    override val shelf = MutableStateFlow(Shelf())
    val undone = mutableListOf<UUID>()

    override suspend fun undo(action: UUID): CallResult<Unit> {
        undone += action
        return CallResult.Done(Unit)
    }

    override suspend fun sync() = error("not from here")
    override suspend fun add(hit: CatalogHit, status: LibraryStatus) = error("not from here")
    override suspend fun write(item: NowItem, step: NowWrite) = error("not from here")
    override suspend fun markWatched(entry: LibraryEntry) = error("not from here")
    override suspend fun remove(id: UUID) = error("not from here")
    override suspend fun watching() = error("not from here")
}

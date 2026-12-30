package app.aaru.feature.home

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.data.CallResult
import app.aaru.data.home.Home
import app.aaru.data.home.HomeParts
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Saved
import app.aaru.data.library.Shelf
import app.aaru.data.title.Written
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** Notes what it was asked. A write waits for [gate] and then ends with [failure], or well. */
internal class FakeHome(parts: HomeParts = everything) : Home {
    override val parts = MutableStateFlow(parts)
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var failure: CallResult.Failure? = null
    val action: UUID = UUID(0, 7)

    private suspend fun <T> write(what: String, result: T): CallResult<T> {
        asked += what
        gate.await()
        return failure ?: CallResult.Done(result)
    }

    override suspend fun refresh(asked: Boolean) {
        this.asked += if (asked) "refresh, asked" else "refresh"
    }

    override suspend fun tick(card: ContinueEntry) =
        write("tick ${card.title.title} ${card.next}", Written(dune.copy(title = card.title), action))

    override suspend fun markSeason(card: ContinueEntry) =
        write("season ${card.next.season}", Written(dune.copy(title = card.title), action))

    override suspend fun mark(entry: CalendarEntry, watched: Boolean) =
        write("mark ${entry.title.title} $watched", Written(dune.copy(title = entry.title), action))

    override suspend fun setAside(item: UUID, verdict: Verdict) = write("aside $verdict", Unit)
}

internal class FakeLibrary(shelf: Shelf = Shelf(entries)) : Library {
    override val shelf = MutableStateFlow(shelf)
    val asked = mutableListOf<String>()

    override suspend fun sync() {
        asked += "sync"
    }

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        asked += "add ${hit.title} $status"
        return CallResult.Done(dune)
    }

    val action: UUID = UUID(0, 8)

    override suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved> {
        asked += "${item.entry.title.title} $step"
        return CallResult.Done(Saved(item.entry, action))
    }

    override suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched> {
        asked += "all of ${entry.title.title}"
        return CallResult.Done(MarkedWatched(entry, episodes = 3, action))
    }

    override suspend fun remove(id: UUID) = error("not from Home")

    var undoFails: CallResult.Failure? = null

    override suspend fun undo(action: UUID): CallResult<Unit> {
        asked += "undo $action"
        return undoFails ?: CallResult.Done(Unit)
    }

    override suspend fun watching() = error("not from Home")
}

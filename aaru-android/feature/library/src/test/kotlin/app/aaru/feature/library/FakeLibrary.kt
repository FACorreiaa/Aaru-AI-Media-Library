package app.aaru.feature.library

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Saved
import app.aaru.data.library.Shelf
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.RowsSetting
import app.aaru.rules.CalendarLook
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Notes what it was asked. A write waits for [gate] and then ends with [failure], or well. */
internal class FakeLibrary(shelf: Shelf = Shelf()) : Library {
    override val shelf = MutableStateFlow(shelf)
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var failure: CallResult.Failure? = null
    val action: UUID = UUID(0, 7)

    private suspend fun <T> write(what: String, result: T): CallResult<T> {
        asked += what
        gate.await()
        return failure ?: CallResult.Done(result)
    }

    override suspend fun sync() {
        asked += "sync"
    }

    override suspend fun add(hit: CatalogHit, status: LibraryStatus) = error("not from the library")

    override suspend fun write(item: NowItem, step: NowWrite) =
        write("${item.entry.title.title} $step", Saved(item.entry, action))

    override suspend fun markWatched(entry: LibraryEntry) =
        write("watched ${entry.title.title}", MarkedWatched(entry, 6, action))

    override suspend fun remove(id: UUID) = write("remove $id", Unit)

    override suspend fun undo(action: UUID) = write("undo $action", Unit)

    override suspend fun watching(): CallResult<List<WatchingItem>> = write("watching", listOf(severanceFacts))
}

internal class FakeDisplay : DisplaySettings {
    private val rows = MutableStateFlow(emptyMap<RowsSetting, Boolean>())

    override fun showsRows(on: RowsSetting): Flow<Boolean?> = rows.map { it[on] }

    override suspend fun setShowsRows(on: RowsSetting, rows: Boolean) {
        this.rows.value += on to rows
    }

    override val calendar: Flow<CalendarLook> get() = error("not from the library")

    override suspend fun setCalendar(change: (CalendarLook) -> CalendarLook) = error("not from the library")

    override val isMuted: Flow<Boolean> get() = error("not from the library")

    override suspend fun setMuted(muted: Boolean) = error("not from the library")
}

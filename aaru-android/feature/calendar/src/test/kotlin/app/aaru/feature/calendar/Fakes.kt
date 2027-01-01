package app.aaru.feature.calendar

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.calendar.AiringCalendar
import app.aaru.data.calendar.Airings
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.RowsSetting
import app.aaru.data.title.Written
import app.aaru.rules.CalendarLook
import app.aaru.rules.DaySpan
import app.aaru.rules.NowItem
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Notes what it was asked. A read waits for [gate]. */
internal class FakeCalendar(airings: Airings = loaded()) : AiringCalendar {
    override val airings = MutableStateFlow(airings)
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    val action: UUID = UUID(0, 7)

    override suspend fun read(needed: DaySpan, around: DaySpan, asked: Boolean) {
        this.asked +=
            "${needed.first}..${needed.last} in ${around.first}..${around.last}" + if (asked) ", asked" else ""
        gate.await()
    }

    override suspend fun mark(entry: CalendarEntry, watched: Boolean): CallResult<Written> {
        asked += "mark ${entry.title.title} $watched"
        return CallResult.Done(Written(entryOf(entry), action))
    }
}

internal class FakeSettings(look: CalendarLook = CalendarLook()) : DisplaySettings {
    override val calendar = MutableStateFlow(look)

    override suspend fun setCalendar(change: (CalendarLook) -> CalendarLook) = calendar.update(change)

    override fun showsRows(on: RowsSetting) = error("not from the calendar")

    override suspend fun setShowsRows(on: RowsSetting, rows: Boolean) = error("not from the calendar")

    override val isMuted: Flow<Boolean> get() = error("not from the calendar")

    override suspend fun setMuted(muted: Boolean) = error("not from the calendar")
}

internal class FakeLibrary : Library {
    override val shelf = MutableStateFlow(Shelf())
    val asked = mutableListOf<String>()

    override suspend fun sync() {
        asked += "sync"
    }

    override suspend fun undo(action: UUID): CallResult<Unit> {
        asked += "undo $action"
        return CallResult.Done(Unit)
    }

    override suspend fun add(hit: CatalogHit, status: LibraryStatus) = error("not from the calendar")

    override suspend fun write(item: NowItem, step: NowWrite) = error("not from the calendar")

    override suspend fun markWatched(entry: LibraryEntry) = error("not from the calendar")

    override suspend fun remove(id: UUID) = error("not from the calendar")

    override suspend fun watching() = error("not from the calendar")
}

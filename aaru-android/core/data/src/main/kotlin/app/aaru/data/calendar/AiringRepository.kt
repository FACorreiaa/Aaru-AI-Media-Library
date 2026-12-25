package app.aaru.data.calendar

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleWrite
import app.aaru.data.title.Written
import app.aaru.rules.AiringKey
import app.aaru.rules.DaySpan
import app.aaru.rules.episode
import app.aaru.rules.key
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** In memory only, as on iPhone. */
internal class AiringRepository @Inject constructor(
    private val api: DefaultApi,
    private val titles: TitlePages,
    private val shelf: SyncedShelf,
    private val writes: ShelfWrites,
    private val clock: Clock
) : AiringCalendar {
    /** What a read started from. */
    private data class Read(val changes: Int, val at: Instant)

    /**
     * @property marking what was marked and is not saved yet, which an answer on its way does not know of.
     * @property marks the marks made here. Each is a change to the library, but not one to read again for:
     * a show it finishes would leave the calendar under the user's finger.
     * @property settled the marks that ended either way. An answer asked for before the last one is too old.
     */
    private data class Held(
        val airings: Airings = Airings(),
        val marking: Map<AiringKey, Boolean> = emptyMap(),
        val marks: Int = 0,
        val settled: Int = 0,
        val read: Read? = null
    )

    private val held = MutableStateFlow(Held())
    override val airings: Flow<Airings> = held.map { it.airings }.distinctUntilChanged()

    /** The changes to the library made anywhere else. */
    private fun Held.changes(): Int = shelf.shelf.value.changes - marks

    private fun Held.holds(needed: DaySpan): Boolean {
        val since = read ?: return false
        return airings.covers(needed) &&
            airings.problem == null &&
            since.changes == changes() &&
            Duration.between(since.at, clock.instant()) <= FRESH
    }

    override suspend fun read(needed: DaySpan, around: DaySpan, asked: Boolean) {
        if (!asked && held.value.holds(needed)) return
        held.update { it.copy(airings = it.airings.copy(loading = true)) }
        try {
            do {
                val before = held.value
                val from = Read(before.changes(), clock.instant())
                val answer = ask(around)
                val now = held.updateAndGet {
                    if (it.settled == before.settled) it.answered(answer, around, from) else it
                }
            } while (now.settled != before.settled)
        } finally {
            held.update { it.copy(airings = it.airings.copy(loading = false)) }
        }
    }

    private fun Held.answered(answer: CallResult<Airings>, days: DaySpan, from: Read): Held = when (answer) {
        is CallResult.Failure -> copy(airings = airings.copy(problem = answer))

        is CallResult.Done -> {
            val entries = answer.value.entries.map { it.marked(marking[it.key]) }
            copy(airings = answer.value.copy(entries = entries, loaded = days, loading = airings.loading), read = from)
        }
    }

    /** All of [days] or none of it: half a month would read as an empty one. */
    private suspend fun ask(days: DaySpan): CallResult<Airings> {
        val entries = mutableListOf<CalendarEntry>()
        var pending = 0
        for ((from, to) in days.requests()) {
            when (val part = call({ api.getCalendar(from, to) }) { it.body() }) {
                is CallResult.Failure -> return part

                is CallResult.Done -> {
                    entries += part.value.items
                    pending = maxOf(pending, part.value.pendingShows ?: 0)
                }
            }
        }
        return CallResult.Done(Airings(entries.distinctBy { it.key }, pendingShows = pending))
    }

    override suspend fun mark(entry: CalendarEntry, watched: Boolean): CallResult<Written> = writes.outlivingTheScreen {
        val key = entry.key
        held.update {
            it.with(key, watched).copy(marking = it.marking + (key to watched), marks = it.marks + 1)
        }
        val result = titles.write(entry.libraryItemId, TitleWrite.Tick(entry.episode, watched))
        held.update {
            val done = it.copy(marking = it.marking - key, settled = it.settled + 1)
            if (result is CallResult.Failure) done.with(key, !watched).copy(marks = done.marks - 1) else done
        }
        result
    }

    private fun Held.with(key: AiringKey, watched: Boolean): Held = copy(
        airings = airings.copy(entries = airings.entries.map { if (it.key == key) it.marked(watched) else it })
    )

    private fun CalendarEntry.marked(watched: Boolean?) =
        if (watched == null || watched == this.watched) this else copy(watched = watched)

    private companion object {
        /** How long what was read is taken as still so, when nothing here changed. */
        val FRESH: Duration = Duration.ofMinutes(15)
    }
}

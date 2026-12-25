package app.aaru.data.calendar

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.data.CallResult
import app.aaru.data.title.Written
import app.aaru.rules.DaySpan
import kotlinx.coroutines.flow.Flow

/**
 * What the user's own shows air, as far as it was asked for.
 *
 * @property loaded the days [entries] are complete for. "Nothing airs" is only known of these.
 * @property loading a read is on its way.
 * @property problem why the last read did not come. What was read before it stays.
 * @property pendingShows shows whose episodes the server is still loading, as after an import (CAL-004).
 */
public data class Airings(
    val entries: List<CalendarEntry> = emptyList(),
    val loaded: DaySpan? = null,
    val loading: Boolean = false,
    val problem: CallResult.Failure? = null,
    val pendingShows: Int = 0
) {
    public fun covers(days: DaySpan): Boolean = loaded?.contains(days) == true
}

/** The one place the calendar's episodes are read and marked. It lives as long as the screen that has it. */
public interface AiringCalendar {
    public val airings: Flow<Airings>

    /**
     * Has [needed] loaded when this returns, unless it failed. It asks for [around], and only when it has
     * to: the days are not there, the library has changed, some time has passed, or the user [asked].
     * One at a time: a caller that wants other days cancels the read before.
     */
    public suspend fun read(needed: DaySpan, around: DaySpan = needed, asked: Boolean = false)

    /** Marks the first watch, never an open rewatch. It shows at once, and goes back if the server says no. */
    public suspend fun mark(entry: CalendarEntry, watched: Boolean): CallResult<Written>
}

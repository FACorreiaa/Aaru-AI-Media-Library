package app.aaru.data.home

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.Stats
import app.aaru.api.generated.models.StreakState
import app.aaru.api.generated.models.Tonight
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.api.generated.models.UpNext
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.title.Written
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/**
 * What Home is made of, as this device has it. Each part is asked for on its own, and one that does not
 * come leaves what was there. Null is a part that never came.
 *
 * @property upNext the user's own rows, and [airing] what their shows air. Home has nothing without them.
 * @property week the last seven days.
 * @property watching what is left and what airs next of the titles in progress.
 * @property streak read for the widget alone: nothing on Home shows it yet.
 * @property hidden what the user set aside from Tonight since it was read.
 * @property problem why [upNext] or [airing] did not come the last time.
 */
public data class HomeParts(
    val upNext: UpNext? = null,
    val airing: List<CalendarEntry>? = null,
    val week: Stats? = null,
    val discover: List<DiscoverRow>? = null,
    val tonight: Tonight? = null,
    val watching: List<WatchingItem>? = null,
    val streak: StreakState? = null,
    val hidden: Set<UUID> = emptySet(),
    val loading: Boolean = false,
    val problem: CallResult.Failure? = null
)

/** Home's own reads and the writes only it makes. */
public interface Home {
    public val parts: StateFlow<HomeParts>

    /** Reads every part again. Unless [asked] for by the user, only when something may have changed since. */
    public suspend fun refresh(asked: Boolean = false)

    /** Marks the card's next episode of the first watch, never of an open rewatch. The card moves on at once. */
    public suspend fun tick(card: ContinueEntry): CallResult<Written>

    /** Marks what has aired of the season the card is in. */
    public suspend fun markSeason(card: ContinueEntry): CallResult<Written>

    /** Marks an episode of [HomeParts.airing], as the calendar does. */
    public suspend fun mark(entry: CalendarEntry, watched: Boolean): CallResult<Written>

    /** Takes a pick off Tonight at once, for today or for longer, and asks for the next. */
    public suspend fun setAside(item: UUID, verdict: Verdict): CallResult<Unit>
}

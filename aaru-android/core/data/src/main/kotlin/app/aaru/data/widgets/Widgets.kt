package app.aaru.data.widgets

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.StreakState
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/**
 * What the widgets on the home screen show, all of it from what Home and the library keep anyway.
 *
 * @property listening the albums in progress, the last one touched first.
 * @property streak null until it was read once.
 */
public data class WidgetSnapshot(
    val upNext: List<ContinueEntry>,
    val airings: List<CalendarEntry>,
    val listening: List<LibraryEntry>,
    val streak: StreakState?
)

/** The widgets' own reads and their one write. They run without the app being open, and never end a session. */
public interface Widgets {
    /** Null when nobody is signed in, or nothing was read yet. Its first value waits for what the device keeps. */
    public val snapshots: Flow<WidgetSnapshot?>

    /** Reads what changes while the app is closed. A failure leaves what there is. */
    public suspend fun refresh()

    /** Reads again after each change to the library, made here or brought in by a sync, while that is [wanted]. */
    public suspend fun follow(wanted: () -> Boolean)

    /**
     * Marks [episode] of the first watch, as Home's check does. Says whether it is saved. An episode the
     * widget should no longer show, as after a second tap, is not marked again.
     */
    public suspend fun markWatched(item: UUID, episode: EpisodeRef): Boolean
}

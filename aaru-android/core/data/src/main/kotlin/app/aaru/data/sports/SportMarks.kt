package app.aaru.data.sports

import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEvent
import app.aaru.data.CallResult
import app.aaru.rules.SportRef
import app.aaru.rules.ref
import kotlinx.coroutines.flow.StateFlow

/** What the user follows and stars in Sports (SPT-002, SPT-014). Never in the library, and no friend sees it. */
public interface SportMarks {
    /** One for the app, so that every screen shows a follow or a star made on another. */
    public val made: StateFlow<MarksMade>

    public suspend fun follow(whom: SportRef, follow: Boolean): CallResult<Unit>

    /** Stars one match or card, which shows it in Favorites on its day. */
    public suspend fun star(event: String, star: Boolean): CallResult<Unit>
}

/**
 * What was changed here ahead of what the server's answers say. A change shows at once, and is taken back when
 * the server refuses it.
 *
 * @property follows whether each one changed is followed now.
 * @property stars whether each event changed is starred now, by its id.
 * @property following the ones being written.
 * @property starring the events being written.
 * @property saved counts the changes the server took: lists read before one are read again.
 */
public data class MarksMade(
    val follows: Map<SportRef, Boolean> = emptyMap(),
    val stars: Map<String, Boolean> = emptyMap(),
    val following: Set<SportRef> = emptySet(),
    val starring: Set<String> = emptySet(),
    val saved: Int = 0
) {
    public fun follows(whom: SportEntity): Boolean = follows[whom.ref] ?: whom.following

    public fun stars(event: SportEvent): Boolean = stars[event.id] ?: (event.isPinned == true)
}

package app.aaru.data.lists

import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListSummary
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.CallResult
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/**
 * Every list the user has, as far as it was asked for.
 *
 * @property lists null until they first came, so none is only said when there are none.
 * @property problem why the last read did not come. What was read before it stays.
 */
public data class ListsIndex(
    val lists: List<ListSummary>? = null,
    val loading: Boolean = false,
    val problem: CallResult.Failure? = null
)

/** What names the title to a list. */
public val TitleSummary.ref: MediaRef get() = MediaRef(type = type, titleId = id)

/** The user's lists by name. Every write needs the network, and outlives its screen. */
public interface Lists {
    public val index: Flow<ListsIndex>

    public suspend fun refresh()

    public suspend fun create(name: String): CallResult<ListDetail>

    public suspend fun rename(id: UUID, name: String): CallResult<ListDetail>

    /** It is gone at once, and back if the server says no. */
    public suspend fun delete(id: UUID): CallResult<Unit>

    /** The lists that have the title. The server does not say, so each one is read. */
    public suspend fun holding(ref: MediaRef): CallResult<Set<UUID>>
}

/** The titles on one list. [remove] and [move] show at once, and go back if the server says no. */
public interface ListPages {
    /** The list as last read, with the changes on their way. Null until it first came. */
    public fun list(id: UUID): Flow<ListDetail?>

    public suspend fun read(id: UUID): CallResult<ListDetail>

    /** The title need not be in the library, and stays out of it. One already on the list changes nothing. */
    public suspend fun add(id: UUID, ref: MediaRef): CallResult<ListDetail>

    public suspend fun remove(id: UUID, title: UUID): CallResult<ListDetail>

    /** Puts [title] right before [before], or last when that is null. */
    public suspend fun move(id: UUID, title: UUID, before: UUID?): CallResult<ListDetail>
}

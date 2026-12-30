package app.aaru.data.requests

import app.aaru.api.generated.models.AgentPlan
import app.aaru.data.CallResult
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** What outside agents asked to change, which waits for the user's yes. */
public interface Requests {
    /** Newest first. One that was answered stays, saying what came of it, until the next [refresh]. */
    public val all: Flow<List<AgentPlan>>

    /** Reads what waits now. What was there before stays when it cannot. */
    public suspend fun refresh()

    /** Applies or refuses it, and gives it as it ended: it may have run out or been answered elsewhere. */
    public suspend fun answer(id: UUID, approved: Boolean): CallResult<AgentPlan>

    /** The change was taken back, so its request no longer says that it was applied. */
    public fun undone(action: UUID)
}

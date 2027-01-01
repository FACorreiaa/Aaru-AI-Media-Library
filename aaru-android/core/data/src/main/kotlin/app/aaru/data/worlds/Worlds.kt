package app.aaru.data.worlds

import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldSummary
import app.aaru.data.CallResult
import java.util.UUID

/** Story universes across every kind (GRAPH-007). Catalog data with the user's own marks: reading changes nothing. */
public interface Worlds {
    /** The World the title [id] is part of. Its `state` says when it is still being built, or that there is none. */
    public suspend fun of(id: UUID): CallResult<World>

    /** Every World the user has a title in, those with something left first. */
    public suspend fun mine(): CallResult<List<WorldSummary>>

    /**
     * The titles of that World the user does not have, as an import to review, and that import's id. It spends one of
     * the day's captures, and adds nothing by itself.
     */
    public suspend fun planRest(id: UUID): CallResult<UUID>
}
